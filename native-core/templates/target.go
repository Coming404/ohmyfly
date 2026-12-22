// 输出能力检查与目标字段映射共享同一个正规化航班，原始配置仍用于无损 YAML 输出。
package templates

import (
	"encoding/hex"
	"encoding/json"
	"fmt"
	"net/url"
	"slices"
	"strings"
)

type fields = map[string]any

// 不兼容时只回传航班标识与分类原因，不带认证信息。
type Omission struct {
	ID     int64  `json:"id"`
	Name   string `json:"name"`
	Kind   string `json:"kind"`
	Reason string `json:"reason"`
}

type transport struct {
	kind, network, host, path, sni string
	tls                            bool
	reality                        fields
	opts                           fields
}

func str(m fields, k string) string {
	if m[k] == nil {
		return ""
	}
	return fmt.Sprint(m[k])
}
func sub(m fields, k string) fields { v, _ := m[k].(fields); return v }
func first(values ...string) string {
	for _, s := range values {
		if s != "" {
			return s
		}
	}
	return ""
}
func splitValues(v any) []string {
	switch a := v.(type) {
	case []any:
		var list []string
		for _, s := range a {
			list = append(list, fmt.Sprint(s))
		}
		return list
	case []string:
		return a
	case string:
		if a != "" {
			return strings.Split(a, ",")
		}
	}
	return nil
}

// parseTransport 分离 SNI 与 Host，保留各协议的嵌套参数。
func parseTransport(m fields) transport {
	t := transport{kind: str(m, "type"), network: first(str(m, "network"), "tcp"), sni: first(str(m, "servername"), str(m, "sni")), reality: sub(m, "reality-opts")}
	t.tls = m["tls"] == true || len(t.reality) > 0 || slices.Contains([]string{"trojan", "hysteria2", "hysteria", "tuic", "anytls", "trusttunnel", "masque"}, t.kind)
	t.opts = sub(m, t.network+"-opts")
	if t.network == "ws" && t.opts["v2ray-http-upgrade"] == true {
		t.network = "httpupgrade"
	}
	t.path = first(str(t.opts, "grpc-service-name"), str(t.opts, "path"))
	headers := sub(t.opts, "headers")
	t.host = first(str(headers, "Host"), str(headers, "host"), str(t.opts, "host"), str(t.opts, "grpc-authority"))
	if t.tls && t.sni == "" {
		t.sni = t.host
	}
	return t
}

// importURL 按清单拼装原生跳转。只传临时本机 URL，不能把订阅凭据嵌入 URL Scheme。
func (client Client) importURL(raw string, nodes bool, title string) string {
	pattern := client.Install
	if nodes {
		pattern = client.Subscription
	}
	if pattern == "" {
		return ""
	}
	resource, _ := json.Marshal(map[string][]string{"server_remote": {raw + ", tag=" + title + ", as-policy=static"}})
	return strings.NewReplacer("{raw}", raw, "{url}", url.QueryEscape(raw), "{resource}", url.QueryEscape(string(resource)), "{name}", url.QueryEscape(title)).Replace(pattern)
}

func (w *Workspace) target(name string) Client {
	for _, c := range w.index.Clients {
		if c.Name == name {
			return c
		}
	}
	return Client{}
}

// 每种输出只允许它能表达的传输组合，防止成功导入后静默退回 TCP。
func (c Client) transportReason(t transport, m fields) string {
	family := c.Family
	switch t.network {
	case "tcp":
	case "ws":
		if !slices.Contains([]string{"vmess", "vless", "trojan"}, t.kind) {
			return "此协议不能映射 WebSocket"
		}
		for name := range sub(t.opts, "headers") {
			if !strings.EqualFold(name, "host") && family != "sing" {
				return "无法保留自定义请求头"
			}
		}
	case "grpc":
		if family != "sing" && family != "egern" && family != "rocket" && !(family == "ini" && t.kind == "vless" && t.tls) {
			return "不支持此 gRPC 组合"
		}
		if family == "sing" && t.host != "" {
			return "无法保留 gRPC authority"
		}
	case "httpupgrade":
		if family != "sing" && family != "ini" {
			return "不支持 HTTPUpgrade"
		}
	case "xhttp":
		if family != "ini" || t.kind != "vless" {
			return "不支持此 XHTTP 组合"
		}
	default:
		return "无法保留该传输方式"
	}
	if t.network != "tcp" && !slices.Contains([]string{"vmess", "vless", "trojan"}, t.kind) {
		return "协议与传输方式不匹配"
	}
	if len(t.reality) > 0 {
		if t.kind != "vless" || family == "rocket" {
			return "该目标未适配此 REALITY 组合"
		}
		if str(t.reality, "public-key") == "" {
			return "REALITY 参数不完整"
		}
		sid := str(t.reality, "short-id")
		if _, err := hex.DecodeString(sid); err != nil || len(sid) > 16 {
			return "REALITY 短标识无效"
		}
		if family == "ini" && !slices.Contains([]string{"tcp", "grpc", "xhttp"}, t.network) {
			return "此客户端不能组合 REALITY 和该传输方式"
		}
		for k := range t.reality {
			if k != "public-key" && k != "short-id" {
				return "无法保留附加 REALITY 选项"
			}
		}
	}
	if family != "ini" && str(m, "flow") != "" && (t.kind != "vless" || !t.tls || t.network != "tcp" || family == "rocket") {
		return "无法保留此流控组合"
	}
	if str(m, "fingerprint") != "" {
		return "目标无法保留证书指纹校验"
	}
	if t.kind == "ss" && t.tls {
		return "无法保留 SS 额外的 TLS 层"
	}
	return ""
}

// 未识别的参数按名称报告类别，不回显来源的值。
func (c Client) reason(n flight, o Options) string {
	if n.issue != "" {
		return n.issue
	}
	m := n.config
	t := parseTransport(m)
	kind := t.kind
	if slices.Contains(o.Excluded, kind) {
		return "已在协议筛选中排除"
	}
	if c.Family == "mihomo" {
		return ""
	}
	if kind == "masque" {
		switch {
		case c.EndpointOption && m["masque-mode"] == "connect-ip":
			if !o.Endpoint {
				return "需要支持 MASQUE 端点的客户端版本"
			}
			return validateEndpoint(m)
		case c.Family == "rocket" && o.NodesOnly && m["masque-mode"] == nil:
			if m["private-key"] == nil || m["public-key"] == nil {
				return "密钥型 MASQUE 缺少配置"
			}
			return requiredFields(m, kind)
		}
	}
	if !slices.Contains(c.Protocols, kind) {
		return "目标不支持此协议"
	}
	if reason := requiredFields(m, kind); reason != "" {
		return reason
	}
	if kind == "vless" {
		if reason := vlessReason(c, t, m); reason != "" {
			return reason
		}
	}
	if c.LinksOnly {
		return c.linksReason(n, t)
	}
	if c.Family == "karing" || c.Family == "pharos" {
		return c.yamlReason(m, t)
	}
	if kind == "masque" && (m["masque-mode"] != "http-basic" || c.Family != "ini") {
		return "目标与当前 MASQUE 的认证或端点类型不匹配"
	}
	if kind == "snell" && m["obfs-opts"] != nil && shadowOptions(m) == nil && c.Family != "stash" {
		return "目标无法保留 Snell 混淆参数"
	}
	if c.Family == "rocket" && o.NodesOnly && kind != "wireguard" && kind != "snell" {
		return ""
	}
	if c.Family == "stash" && kind != "ss" {
		if t.network == "xhttp" || t.network == "httpupgrade" || m["dialer-proxy"] != nil {
			return "Stash 不支持此传输配置"
		}
		return ""
	}
	if why := c.extensionReason(m, t); why != "" {
		return why
	}
	if c.Family == "stash" {
		return ""
	}
	if o.NodesOnly && (c.Family == "ini" || c.Family == "rocket") && slices.Contains([]string{"wireguard", "snell"}, kind) {
		return "仅节点无法保留独立配置段"
	}
	if msg := c.transportReason(t, m); msg != "" {
		return msg
	}

	if why := c.optionsReason(t, m); why != "" {
		return why
	}
	return c.delimiters(t, m)
}

func (c Client) optionsReason(t transport, m fields) string {
	for k, v := range m {
		if v == nil || v == false || v == "" {
			continue
		}
		switch k {
		case "name", "type", "port", "server", "cipher", "password", "username", "uuid", "udp", "tls", "sni", "servername", "skip-cert-verify", "network", "flow", "reality-opts":
		case "encryption":
			if t.kind != "vless" || v != "none" && c.Family != "ini" {
				return "无法保留 VLESS 加密配置"
			}
		case "alterId":
			if str(m, k) != "0" && c.Family != "sing" && c.Family != "loon" {
				return "无法保留非零 alterId"
			}
		case "ws-opts", "grpc-opts", "xhttp-opts", "httpupgrade-opts":
			if reason := c.transportOptions(t, k); reason != "" {
				return reason
			}
		case "alpn":
			if c.Family == "egern" && t.kind != "tuic" {
				return "无法保留 ALPN"
			}
		case "client-fingerprint":
			if c.Family != "sing" {
				return "无法保留指定客户端指纹"
			}
		case "plugin", "plugin-opts":
			if t.kind != "ss" {
				return "未适配的传输插件"
			}
		case "masque-mode":
			if t.kind != "masque" {
				return "认证模式与协议不匹配"
			}
		case "obfs-opts":
			if shadowOptions(m) == nil {
				return "无法保留附加混淆参数"
			}
		case "quic":
			if t.kind != "trusttunnel" || c.Family != "ini" {
				return "当前客户端不支持该 QUIC 配置"
			}
		case "version", "psk":
			if t.kind != "snell" {
				return "不支持版本参数"
			}
		case "token", "heartbeat-interval":
			return "无法保留该协议的标识或心跳参数"
		case "obfs-password":
			if t.kind != "hysteria2" {
				return "不支持该混淆选项"
			}
		case "congestion-controller", "udp-relay-mode", "zero-rtt-handshake", "auth-str", "up", "down":
			if c.Family != "sing" {
				return "目标不支持该协议的附加参数"
			}
		case "protocol", "protocol-param", "obfs-param":
			if t.kind != "ssr" {
				return "不支持此协议选项"
			}
		case "obfs":
			if t.kind != "ssr" && t.kind != "hysteria2" {
				return "不支持此混淆参数"
			}
		case "private-key", "public-key", "pre-shared-key", "reserved", "ip", "ipv6", "mtu", "persistent-keepalive", "allowed-ips", "dns":
			if t.kind != "wireguard" {
				return "不支持密钥文件或扩展参数"
			}
			if c.Format == "conf" && slices.Contains([]string{"reserved", "persistent-keepalive", "allowed-ips"}, k) {
				return "此 WireGuard 扩展参数无法表达"
			}
		default:
			return "存在未适配的协议扩展参数"
		}
	}
	return ""
}

// 对每种传输的子字段单独校验，不丢弃自定义请求头或早期数据。
func (c Client) transportOptions(t transport, k string) string {
	if k != t.network+"-opts" && !(k == "ws-opts" && t.network == "httpupgrade" && t.opts["v2ray-http-upgrade"] == true) {
		return "传输参数与网络类型不匹配"
	}
	for field := range t.opts {
		switch field {
		case "headers":
			if t.network != "ws" {
				for k := range sub(t.opts, field) {
					if !strings.EqualFold(k, "host") {
						return "无法保留该传输的自定义请求头"
					}
				}
			}
		case "v2ray-http-upgrade", "v2ray-http-upgrade-fast-open":
			if t.network != "httpupgrade" {
				return "HTTPUpgrade 标记与传输不一致"
			}
		case "path", "host", "grpc-service-name", "grpc-authority", "mode":
		case "max-early-data", "early-data-header-name":
			if c.Family != "sing" {
				return "不支持 WebSocket 早期数据"
			}
		default:
			return "无法保留额外传输参数"
		}
	}
	return ""
}

// 分区文件的分隔符会改变凭据或破坏后续配置行。
func (c Client) delimiters(t transport, m fields) string {
	if c.Format == "conf" {
		for _, v := range []string{t.host, t.path, t.sni, str(m, "server"), str(m, "password"), str(m, "username"), str(m, "psk"), str(m, "auth-str"), str(m, "obfs-password")} {
			if strings.ContainsAny(v, ",\r\n\"#;") {
				return "目标文本格式无法保留参数中的分隔符"
			}
		}
	}
	return ""
}
