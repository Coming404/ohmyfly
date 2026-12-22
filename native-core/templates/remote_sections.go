// 远程集合使用当次显式填写的地址。仅公共组引用，不改变用户选择的专用航班和嵌套组。
package templates

import (
	"bytes"
	"fmt"
	"slices"
	"strings"
)

const providerInterval = 86400

// 分区格式的来源名称必须与航班及用户策略隔离。
func (c compiled) providerNames() []string {
	names := make([]string, len(c.providers))
	used := map[string]bool{}
	for _, name := range c.labels {
		used[name] = true
	}
	for i := range names {
		name := fmt.Sprintf("remote-%d", i+1)
		for used[name] {
			name += "-"
		}
		used[name] = true
		names[i] = name
	}
	return names
}

// 各客户端自带更新机制，不将本机路由令牌或私有路径传给它们。
func (c compiled) remoteSection(out *bytes.Buffer, names []string) {
	if len(names) == 0 {
		return
	}
	switch c.family {
	case "qx":
		for i, name := range names {
			fmt.Fprintf(out, "%s, tag=%s, update-interval=%d, enabled=true\n", c.providers[i], name, providerInterval)
		}
	case "ini":
		for i, name := range names {
			fmt.Fprintf(out, "%s = select, policy-path=%s, update-interval=%d, hidden=true\n", name, c.providers[i], providerInterval)
		}
	case "loon":
		out.WriteString("\n[Remote Proxy]\n")
		for i, name := range names {
			fmt.Fprintf(out, "%s = %s\n", name, c.providers[i])
		}
	}
}

func (c compiled) iniPolicy(g policy, names []string) string {
	if len(names) > 0 && (g.name == c.labels["manual"] || g.name == c.labels["auto"]) {
		g.members = slices.Clone(g.members)
		if c.family == "qx" {
			g.members = append(g.members, "resource-tag-regex=^(?:"+strings.Join(names, "|")+")$")
		} else {
			g.members = append(g.members, names...)
		}
	}
	return g.ini(c.family)
}
