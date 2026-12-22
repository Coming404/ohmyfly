// 纯链接订阅与 Clash 导入器使用不同的传输能力，不能把缺失参数的链接当成有效输出。
package templates

import (
	"encoding/base64"
	"slices"
	"strings"
)

// 针对使用 Clash 语法、但并非 Mihomo 核心的客户端保留原有映射和端点约束。
func (c Client) yamlReason(m fields, t transport) string {
	if c.Family == "pharos" {
		if !slices.Contains([]string{"tcp", "ws", "http", "h2", "grpc", "httpupgrade"}, t.network) {
			return "该客户端需要专用传输插件"
		}
		if t.kind == "masque" && (m["masque-mode"] != nil || m["private-key"] == nil || m["public-key"] == nil) {
			return "该客户端只接受密钥型 MASQUE"
		}
	} else {
		if !slices.Contains([]string{"tcp", "ws", "http", "grpc"}, t.network) && !(t.network == "xhttp" && t.kind == "vless") {
			return "Karing 不支持该传输组合"
		}
		if (t.kind == "socks5" && t.tls) || (len(t.reality) > 0 && t.kind != "vless") {
			return "目标无法保留此 TLS 组合"
		}
	}
	if m["dialer-proxy"] != nil {
		return "无法保留外部代理链引用"
	}
	if m["plugin"] != nil && m["plugin"] != "obfs" && m["plugin"] != "obfs-local" {
		return "未确认目标支持此插件"
	}
	return ""
}

// 纯链接目标不允许回退成 YAML，所有不能等价保留的项都计入跳过明细。
func (c Client) linksReason(n flight, t transport) string {
	m := n.config
	if c.Family == "anywhere" {
		if m["skip-cert-verify"] == true && anywhereStructured(n) != nil {
			return ""
		}
		if _, ok := anywhereFingerprint(str(m, "client-fingerprint")); !ok {
			return "无法保留指定客户端指纹"
		}
		if m["skip-cert-verify"] == true || m["udp"] == false {
			return "目标无法保留证书或 UDP 选项"
		}
		if t.network != "tcp" && t.kind != "vless" {
			return "此目标仅 VLESS 可使用非 TCP 传输"
		}
		if t.kind == "ss" && !slices.Contains(c.Ciphers, str(m, "cipher")) {
			return "此目标不支持该加密方式"
		}
		if t.kind == "hysteria2" && len(splitValues(m["alpn"])) != 0 {
			return "无法保留此 ALPN 组合"
		}
	}
	if (t.kind == "socks5" || t.kind == "http") && (t.tls || t.network != "tcp" || t.sni != "" || m["alpn"] != nil || m["skip-cert-verify"] == true) {
		return "链接无法保留附加代理参数"
	}
	if t.kind != "vless" && len(t.reality) > 0 {
		return "链接只支持 VLESS 的 REALITY"
	}
	if canonical(n) == "" {
		return "此节点需要结构化配置，无法写成订阅链接"
	}
	return ""
}

// V2Box 的节点订阅按 URI 换行拼接后统一进行 Base64 编码。
func v2boxSubscription(nodes []flight) []byte {
	lines := make([]string, 0, len(nodes))
	for _, n := range nodes {
		lines = append(lines, canonical(n))
	}
	return []byte(base64.StdEncoding.EncodeToString([]byte(strings.Join(lines, "\n"))))
}
