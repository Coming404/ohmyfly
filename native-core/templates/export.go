// 将当前模版与完整航班快照组合。不同客户端在筛选后只引用实际保留的航班。
package templates

import (
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"strings"

	"go.yaml.in/yaml/v3"
)

// 格式只代表输出方言，不把所有接收 YAML 的客户端当成 Mihomo。
var mime = map[string]string{"txt": "text/plain; charset=utf-8", "yaml": "application/yaml", "json": "application/json", "conf": "text/plain; charset=utf-8"}

type Output struct {
	documentFile string
	Document     []byte     `json:"-"`
	Structured   int        `json:"structured"`
	Reasons      []Omission `json:"reasons"`
	Blocked      string     `json:"blocked"`
	Truncated    bool       `json:"truncated"`

	File    string `json:"file"`
	MIME    string `json:"-"`
	Data    []byte `json:"-"`
	Count   int    `json:"count"`
	Skipped int    `json:"skipped"`
	Preview string `json:"preview"`
}

// 生成工作数据不回写模版。外部航班的名称仅在当前文件中生效。
type compiled struct {
	family     string
	remoteSets map[string]bool
	providers  []string
	policies   []policy
	plan       Plan
	flights    []flight
	shared     []string
	labels     map[string]string
}

// resolve 校验所有出口，拒绝生成悬空规则。
func resolve(p Plan, nodes []flight, full bool, family string) (compiled, error) {
	c := compiled{family: family, plan: p, flights: nodes, labels: map[string]string{"auto": "自动选择", "manual": "手动选择", "DIRECT": "DIRECT", "REJECT": "REJECT"}}
	for _, n := range nodes {
		c.labels[fmt.Sprint(n.id)] = n.name
		if n.shared {
			c.shared = append(c.shared, n.name)
		}
	}
	if full {
		if err := c.resolveGroups(family); err != nil {
			return c, err
		}
		if len(c.shared) == 0 {
			return c, errors.New("自动选择没有可用航班")
		}
		if c.labels[p.Final] == "" {
			return c, errors.New("请重选其余流量的出口")
		}
		for _, r := range p.Rules {
			if c.labels[r.Route] == "" {
				return c, fmt.Errorf("%s 的指定航班不可用", r.Name)
			}
		}
	}
	return c, nil
}

// generate 只保留一份完整输出，界面按需读取预览。
func (w *Workspace) generate(p Plan, all []flight, day string, remote ...string) (*Output, error) {
	o := w.state.Options
	client := w.target(o.Client)
	if err := o.validate(w); err != nil {
		return nil, err
	}
	full := !o.NodesOnly
	if full {
		if err := w.validate(p); err != nil {
			return nil, err
		}
	}
	out := &Output{Reasons: []Omission{}}
	nodes := make([]flight, 0, len(all))
	for _, n := range all {
		if reason := client.reason(n, o); reason != "" {
			out.Skipped++
			if len(out.Reasons) < 200 {
				out.Reasons = append(out.Reasons, Omission{n.id, n.name, str(n.config, "type"), reason})
			}
			continue
		}
		nodes = append(nodes, n)
	}
	out.Count = len(nodes)
	if len(nodes) == 0 {
		out.Blocked = "没有可输出的航班"
		return out, nil
	}
	c, err := resolve(p, nodes, full, client.Family)
	if err != nil {
		out.Blocked = err.Error()
		return out, nil
	}
	if err := c.attachProviders(client, full, o, remote); err != nil {
		return nil, err
	}
	format := client.Format
	switch client.Family {
	case "anywhere":
		title := ExportTitle(day, out.Count)
		err = out.anywhere(nodes, title)
		if out.Structured > 0 {
			out.documentFile = title + ".json"
		}
		if out.Structured == out.Count {
			format = "json"
		}
	case "v2box":
		out.Data = v2boxSubscription(nodes)
	case "mihomo", "stash", "karing", "pharos":
		out.Data, err = w.clash(c, full, client.Family)
	case "sing":
		out.Data, err = w.sing(c, full)
	case "egern":
		out.Data, err = w.egern(c)
	case "rocket":
		if full {
			out.Data, err = w.ini(c, client, true)
		} else {
			out.Data, format, err = rocketLinks(nodes)
		}
	case "ini", "qx", "loon":
		out.Data, err = w.ini(c, client, full)
	default:
		return nil, errors.New("未实现该目标生成器")
	}
	if err != nil {
		return nil, err
	}
	out.MIME = mime[format]
	// 同一份导出快照的文本、结构化响应和客户端跳转必须共享同一个数量标识。
	out.File = ExportTitle(day, out.Count) + "." + format
	const previewLimit = 16384
	out.Truncated = len(out.Data) > previewLimit
	out.Preview = strings.ToValidUTF8(string(out.Data[:min(len(out.Data), previewLimit)]), "")
	return out, nil
}

// 逐个处理规则集，内置资源无需联网。
func (w *Workspace) entries(key string) ([]string, error) {
	path := filepath.Join(w.assets, key+".list")
	if f, ok := w.state.feed(key); ok {
		path = filepath.Join(w.root, f.File)
	}
	data, err := os.ReadFile(path)
	if err != nil {
		return nil, errors.New("无法读取规则集")
	}
	return strings.Fields(string(data)), nil
}

// clash 采用内联的原始 domain/ipcidr 集合，导出文件无需引用应用沙盒路径。
func (w *Workspace) clash(c compiled, full bool, family string) ([]byte, error) {
	proxies := make([]map[string]any, 0, len(c.flights))
	for _, n := range c.flights {
		proxies = append(proxies, n.config)
	}
	if !full {
		return yaml.Marshal(map[string]any{"proxies": proxies})
	}
	base, err := parseBase(c.plan.Base)
	if err != nil {
		return nil, err
	}
	var groups []fields
	for _, g := range c.policies {
		groups = append(groups, g.clash())
	}
	providers := map[string]any{}
	var rules []string
	for _, r := range c.plan.Rules {
		dest := c.labels[r.Route]
		if r.Domain != "" {
			rules = append(rules, domainKind(r)+","+r.Domain+","+dest)
			continue
		}
		groups = append(groups, map[string]any{"name": r.Name, "type": "select", "proxies": []string{dest}})
		for _, key := range r.Sets {
			data, err := w.entries(key)
			if err != nil {
				return nil, err
			}
			behavior, suffix := w.behavior(key), ""
			if behavior == "ipcidr" {
				behavior, suffix = "ipcidr", ",no-resolve"
			}
			// 纯域名集合的前导点是原生通配，混合集合必须改写成严格子域名条件。
			if behavior == "classical" {
				for i, v := range data {
					if s, ok := strings.CutPrefix(v, "DOMAIN-SUFFIX,."); ok {
						data[i] = "DOMAIN-REGEX,^.+\\." + regexp.QuoteMeta(s) + "$"
					}
				}
			}
			providers[key] = map[string]any{"type": "inline", "behavior": behavior, "payload": data}
			rules = append(rules, "RULE-SET,"+key+","+r.Name+suffix)
		}
	}
	groups = append(groups, map[string]any{"name": "其余流量", "type": "select", "proxies": []string{c.labels[c.plan.Final]}})
	base["proxies"] = proxies
	base["rules"] = append(rules, "MATCH,其余流量")
	if len(c.providers) > 0 {
		addProviders(base, groups, c.providers)
	}
	base["proxy-groups"] = groups
	if family == "stash" || family == "karing" || family == "pharos" {
		rules = nil
		err := w.walk(c, func(kind, value, dest string) { rules = append(rules, kind+","+value+","+dest) })
		if err != nil {
			return nil, err
		}
		base["rules"] = append(rules, "MATCH,其余流量")
	} else {
		base["rule-providers"] = providers
	}
	return yaml.Marshal(base)
}

// domainKind 区分完整域名和后缀。
func domainKind(r Rule) string {
	if r.Exact {
		return "DOMAIN"
	}
	return "DOMAIN-SUFFIX"
}

// walk 保留模版顺序，区分精确匹配、后缀、IPv4 与 IPv6。
func (w *Workspace) walk(c compiled, emit func(string, string, string)) error {
	for _, r := range c.plan.Rules {
		dest := c.labels[r.Route]
		if r.Domain != "" {
			emit(domainKind(r), r.Domain, dest)
			continue
		}
		for _, key := range r.Sets {
			if c.remoteSets[key] {
				emit("SRS", key, dest)
				continue
			}
			data, err := w.entries(key)
			if err != nil {
				return err
			}
			behavior := w.behavior(key)
			for _, value := range data {
				if behavior == "classical" {
					parts := strings.Split(value, ",")
					if parts[0] == "DOMAIN-REGEX" && c.family != "" && c.family != "sing" && c.family != "egern" {
						return fmt.Errorf("%s 含该目标无法等价表达的域名正则", r.Name)
					}
					if parts[0] == "DOMAIN-SUFFIX" && strings.HasPrefix(parts[1], ".") && c.family != "" && c.family != "sing" {
						return fmt.Errorf("%s 包含仅匹配子域名的条件", r.Name)
					}
					emit(parts[0], parts[1], dest)
					continue
				}
				kind := "DOMAIN"
				if behavior == "ipcidr" {
					kind = "IP-CIDR"
					if strings.Contains(value, ":") {
						kind = "IP-CIDR6"
					}
				} else if strings.HasPrefix(value, ".") {
					if c.family != "" && c.family != "sing" {
						return fmt.Errorf("%s 包含仅匹配子域名的条件", r.Name)
					}
					kind = "DOMAIN-SUFFIX"
				} else if strings.HasPrefix(value, "+.") {
					kind = "DOMAIN-SUFFIX"
					value = value[2:]
				} else if strings.Contains(value, "*") {
					return fmt.Errorf("%s 包含此客户端无法等价转换的通配符", key)
				}
				emit(kind, value, dest)
			}
		}
	}
	return nil
}

// 内置集合沿用打包目录的网段后缀，自定义集合必须使用实际声明。
func (w *Workspace) behavior(key string) string {
	if f, ok := w.state.feed(key); ok {
		return f.Behavior
	}
	if strings.HasSuffix(key, "-ip") {
		return "ipcidr"
	}
	return "domain"
}

// 远程集合无法继承本机的逐航班协议筛选，只能显式加入未筛选的完整配置。
func (c *compiled) attachProviders(client Client, full bool, o Options, remote []string) error {
	if len(remote) > 0 {
		if !full || !client.Providers || len(o.Excluded) > 0 {
			return errors.New("此目标或模式不能使用远程集合，请关闭协议筛选并使用完整配置")
		}
		for _, address := range remote {
			if !resourceURL(address) || (client.Format == "conf" && strings.ContainsAny(address, ",;\" ")) {
				return errors.New("请填写有效的 HTTPS 代理集合地址")
			}
		}
		c.providers = remote
	}
	return nil
}
