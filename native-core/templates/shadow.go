// ShadowTLS 是额外的加密层，不是更换 SS 混淆名称。不能保留时拒绝写出。
package templates

import (
	"fmt"
	"slices"
	"strconv"
	"strings"
)

// 不同协议在源文件中使用各自的包装字段。
func shadowOptions(m fields) fields {
	if m["type"] == "ss" && m["plugin"] == "shadow-tls" {
		return sub(m, "plugin-opts")
	}
	if opts := sub(m, "obfs-opts"); m["type"] == "snell" && opts["mode"] == "shadow-tls" {
		return opts
	}
	return nil
}

// 先确认外层的认证、版本及证书校验能原样表达，再允许内层节点通过。
func (c Client) shadowReason(m fields, t transport) string {
	opts := shadowOptions(m)
	if opts == nil {
		return "缺少 ShadowTLS 配置"
	}
	v, err := strconv.Atoi(str(opts, "version"))
	if err != nil || v < 1 || v > 3 || str(opts, "host") == "" || str(opts, "password") == "" || t.tls || t.network != "tcp" {
		return "ShadowTLS 参数或传输组合无效"
	}
	for key := range opts {
		if !slices.Contains([]string{"host", "password", "version", "skip-cert-verify"}, key) && !(key == "mode" && t.kind == "snell") {
			return "无法保留额外 ShadowTLS 参数"
		}
	}
	if c.Family == "ini" {
		if v < 2 || opts["skip-cert-verify"] == true || m["cipher"] == "2022-blake3-chacha20-poly1305" {
			return "目标无法表达该 ShadowTLS 组合"
		}
		if strings.ContainsAny(str(opts, "host")+str(opts, "password"), ",\r\n\"#;") {
			return "无法保留 ShadowTLS 参数中的分隔符"
		}
		return ""
	}
	if c.Family == "sing" && t.kind == "ss" && m["udp"] != true {
		return ""
	}
	return "此目标无法保留 ShadowTLS 层或 UDP 语义"
}

// 辅助出站必须与自定义策略、航班和其他辅助出站名称分离。
func addSingNode(out []fields, n flight, occupied map[string]bool) []fields {
	node := singNode(n)
	if opts := shadowOptions(n.config); opts != nil {
		tag := fmt.Sprintf("shadowtls-%d", n.id)
		for occupied[tag] {
			tag += "-"
		}
		occupied[tag] = true
		version, _ := strconv.Atoi(str(opts, "version"))
		tls := fields{"enabled": true, "server_name": opts["host"], "insecure": opts["skip-cert-verify"] == true}
		if fp := str(n.config, "client-fingerprint"); fp != "" {
			tls["utls"] = fields{"enabled": true, "fingerprint": fp}
		}
		out = append(out, fields{"type": "shadowtls", "tag": tag, "server": n.config["server"], "server_port": n.config["port"], "password": opts["password"], "version": version, "tls": tls})
		node["detour"] = tag
		node["network"] = "tcp"
	}
	return append(out, node)
}
