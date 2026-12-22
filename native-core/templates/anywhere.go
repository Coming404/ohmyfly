// Anywhere 只在明确协商 AJSON/1 时接收结构化代理。普通文本不得悄悄更改证书选项。
package templates

import (
	"encoding/json"
	"net/url"
	"slices"
	"strings"
)

const anywhereFormat = "X-Anywhere-Format"

// 仅协商确定的版本；旧客户端照常取得逐行链接。
func acceptsDocument(value string) bool {
	for _, v := range strings.Split(value, ",") {
		if strings.EqualFold(strings.TrimSpace(v), "ajson/1") {
			return true
		}
	}
	return false
}

var anywhereFingerprints = map[string]string{
	"chrome": "chrome_133", "ios": "chrome_120", "safari": "safari_26", "firefox": "firefox_148", "edge": "edge_106",
	"random": "", "randomized": "",
}

// 客户端只识别带版本的原生指纹名称，不能把任意未知值当默认。
func anywhereFingerprint(v string) (string, bool) {
	if mapped, ok := anywhereFingerprints[strings.ToLower(v)]; ok {
		return mapped, true
	}
	return v, slices.Contains([]string{"", "chrome_133", "chrome_120", "chrome_106", "firefox_148", "firefox_120", "safari_26", "edge_106", "non_browser"}, v)
}

// 统一分享文件和 HTTP 订阅链接的参数命名。
func anywhereLink(n flight) string {
	link := canonical(n)
	if link == "" || n.config["type"] == "ss" {
		return link
	}
	u, err := url.Parse(link)
	if err != nil {
		return ""
	}
	q := u.Query()
	if n.config["network"] == "grpc" && q.Get("host") != "" {
		q.Set("authority", q.Get("host"))
		q.Del("host")
	}
	if fp, ok := anywhereFingerprint(q.Get("fp")); !ok {
		return ""
	} else if fp != "" {
		q.Set("fp", fp)
	} else {
		q.Del("fp")
	}
	if n.config["type"] == "socks5" {
		q = nil
	}
	u.RawQuery = q.Encode()
	return u.String()
}

// 仅可无损表达的 TLS 类型可以使用文档专有选项，REALITY 不走该路径。
func anywhereStructured(n flight) fields {
	m := n.config
	t := parseTransport(m)
	if m["skip-cert-verify"] != true || !t.tls || len(t.reality) != 0 || m["ech-opts"] != nil || m["udp"] == false || anywhereLink(n) == "" {
		return nil
	}
	if t.network != "tcp" && !(t.network == "httpupgrade" && t.kind == "vless") {
		return nil
	}
	fp, _ := anywhereFingerprint(str(m, "client-fingerprint"))
	security := fields{"type": "tls", "insecure": true, "fingerprint": first(fp, "plain")}
	if t.sni != "" {
		security["sni"] = t.sni
	}
	if alpn := splitValues(m["alpn"]); len(alpn) > 0 {
		security["alpn"] = alpn
	}
	out := fields{"name": n.name, "protocol": t.kind, "server": m["server"], "port": m["port"], "security": security}
	switch t.kind {
	case "vless":
		copyFields(out, m, map[string]string{"uuid": "uuid", "flow": "flow", "encryption": "encryption"})
		if t.network == "httpupgrade" {
			out["transport"] = fields{"type": t.network, "host": t.host, "path": t.path}
		}
	case "trojan", "anytls":
		out["password"] = m["password"]
	default:
		return nil
	}
	return out
}

// 文本版和结构化版保留独立计数；仅按协议明确不兼容的条目不能混入普通链接。
func (out *Output) anywhere(nodes []flight, name string) error {
	urls := make([]string, 0, len(nodes))
	proxies := make([]any, 0, len(nodes))
	for _, n := range nodes {
		if n.config["skip-cert-verify"] == true {
			proxies = append(proxies, anywhereStructured(n))
			out.Structured++
			continue
		}
		link := anywhereLink(n)
		urls = append(urls, link)
		proxies = append(proxies, link)
	}
	if len(urls) > 0 {
		out.Data = []byte(strings.Join(urls, "\n") + "\n")
	}
	if out.Structured == 0 {
		return nil
	}
	raw, err := json.Marshal(fields{"anywhere": 1, "name": name, "proxies": proxies})
	if err != nil {
		return err
	}
	out.Document = raw
	if len(urls) == 0 {
		out.Data = raw
	}
	return nil
}
