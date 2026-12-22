// 仅节点时优先使用规范分享链接；无法以链接无损表达的组合整体转结构化 YAML。
package templates

import (
	"encoding/base64"
	"encoding/json"
	"go.yaml.in/yaml/v3"
	"net/url"
	"strings"
)

func rocketLinks(nodes []flight) ([]byte, string, error) {
	var links []string
	for _, n := range nodes {
		link := canonical(n)
		if link == "" || len(sub(n.config, "reality-opts")) != 0 {
			proxies := make([]fields, 0, len(nodes))
			for _, x := range nodes {
				proxies = append(proxies, x.config)
			}
			data, err := yaml.Marshal(fields{"proxies": proxies})
			return data, "yaml", err
		}
		links = append(links, link)
	}
	return []byte(base64.StdEncoding.EncodeToString([]byte(strings.Join(links, "\n")))), "txt", nil
}

func canonical(n flight) string {
	m := n.config
	t := parseTransport(m)
	// 结构化参数不能只写成普通 TLS 链接，交给 YAML 路径完整保留。
	if len(t.reality) != 0 {
		if t.kind != "vless" || str(t.reality, "public-key") == "" {
			return ""
		}
		for k := range t.reality {
			if k != "public-key" && k != "short-id" {
				return ""
			}
		}
	}
	if t.kind == "wireguard" {
		return wireguardLink(n)
	}
	q := url.Values{}
	if t.kind == "ss" && (t.tls || t.network != "tcp") || !transportLink(t, q) {
		return ""
	}
	if !linkFields(m, t) {
		return ""
	}
	u := url.URL{Scheme: t.kind, Host: endpoint(m), Fragment: n.name}
	switch t.kind {
	case "http", "socks5":
		if t.tls || t.network != "tcp" || t.sni != "" || m["skip-cert-verify"] == true || m["alpn"] != nil || m["client-fingerprint"] != nil {
			return ""
		}
		if m["username"] != nil || m["password"] != nil {
			u.User = url.UserPassword(str(m, "username"), str(m, "password"))
		}
		return u.String()
	case "ss":
		encoded := base64.RawURLEncoding.EncodeToString([]byte(str(m, "cipher") + ":" + str(m, "password")))
		u.User = url.User(encoded)
		return u.String()
	case "vmess":
		if m["skip-cert-verify"] == true || m["alpn"] != nil || m["client-fingerprint"] != nil {
			return ""
		}
		data := fields{"v": "2", "ps": n.name, "add": m["server"], "port": str(m, "port"), "id": m["uuid"], "aid": first(str(m, "alterId"), "0"), "scy": first(str(m, "cipher"), "auto"), "net": t.network, "type": "none", "host": t.host, "path": t.path, "sni": t.sni}
		if t.tls {
			data["tls"] = "tls"
		}
		body, err := json.Marshal(data)
		if err != nil {
			return ""
		}
		return "vmess://" + base64.StdEncoding.EncodeToString(body)
	case "vless":
		u.User = url.User(str(m, "uuid"))
		q.Set("encryption", first(str(m, "encryption"), "none"))
	case "trojan", "hysteria2", "anytls":
		u.User = url.User(str(m, "password"))
	default:
		return ""
	}
	addLinkTransport(q, m, t)
	u.RawQuery = q.Encode()
	return u.String()
}

// 链接不具备所有结构化字段；仅在确实可以表达时才进入序列化。
func linkFields(m fields, t transport) bool {
	for key := range m {
		switch key {
		case "username":
			if t.kind != "socks5" && t.kind != "http" {
				return false
			}
		case "udp":
			if m["udp"] == false {
				return false
			}
		case "encryption":
			if t.kind != "vless" {
				return false
			}
		case "xhttp-opts", "httpupgrade-opts":
			if key != t.network+"-opts" {
				return false
			}
		case "name", "server", "port", "password", "uuid", "type", "cipher", "network", "ws-opts", "grpc-opts", "tls", "sni", "servername", "skip-cert-verify", "flow", "client-fingerprint", "reality-opts", "alpn", "alterId":
		default:
			return false
		}
	}
	return true
}

// TLS 与传输参数使用同一套查询字段命名。
func addLinkTransport(q url.Values, m fields, t transport) {
	if t.tls {
		q.Set("security", "tls")
	}
	if len(t.reality) != 0 {
		q.Set("security", "reality")
		q.Set("pbk", str(t.reality, "public-key"))
		if sid := str(t.reality, "short-id"); sid != "" {
			q.Set("sid", sid)
		}
	}
	if t.sni != "" {
		q.Set("sni", t.sni)
	}
	if t.network != "tcp" {
		q.Set("type", t.network)
	}
	if t.path != "" {
		if t.network == "grpc" {
			q.Set("serviceName", t.path)
		} else {
			q.Set("path", t.path)
		}
	}
	if t.host != "" {
		q.Set("host", t.host)
	}
	if m["skip-cert-verify"] == true {
		q.Set("allowInsecure", "1")
	}
	for k, v := range map[string]string{"fp": str(m, "client-fingerprint"), "flow": str(m, "flow"), "alpn": strings.Join(splitValues(m["alpn"]), ",")} {
		if v != "" {
			q.Set(k, v)
		}
	}

}
