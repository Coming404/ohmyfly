// 策略组通过稳定 ID 引用，名称只在写入客户端文件时解析。
package templates

import (
	"errors"
	"fmt"
	"regexp"
	"slices"
	"strconv"
	"strings"
)

type Group struct {
	Pattern  string   `json:"pattern,omitempty"`
	Exclude  string   `json:"exclude,omitempty"`
	Children []string `json:"children,omitempty"`
	ID       string   `json:"id"`
	Name     string   `json:"name"`
	Kind     string   `json:"kind"`
	Members  []int64  `json:"members"`
}

type policy struct {
	name    string
	kind    string
	members []string
}

// 仅收录能由客户端生成器实际输出的策略类型。
var policyKinds = []string{"select", "url-test", "fallback", "load-balance"}

func (p Plan) hasTarget(route string) bool {
	if validRoute(route) {
		return true
	}
	return slices.ContainsFunc(p.Groups, func(g Group) bool { return g.ID == route })
}

// 保存前独立检查名称、航班成员和组间依赖，不允许悬空或循环引用。
func (p Plan) validateGroups(names map[string]bool) error {
	ids := map[string]bool{}
	for _, g := range p.Groups {
		if !strings.HasPrefix(g.ID, "group:") || len(g.ID) <= 6 || ids[g.ID] || names[g.Name] || !validName(g.Name) {
			return errors.New("策略组名称或标识无效、重复")
		}
		if !slices.Contains(policyKinds, g.Kind) || len(g.Members)+len(g.Children) == 0 && g.Pattern == "" {
			return errors.New("请选择策略类型及成员")
		}
		if _, _, err := g.filters(); err != nil {
			return err
		}
		members := map[int64]bool{}
		for _, id := range g.Members {
			if id <= 0 || members[id] {
				return errors.New("组内航班无效或重复")
			}
			members[id] = true
		}
		ids[g.ID] = true
		names[g.Name] = true
	}
	_, err := p.groupOrder()
	return err
}

// 以子组优先的稳定顺序生成，引用始终使用组 ID 而非名称。
func (p Plan) groupOrder() ([]Group, error) {
	byID := make(map[string]Group, len(p.Groups))
	for _, g := range p.Groups {
		byID[g.ID] = g
	}
	visiting, done := map[string]bool{}, map[string]bool{}
	var result []Group
	var visit func(string) error
	visit = func(id string) error {
		g, ok := byID[id]
		if !ok {
			return errors.New("引用的策略组已不存在")
		}
		if visiting[id] {
			return fmt.Errorf("策略组 %s 存在循环引用", g.Name)
		}
		if done[id] {
			return nil
		}
		visiting[id] = true
		seen := map[string]bool{}
		for _, child := range g.Children {
			if seen[child] {
				return errors.New("同一策略组不能重复添加")
			}
			seen[child] = true
			if err := visit(child); err != nil {
				return err
			}
		}
		visiting[id] = false
		done[id] = true
		result = append(result, g)
		return nil
	}
	for _, g := range p.Groups {
		if err := visit(g.ID); err != nil {
			return nil, err
		}
	}
	return result, nil
}

// resolveGroups 不用另一种策略冒充不可用的组类型。
func (c *compiled) resolveGroups(family string) error {
	c.policies = []policy{{"自动选择", "url-test", c.shared}, {"手动选择", "select", c.shared}}
	reserved := map[string]bool{"自动选择": true, "手动选择": true, "其余流量": true}
	for _, r := range c.plan.Rules {
		reserved[r.Name] = true
	}
	ordered, err := c.plan.groupOrder()
	if err != nil {
		return err
	}
	for _, g := range ordered {
		if (family == "sing" || family == "egern") && (g.Kind == "fallback" || g.Kind == "load-balance") {
			return fmt.Errorf("当前目标无法表达策略组 %s 的类型", g.Name)
		}
		var members []string
		for _, id := range g.Members {
			if name := c.labels[strconv.FormatInt(id, 10)]; name != "" {
				members = append(members, name)
			}
		}
		include, exclude, err := g.filters()
		if err != nil {
			return err
		}
		if include != nil {
			present := make(map[string]bool, len(members))
			for _, name := range members {
				present[name] = true
			}
			for _, n := range c.flights {
				if !n.shared || present[n.name] {
					continue
				}
				label := strings.TrimSuffix(n.name, fmt.Sprintf(" (%d)", n.id))
				if include.MatchString(label) && (exclude == nil || !exclude.MatchString(label)) {
					members = append(members, n.name)
					present[n.name] = true
				}
			}
		}
		for _, child := range g.Children {
			members = append(members, c.labels[child])
		}
		if len(members) == 0 {
			return fmt.Errorf("策略组 %s 没有可输出航班", g.Name)
		}
		c.labels[g.ID] = g.Name
		reserved[g.Name] = true
		c.policies = append(c.policies, policy{g.Name, g.Kind, members})
	}
	for _, n := range c.flights {
		if reserved[n.name] {
			return fmt.Errorf("航班与策略重名：%s", n.name)
		}
	}
	return nil
}

// filters 只对动态成员应用正则；手动添加和嵌套的成员始终按原顺序保留。
func (g Group) filters() (*regexp.Regexp, *regexp.Regexp, error) {
	if g.Pattern == "" {
		if g.Exclude != "" {
			return nil, nil, errors.New("请先填写包含条件")
		}
		return nil, nil, nil
	}
	include, err := regexp.Compile(g.Pattern)
	if err != nil {
		return nil, nil, fmt.Errorf("%s 的包含表达式有误", g.Name)
	}
	if g.Exclude == "" {
		return include, nil, nil
	}
	exclude, err := regexp.Compile(g.Exclude)
	if err != nil {
		return nil, nil, fmt.Errorf("%s 的排除表达式有误", g.Name)
	}
	return include, exclude, nil
}

// 自动策略共用探测地址和间隔，手选组不添加无关参数。
const probeURL = "https://www.gstatic.com/generate_204"
const interval = 300

func (g policy) clash() fields {
	out := fields{"name": g.name, "type": g.kind, "proxies": g.members}
	if g.kind != "select" {
		out["url"] = probeURL
		out["interval"] = interval
	}
	return out
}
func (g policy) ini(family string) string {
	members := strings.Join(g.members, ", ")
	if family == "qx" {
		key := map[string]string{"select": "static", "url-test": "url-latency-benchmark", "fallback": "available", "load-balance": "round-robin"}[g.kind]
		return key + "=" + g.name + ", " + members + "\n"
	}
	kind := g.kind
	line := g.name + " = " + kind + ", " + members
	if kind != "select" {
		line += fmt.Sprintf(", url=%s, interval=%d", probeURL, interval)
	}
	return line + "\n"
}
