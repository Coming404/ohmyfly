// 非 Mihomo 目标不能依赖本机内核的默认值，也不能输出缺少必要凭据的节点。
package templates

import (
	"strconv"
	"strings"
)

// 原始端点只传递给启用对应能力的目标，不能把系统设备或地址重写混进普通节点。
func validateEndpoint(m fields) string {
	if msg := requiredFields(m, "masque"); msg != "" {
		return msg
	}
	ep := sub(m, "endpoint")
	if ep["type"] != "masque-client" || ep["server"] != m["server"] || str(ep, "server_port") != str(m, "port") || ep["system"] == true {
		return "MASQUE 端点与目录不一致"
	}
	if tls := sub(ep, "tls"); tls != nil && tls["enabled"] == false {
		return "该端点未开启 TLS"
	}
	return ""
}

// requiredFields 仅验证各方言生成器实际使用的公共字段；不将原始值带入错误。
func requiredFields(m fields, kind string) string {
	port, err := strconv.Atoi(str(m, "port"))
	host := str(m, "server")
	if err != nil || port < 1 || port > 65535 || strings.TrimSpace(host) == "" || strings.ContainsAny(host, "\r\n\x00") {
		return "目标需要有效的服务器地址和端口"
	}
	var required []string
	switch kind {
	case "ss", "ssr":
		required = []string{"cipher", "password"}
	case "vmess", "vless":
		required = []string{"uuid"}
	case "tuic":
		if str(m, "token") == "" {
			required = []string{"uuid", "password"}
		}
	case "trojan", "anytls", "hysteria2":
		required = []string{"password"}
	case "snell":
		required = []string{"psk"}
	case "wireguard":
		required = []string{"private-key", "public-key", "ip"}
	case "ssh":
		required = []string{"username"}
		if first(str(m, "private-key"), str(m, "password")) == "" {
			return "SSH 缺少认证信息"
		}
	}
	for _, key := range required {
		if str(m, key) == "" {
			return "缺少必要字段：" + key
		}
	}
	return ""
}
