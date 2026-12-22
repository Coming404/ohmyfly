// 远程引用只写入明确可消费的客户端方言。默认仍完全使用本机目录与离线规则。
package templates

import (
	"fmt"
	"net/url"
	"strings"
)

// 引用只能是直链，不能把设备路径、页面片段或账户信息写成拉取地址。
func resourceURL(raw string) bool {
	u, err := url.Parse(raw)
	return err == nil && u.Scheme == "https" && u.Hostname() != "" && u.User == nil && u.Fragment == "" && !strings.Contains(u.Path, "/blob/")
}

// 用户主动给出的额外来源仅扩充公共策略，不改动单独指定的航班、分流及嵌套组。
func addProviders(base fields, groups []fields, urls []string) {
	providers := fields{}
	var names []string
	for i, address := range urls {
		name := fmt.Sprintf("remote-%d", i+1)
		names = append(names, name)
		providers[name] = fields{"type": "http", "url": address, "interval": 3600,
			"override": fields{"additional-prefix": name + " "}}
	}
	base["proxy-providers"] = providers
	for _, group := range groups {
		if group["name"] == "自动选择" || group["name"] == "手动选择" {
			group["use"] = names
		}
	}
}

// sing-box 使用显式指定的同源二进制版本。其他方言仍从本地规则逐条转换。
func (w *Workspace) singSets(c *compiled) []fields {
	c.remoteSets = map[string]bool{}
	var definitions []fields
	for _, r := range c.plan.Rules {
		for _, key := range r.Sets {
			f, ok := w.state.feed(key)
			if !ok || f.SRS == "" || c.remoteSets[key] {
				continue
			}
			ref := fields{"type": "remote", "tag": key, "format": "binary", "url": f.SRS}
			if f.Hours > 0 {
				ref["update_interval"] = fmt.Sprintf("%dh", f.Hours)
			}
			definitions = append(definitions, ref)
			c.remoteSets[key] = true
		}
	}
	return definitions
}
