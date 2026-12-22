// Egern YAML 使用单键协议对象，不能与 Clash 的 type 字段混用。
package templates

import (
	"go.yaml.in/yaml/v3"
	"strings"
)

func egernNode(n flight) fields {
	m := n.config
	t := parseTransport(m)
	kind := t.kind
	body := fields{"name": n.name, "server": m["server"], "port": m["port"]}
	copyFields(body, m, map[string]string{"password": "password", "username": "username"})
	switch kind {
	case "ss":
		kind = "shadowsocks"
		body["method"] = strings.Replace(str(m, "cipher"), "chacha20-ietf-poly1305", "chacha20-poly1305", 1)
		if opts := sub(m, "plugin-opts"); opts != nil {
			copyFields(body, opts, map[string]string{"mode": "obfs", "host": "obfs_host"})
		}
	case "socks5", "http":
		if t.tls {
			if kind == "socks5" {
				kind = "socks5_tls"
			} else {
				kind = "https"
			}
		}
	case "vmess", "vless":
		body["user_id"] = m["uuid"]
		if kind == "vmess" {
			body["security"] = first(str(m, "cipher"), "auto")
			body["legacy"] = false
		} else if m["flow"] != nil {
			body["flow"] = m["flow"]
		}
		egernTransport(body, t)
	case "hysteria2":
		body["auth"] = m["password"]
		delete(body, "password")
	case "tuic":
		body["uuid"] = m["uuid"]
		alpn := splitValues(m["alpn"])
		if len(alpn) == 0 {
			alpn = []string{"h3"}
		}
		body["alpn"] = alpn
	case "wireguard":
		copyFields(body, m, map[string]string{"private-key": "private_key", "public-key": "peer_public_key", "ip": "local_ipv4", "ipv6": "local_ipv6", "pre-shared-key": "preshared_key", "mtu": "mtu", "persistent-keepalive": "keepalive", "reserved": "reserved", "dns": "dns_servers"})
	case "snell":
		copyFields(body, m, map[string]string{"psk": "psk", "version": "version"})
	case "trojan":
		if t.network == "ws" {
			ws := fields{"path": first(t.path, "/")}
			if t.host != "" {
				ws["host"] = t.host
			}
			body["websocket"] = ws
		}
	}
	if t.tls {
		if t.kind != "vmess" && t.kind != "vless" && t.sni != "" {
			body["sni"] = t.sni
		}
		body["skip_tls_verify"] = m["skip-cert-verify"] == true
	}
	if m["udp"] != nil {
		body["udp_relay"] = m["udp"]
	}
	return fields{kind: body}
}

func (w *Workspace) egern(c compiled) ([]byte, error) {
	var proxies, policies, rules []fields
	for _, n := range c.flights {
		proxies = append(proxies, egernNode(n))
	}
	for _, g := range c.policies {
		kind := "select"
		v := fields{"name": g.name, "policies": g.members}
		if len(c.providers) > 0 && (g.name == c.labels["manual"] || g.name == c.labels["auto"]) {
			v["urls"] = c.providers
			v["update_interval"] = providerInterval
		}
		if g.kind == "url-test" {
			kind = "auto_test"
			v["interval"] = interval
			v["tolerance"] = 100
			v["timeout"] = 5
		}
		policies = append(policies, fields{kind: v})
	}
	types := map[string]string{"DOMAIN": "domain", "DOMAIN-SUFFIX": "domain_suffix", "DOMAIN-KEYWORD": "domain_keyword", "DOMAIN-REGEX": "domain_regex", "IP-CIDR": "ip_cidr", "IP-CIDR6": "ip_cidr6"}
	err := w.walk(c, func(kind, value, dest string) {
		r := fields{"match": value, "policy": dest}
		if strings.HasPrefix(kind, "IP-CIDR") {
			r["no_resolve"] = true
		}
		rules = append(rules, fields{types[kind]: r})
	})
	if err != nil {
		return nil, err
	}
	rules = append(rules, fields{"default": fields{"policy": c.labels[c.plan.Final]}})
	return yaml.Marshal(fields{"proxies": proxies, "policy_groups": policies, "rules": rules})
}

// Egern 在传输对象内区分 TLS、WSS、gRPC 与 REALITY。
func egernTransport(body fields, t transport) {
	layer := t.network
	opts := fields{}
	if t.tls && t.sni != "" {
		opts["sni"] = t.sni
	}
	switch layer {
	case "tcp":
		if t.tls {
			layer = "tls"
		} else {
			layer = ""
		}
	case "ws":
		if t.tls {
			layer = "wss"
		}
		opts["path"] = first(t.path, "/")
		if t.host != "" {
			opts["headers"] = fields{"Host": t.host}
		}
	case "grpc":
		opts["service_name"] = strings.TrimPrefix(t.path, "/")
	}
	if len(t.reality) > 0 {
		opts["reality"] = fields{"public_key": t.reality["public-key"], "short_id": str(t.reality, "short-id")}
	}
	if layer != "" {
		body["transport"] = fields{layer: opts}
	}

}
