// 链接格式与目标协议独立。只有能够保留全部选项的链接才会被写入订阅。
package templates

import (
	"net/url"
	"slices"
	"strings"

	"github.com/Coming404/ohmyfly/native-core/internal/towerparse"
)

// 客户端接收的加密串是原值，检查名称及字符集后直接传递，不改写密钥。
func vlessReason(c Client, t transport, m fields) string {
	value := str(m, "encryption")
	encrypted := value != "" && value != "none"
	if encrypted && (!towerparse.ValidVLESSEncryption(value) || strings.ContainsAny(value, "+/")) {
		return "VLESS 加密参数不适用于目标客户端"
	}
	if t.network == "xhttp" && !slices.Contains([]string{"", "auto", "packet-up", "stream-up", "stream-one"}, str(t.opts, "mode")) {
		return "未知的 XHTTP 模式"
	}
	if c.Family != "ini" {
		return ""
	}
	if len(t.reality) > 0 && !slices.Contains([]string{"tcp", "grpc", "xhttp"}, t.network) {
		return "REALITY 与传输组合不兼容"
	}
	if str(m, "flow") != "" && !(t.network == "tcp" && t.tls || encrypted && slices.Contains([]string{"tcp", "ws", "httpupgrade", "xhttp"}, t.network)) {
		return "此 VLESS 流控与传输方式不兼容"
	}
	if t.network == "grpc" && !t.tls {
		return "此目标的 VLESS gRPC 需要 TLS 或 REALITY"
	}
	return ""
}

// WS 升级标记在现有目录里可能来自 ws-opts，而非独立 network 字段。
func transportLink(t transport, q url.Values) bool {
	if t.network == "xhttp" {
		return t.kind == "vless" && towerparse.ExportXHTTP(t.opts, q)
	}
	if t.network != "tcp" && t.network != "ws" && t.network != "grpc" && t.network != "httpupgrade" {
		return false
	}
	for k := range t.opts {
		switch k {
		case "host", "headers", "path", "grpc-service-name", "grpc-authority":
		case "v2ray-http-upgrade", "v2ray-http-upgrade-fast-open":
			if t.network != "httpupgrade" {
				return false
			}
		default:
			return false
		}
	}
	headers := sub(t.opts, "headers")
	if len(headers) > 1 {
		return false
	}
	for k := range headers {
		if !strings.EqualFold(k, "Host") {
			return false
		}
	}
	return true
}

// 单对端 WireGuard 节点才有明确的 URI 映射，禁止丢弃多对端数据。
func wireguardLink(n flight) string {
	m := n.config
	u := url.URL{Scheme: "wireguard", Host: endpoint(m), User: url.User(str(m, "private-key")), Fragment: n.name}
	q := url.Values{}
	addr := []string{}
	for _, key := range []string{"ip", "ipv6"} {
		if s := str(m, key); s != "" {
			addr = append(addr, s)
		}
	}
	if len(addr) == 0 || str(m, "private-key") == "" || str(m, "public-key") == "" {
		return ""
	}
	q.Set("address", strings.Join(addr, ","))
	q.Set("allowedips", "0.0.0.0/0,::/0")
	aliases := map[string]string{"public-key": "publickey", "pre-shared-key": "presharedkey", "reserved": "reserved", "mtu": "mtu", "allowed-ips": "allowedips", "dns": "dns", "persistent-keepalive": "keepalive"}
	for k, v := range m {
		if slices.Contains([]string{"name", "type", "server", "port", "private-key", "ip", "ipv6"}, k) || v == nil {
			continue
		}
		if k == "udp" && v == true {
			continue
		}
		key, ok := aliases[k]
		if !ok {
			return ""
		}
		value := str(m, k)
		if parts := splitValues(v); len(parts) > 0 {
			value = strings.Join(parts, ",")
		}
		if value != "" {
			q.Set(key, value)
		}
	}
	u.RawQuery = q.Encode()
	return u.String()
}
