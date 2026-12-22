// 生成 sing-box JSON。WireGuard 使用 endpoints，普通节点进入 outbounds。
package templates

import (
	"encoding/json"
	"maps"
	"strconv"
	"strings"
)

// copyFields 只复制源配置中存在的映射项。
func copyFields(dst, src fields, keys map[string]string) {
	for key, target := range keys {
		if value, ok := src[key]; ok {
			dst[target] = value
		}
	}
}

func singTLS(t transport, m fields) fields {
	tls := fields{"enabled": true, "insecure": m["skip-cert-verify"] == true}
	if t.sni != "" {
		tls["server_name"] = t.sni
	}
	if alpn := splitValues(m["alpn"]); len(alpn) > 0 {
		tls["alpn"] = alpn
	}
	fp := str(m, "client-fingerprint")
	if len(t.reality) > 0 {
		reality := fields{"enabled": true}
		copyFields(reality, t.reality, map[string]string{"public-key": "public_key", "short-id": "short_id"})
		tls["reality"] = reality
		fp = first(fp, "chrome")
	}
	if fp != "" {
		tls["utls"] = fields{"enabled": true, "fingerprint": fp}
	}
	return tls
}

func singTransport(t transport) fields {
	tr := fields{"type": t.network}
	switch t.network {
	case "grpc":
		tr["service_name"] = strings.TrimPrefix(t.path, "/")
	case "ws":
		copyFields(tr, t.opts, map[string]string{"headers": "headers", "path": "path", "max-early-data": "max_early_data", "early-data-header-name": "early_data_header_name"})
		if tr["headers"] == nil && t.host != "" {
			tr["headers"] = fields{"Host": t.host}
		}
	case "httpupgrade":
		tr["host"] = t.host
		tr["path"] = t.path
	}
	return tr
}

func wireguardEndpoint(n flight) fields {
	m := n.config
	peer := fields{"address": m["server"], "port": m["port"], "public_key": m["public-key"], "allowed_ips": []string{"0.0.0.0/0", "::/0"}}
	copyFields(peer, m, map[string]string{"pre-shared-key": "pre_shared_key", "allowed-ips": "allowed_ips", "persistent-keepalive": "persistent_keepalive_interval", "reserved": "reserved"})
	var addrs []string
	for _, key := range []string{"ip", "ipv6"} {
		ip := str(m, key)
		if ip == "" {
			continue
		}
		if !strings.Contains(ip, "/") {
			if key == "ip" {
				ip += "/32"
			} else {
				ip += "/128"
			}
		}
		addrs = append(addrs, ip)
	}
	out := fields{"type": "wireguard", "tag": n.name, "private_key": m["private-key"], "address": addrs, "peers": []fields{peer}}
	if m["mtu"] != nil {
		out["mtu"] = m["mtu"]
	}
	return out
}

func singNode(n flight) fields {
	m := n.config
	t := parseTransport(m)
	out := fields{"type": t.kind, "tag": n.name, "server": m["server"], "server_port": m["port"]}
	copyFields(out, m, map[string]string{"username": "username", "uuid": "uuid", "password": "password", "flow": "flow"})
	switch t.kind {
	case "ss":
		out["type"] = "shadowsocks"
		out["method"] = m["cipher"]
		singPlugin(out, m)
	case "socks5":
		out["type"] = "socks"
		out["version"] = "5"
	case "vmess":
		out["security"] = first(str(m, "cipher"), "auto")
		copyFields(out, m, map[string]string{"alterId": "alter_id"})
	case "hysteria2":
		if m["obfs"] != nil {
			out["obfs"] = fields{"type": m["obfs"], "password": m["obfs-password"]}
		}
	case "hysteria":
		out["auth_str"] = first(str(m, "auth-str"), str(m, "password"))
		delete(out, "password")
	case "tuic":
		copyFields(out, m, map[string]string{"congestion-controller": "congestion_control", "udp-relay-mode": "udp_relay_mode", "zero-rtt-handshake": "zero_rtt_handshake"})
	case "snell":
		out["psk"] = m["psk"]
		out["version"] = 4
	case "ssh":
		out["user"] = m["username"]
		delete(out, "username")
	}
	if t.kind == "hysteria" || t.kind == "hysteria2" {
		for _, key := range []string{"up", "down"} {
			if m[key] != nil {
				v, _ := strconv.Atoi(strings.TrimSpace(strings.TrimSuffix(strings.ToLower(str(m, key)), "mbps")))
				out[key+"_mbps"] = v
			}
		}
	}
	if t.tls {
		out["tls"] = singTLS(t, m)
	}
	if t.network != "tcp" {
		out["transport"] = singTransport(t)
	}
	return out
}

// 连续同类规则合并为数组，仍保持不同目标之间的真实先后顺序。
func (w *Workspace) sing(c compiled, full bool) ([]byte, error) {
	outs := []fields{}
	occupied := map[string]bool{}
	for _, name := range c.labels {
		occupied[name] = true
	}
	var endpoints []fields
	for _, n := range c.flights {
		if n.config["type"] == "masque" {
			endpoint := maps.Clone(sub(n.config, "endpoint"))
			endpoint["tag"] = n.name
			endpoints = append(endpoints, endpoint)
		} else if n.config["type"] == "wireguard" {
			endpoints = append(endpoints, wireguardEndpoint(n))
		} else {
			outs = addSingNode(outs, n, occupied)
		}
	}
	file := fields{"outbounds": outs}
	if len(endpoints) > 0 {
		file["endpoints"] = endpoints
	}
	if !full {
		return json.MarshalIndent(file, "", "  ")
	}
	outs = append(outs, fields{"type": "direct", "tag": "DIRECT"})
	for _, g := range c.policies {
		kind := "selector"
		if g.kind == "url-test" {
			kind = "urltest"
		}
		outs = append(outs, fields{"type": kind, "tag": g.name, "outbounds": g.members})
	}
	file["outbounds"] = outs
	definitions := w.singSets(&c)
	var rules []fields
	var prev, policy string
	err := w.walk(c, func(kind, value, dest string) {
		field := "ip_cidr"
		if kind == "SRS" {
			field = "rule_set"
		} else if kind == "DOMAIN" {
			field = "domain"
		} else if kind == "DOMAIN-SUFFIX" {
			field = "domain_suffix"
		} else if kind == "DOMAIN-REGEX" {
			field = "domain_regex"
		} else if kind == "DOMAIN-KEYWORD" {
			field = "domain_keyword"
		}
		if field != prev || dest != policy {
			r := fields{"action": "route", "outbound": dest}
			if dest == "REJECT" {
				r = fields{"action": "reject"}
			}
			r[field] = []string{}
			rules = append(rules, r)
			prev = field
			policy = dest
		}
		r := rules[len(rules)-1]
		r[field] = append(r[field].([]string), value)
	})
	if err != nil {
		return nil, err
	}
	route := fields{"rules": rules, "final": c.labels[c.plan.Final]}
	if len(definitions) > 0 {
		route["rule_set"] = definitions
	}
	if c.plan.Final == "REJECT" {
		delete(route, "final")
		route["rules"] = append(rules, fields{"action": "reject"})
	}
	file["route"] = route
	return json.MarshalIndent(file, "", "  ")
}
