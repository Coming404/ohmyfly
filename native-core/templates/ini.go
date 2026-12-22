// 分区格式共用有序输出，但各客户端的认证、传输与策略语法分别映射。
package templates

import (
	"bytes"
	"fmt"
	"net"
	"strconv"
	"strings"
)

func putKV(parts *[]string, key, value string) {
	if value != "" {
		*parts = append(*parts, key+"="+value)
	}
}
func endpoint(m fields) string { return net.JoinHostPort(str(m, "server"), str(m, "port")) }

func surgeNode(n flight, family string) string {
	m := n.config
	t := parseTransport(m)
	kind := t.kind
	if kind == "wireguard" {
		return fmt.Sprintf("%s = wireguard, section-name=wg%d", n.name, n.id)
	}
	v := []string{kind, str(m, "server"), str(m, "port")}
	pwd, user := str(m, "password"), str(m, "username")
	switch kind {
	case "ss":
		v = append(v, "encrypt-method="+str(m, "cipher"), "password="+pwd)
	case "vmess", "vless":
		v = append(v, "username="+str(m, "uuid"))
		if kind == "vmess" {
			v = append(v, "vmess-aead=true")
			if m["cipher"] == "aes-128-gcm" || m["cipher"] == "chacha20-ietf-poly1305" {
				putKV(&v, "encrypt-method", str(m, "cipher"))
			}
		} else {
			putKV(&v, "flow", str(m, "flow"))
			if m["encryption"] != "none" {
				putKV(&v, "encryption", str(m, "encryption"))
			}
		}
		if t.tls && len(t.reality) == 0 {
			v = append(v, "tls=true")
		}
	case "tuic":
		v[0] = "tuic-v5"
		v = append(v, "uuid="+str(m, "uuid"), "password="+pwd)
	case "snell":
		v = append(v, "psk="+str(m, "psk"))
		putKV(&v, "version", str(m, "version"))
	case "socks5", "http":
		if t.tls {
			if kind == "http" {
				v[0] = "https"
			} else {
				v[0] = "socks5-tls"
			}
		}
		if user != "" || pwd != "" {
			v = append(v, user, pwd)
		}
	case "trusttunnel":
		v[0] = "trust-tunnel"
		putKV(&v, "username", user)
		putKV(&v, "password", pwd)
		if m["quic"] == true {
			v = append(v, "h3=true")
		}
	case "masque", "ssh":
		putKV(&v, "username", user)
		putKV(&v, "password", pwd)
	case "ssr":
		v[0] = "ssr"
		v = append(v, "encrypt-method="+str(m, "cipher"), "password="+pwd)
		ssr(&v, m, false)
	case "hysteria":
		putKV(&v, "auth", pwd)
	default:
		v = append(v, "password="+pwd)
	}
	v = surgeTransport(v, m, t)
	if kind == "ss" || kind == "socks5" {
		v = append(v, "udp-relay="+fmt.Sprint(m["udp"] != false))
	}
	appendProfileExtras(&v, m, family)
	return n.name + " = " + strings.Join(v, ", ")
}

func ssr(parts *[]string, m fields, qx bool) {
	prefix, param := "", "obfs-param"
	if qx {
		prefix = "ssr-"
		param = "obfs-host"
	}
	putKV(parts, prefix+"protocol", first(str(m, "protocol"), "origin"))
	putKV(parts, prefix+"protocol-param", str(m, "protocol-param"))
	putKV(parts, "obfs", first(str(m, "obfs"), "plain"))
	putKV(parts, param, str(m, "obfs-param"))
}

func loonNode(n flight) string {
	m := n.config
	t := parseTransport(m)
	kind := t.kind
	v := []string{kind, str(m, "server"), str(m, "port")}
	pwd := strconv.Quote(str(m, "password"))
	switch kind {
	case "ss", "ssr":
		v[0] = "Shadowsocks"
		v = append(v, str(m, "cipher"), pwd)
		if kind == "ssr" {
			v[0] += "R"
			ssr(&v, m, false)
		}
		v = append(v, "udp="+fmt.Sprint(m["udp"] != false))
	case "vless", "vmess":
		if kind == "vmess" {
			v = append(v, first(str(m, "cipher"), "auto"))
		} else {
			v[0] = "VLESS"
		}
		v = append(v, strconv.Quote(str(m, "uuid")), "transport="+t.network, "over-tls="+fmt.Sprint(t.tls))
		if kind == "vmess" {
			putKV(&v, "alterId", first(str(m, "alterId"), "0"))
		}
		putKV(&v, "flow", str(m, "flow"))
	case "socks5", "http":
		if t.tls {
			if kind == "http" {
				v[0] = "https"
			} else {
				v = append(v, "over-tls=true")
			}
		}
		if str(m, "username") != "" || str(m, "password") != "" {
			v = append(v, str(m, "username"), pwd)
		}
	default:
		v = append(v, pwd)
		if t.network != "tcp" {
			putKV(&v, "transport", t.network)
		}
	}
	putKV(&v, "host", t.host)
	putKV(&v, "path", t.path)
	if kind == "socks5" || kind == "http" {
		putKV(&v, "sni", t.sni)
	} else {
		putKV(&v, "tls-name", t.sni)
	}
	if len(t.reality) > 0 {
		putKV(&v, "public-key", strconv.Quote(str(t.reality, "public-key")))
		putKV(&v, "short-id", str(t.reality, "short-id"))
	}
	appendProfileExtras(&v, m, "loon")
	if m["skip-cert-verify"] == true {
		v = append(v, "skip-cert-verify=true")
	}
	return n.name + " = " + strings.Join(v, ", ")
}

func qxNode(n flight) string {
	m := n.config
	t := parseTransport(m)
	kind := t.kind
	var v []string
	switch kind {
	case "ss", "ssr":
		if kind == "ssr" {
			ssr(&v, m, true)
		}
		kind = "shadowsocks"
		putKV(&v, "method", str(m, "cipher"))
	case "vmess", "vless":
		method := "none"
		if kind == "vmess" {
			method = first(str(m, "cipher"), "aes-128-gcm")
			if method == "auto" {
				method = "aes-128-gcm"
			}
		}
		v = append(v, "method="+method, "password="+str(m, "uuid"))
	}
	putKV(&v, "username", str(m, "username"))
	putKV(&v, "password", str(m, "password"))
	if t.network == "ws" {
		obfs := "ws"
		if t.tls {
			obfs = "wss"
		}
		putKV(&v, "obfs", obfs)
		putKV(&v, "obfs-host", t.host)
		putKV(&v, "obfs-uri", first(t.path, "/"))
	} else if t.tls {
		if kind == "vmess" || kind == "vless" {
			v = append(v, "obfs=over-tls")
			putKV(&v, "obfs-host", t.sni)
		} else {
			v = append(v, "over-tls=true")
		}
	}
	if t.tls {
		putKV(&v, "tls-host", t.sni)
		putKV(&v, "tls-verification", fmt.Sprint(m["skip-cert-verify"] != true))
	}
	appendProfileExtras(&v, m, "qx")
	putKV(&v, "reality-base64-pubkey", str(t.reality, "public-key"))
	putKV(&v, "reality-hex-shortid", str(t.reality, "short-id"))
	v = append(v, "udp-relay="+fmt.Sprint(m["udp"] != false), "tag="+n.name)
	return kind + "=" + endpoint(m) + ", " + strings.Join(v, ", ")
}

// 独立配置段不允许进入仅节点列表。
func wireguardSection(n flight) string {
	m := n.config
	var out strings.Builder
	fmt.Fprintf(&out, "\n[WireGuard wg%d]\nprivate-key = %s\n", n.id, str(m, "private-key"))
	for _, field := range [][2]string{{"ip", "self-ip"}, {"ipv6", "self-ip-v6"}, {"mtu", "mtu"}} {
		if m[field[0]] != nil {
			fmt.Fprintf(&out, "%s = %s\n", field[1], str(m, field[0]))
		}
	}
	if m["dns"] != nil {
		fmt.Fprintf(&out, "dns-server = %s\n", strings.Join(splitValues(m["dns"]), ", "))
	}
	peer := "public-key = " + str(m, "public-key") + ", allowed-ips = \"0.0.0.0/0, ::/0\", endpoint = " + endpoint(m)
	if m["pre-shared-key"] != nil {
		peer += ", preshared-key = " + str(m, "pre-shared-key")
	}
	return out.String() + "peer = (" + peer + ")\n"
}

// ini 按客户端规范生成段落；配置列表不携带其他段。
func (w *Workspace) ini(c compiled, client Client, full bool) ([]byte, error) {
	var out bytes.Buffer
	family := client.Family
	qx := family == "qx"
	names := c.providerNames()
	if full {
		if qx {
			out.WriteString("[general]\n\n[dns]\n\n[policy]\n")
			for _, g := range c.policies {
				out.WriteString(c.iniPolicy(g, names))
			}
			out.WriteString("\n[server_remote]\n")
			c.remoteSection(&out, names)
			out.WriteString("[filter_remote]\n[rewrite_remote]\n[server_local]\n")
		} else {
			out.WriteString("[General]\n\n[Proxy]\n")
		}
	}
	var sections []string
	for _, n := range c.flights {
		switch family {
		case "qx":
			out.WriteString(qxNode(n))
		case "loon":
			out.WriteString(loonNode(n))
		default:
			out.WriteString(surgeNode(n, family))
			if n.config["type"] == "wireguard" {
				sections = append(sections, wireguardSection(n))
			}
		}
		out.WriteByte('\n')
	}
	if !full {
		return out.Bytes(), nil
	}
	if qx {
		out.WriteString("\n[filter_local]\n")
	} else {
		for _, section := range sections {
			out.WriteString(section)
		}
		if family == "loon" {
			c.remoteSection(&out, names)
		}
		out.WriteString("\n[Proxy Group]\n")
		if family == "ini" {
			c.remoteSection(&out, names)
		}
		for _, g := range c.policies {
			out.WriteString(c.iniPolicy(g, names))
		}
		out.WriteString("\n[Rule]\n")
	}
	qtypes := map[string]string{"DOMAIN": "host", "DOMAIN-SUFFIX": "host-suffix", "DOMAIN-KEYWORD": "host-keyword", "IP-CIDR": "ip-cidr", "IP-CIDR6": "ip6-cidr"}
	err := w.walk(c, func(kind, value, dest string) {
		suffix := ""
		if qx {
			kind = qtypes[kind]
		} else if strings.HasPrefix(kind, "IP-") {
			suffix = ",no-resolve"
		}
		fmt.Fprintf(&out, "%s,%s,%s%s\n", kind, value, dest, suffix)
	})
	if err != nil {
		return nil, err
	}
	fmt.Fprintf(&out, "FINAL,%s\n", c.labels[c.plan.Final])
	if qx {
		out.WriteString("\n[rewrite_local]\n[task_local]\n[http_backend]\n[mitm]\n")
	}
	return out.Bytes(), nil
}

// 传输字段必须位于协议认证之后，不能与插件混写。
func surgeTransport(v []string, m fields, t transport) []string {
	if t.tls {
		putKV(&v, "sni", t.sni)
		if m["skip-cert-verify"] == true {
			v = append(v, "skip-cert-verify=true")
		}
	}
	putKV(&v, "reality-public-key", str(t.reality, "public-key"))
	putKV(&v, "reality-short-id", str(t.reality, "short-id"))
	switch t.network {
	case "ws", "httpupgrade":
		v = append(v, "ws=true", "ws-path="+first(t.path, "/"))
		if t.network == "httpupgrade" {
			v = append(v, "ws-http-upgrade=true")
		}
		if t.host != "" {
			v = append(v, "ws-headers=Host:"+t.host)
		}
	case "grpc":
		v = append(v, "grpc=true")
		putKV(&v, "grpc-service-name", t.path)
		putKV(&v, "grpc-authority", t.host)
	case "xhttp":
		v = append(v, "xhttp=true")
		putKV(&v, "xhttp-path", t.path)
		putKV(&v, "xhttp-host", t.host)
		if t.opts["mode"] != "auto" {
			putKV(&v, "xhttp-mode", str(t.opts, "mode"))
		}
	}
	return v
}
