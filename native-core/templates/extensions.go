// 客户端扩展字段按语义保留；不在目标范围内的组合明确返回原因。
package templates

import (
	"encoding/hex"
	"fmt"
	"slices"
	"strconv"
	"strings"
)

func (c Client) extensionReason(m fields, t transport) string {
	if m["plugin"] == "shadow-tls" || shadowOptions(m) != nil {
		if why := c.shadowReason(m, t); why != "" {
			return why
		}
	}
	if t.kind == "ss" {
		if len(c.Ciphers) > 0 && !slices.Contains(c.Ciphers, strings.ToLower(str(m, "cipher"))) {
			return "不支持此 Shadowsocks 加密方式"
		}
		if why := c.pluginReason(m); why != "" {
			return why
		}
	}
	if t.kind == "tuic" && (str(m, "token") != "" || str(m, "uuid") == "") {
		return "目标只适配 TUIC v5"
	}
	if t.kind == "snell" && c.Family == "sing" && str(m, "version") != "4" {
		return "目标只适配 Snell v4"
	}
	if t.kind == "wireguard" && c.Family == "sing" && m["dns"] != nil {
		return "无法保留 WireGuard 独立 DNS"
	}
	if t.kind == "wireguard" && c.Family == "egern" && m["allowed-ips"] != nil {
		return "无法保留 WireGuard 路由限制"
	}
	if t.kind == "trojan" && c.Family == "egern" && t.network == "grpc" {
		return "不支持 Trojan 的 gRPC 传输"
	}
	if t.kind == "hysteria2" && m["obfs"] != nil && (str(m, "obfs") != "salamander" || str(m, "obfs-password") == "" || c.Family == "egern") {
		return "无法保留 Hysteria2 混淆"
	}
	if t.kind == "vless" && str(m, "flow") != "" && !slices.Contains([]string{"xtls-rprx-vision", "xtls-rprx-vision-udp443"}, str(m, "flow")) {
		return "不支持该 VLESS 流控"
	}
	if c.Family == "egern" && len(t.reality) > 0 && t.network != "tcp" {
		return "此 REALITY 传输无法保留"
	}
	if c.Format == "conf" {
		for _, v := range m {
			if strings.ContainsAny(fmt.Sprint(v), "\r\n\x00") {
				return "配置参数含有换行或控制符"
			}
		}
		if ap := splitValues(m["alpn"]); len(ap) > 1 && c.Family != "qx" {
			return "无法保留多个 ALPN 值"
		}
	}
	if c.Family == "sing" {
		for _, k := range []string{"up", "down"} {
			if m[k] != nil {
				if v, err := strconv.Atoi(strings.TrimSpace(strings.TrimSuffix(strings.ToLower(str(m, k)), "mbps"))); err != nil || v < 1 {
					return "无法识别速率单位"
				}
			}
		}
	}
	return ""
}

func (c Client) pluginReason(m fields) string {
	name := str(m, "plugin")
	if name == "shadow-tls" {
		return ""
	}
	if name == "" && m["plugin-opts"] == nil {
		return ""
	}
	opts := sub(m, "plugin-opts")
	if name == "obfs" || name == "obfs-local" {
		if mode := str(opts, "mode"); mode != "tls" && mode != "http" {
			return "不支持该混淆模式"
		}
	} else if name == "v2ray-plugin" {
		if !slices.Contains([]string{"sing", "rocket", "qx"}, c.Family) {
			return "无法保留 v2ray-plugin"
		}
		if mode := str(opts, "mode"); mode != "" && mode != "websocket" {
			return "不支持此插件传输模式"
		}
		if opts["mux"] != nil && c.Family != "sing" {
			return "不能保留插件复用开关"
		}
	} else {
		return "当前目标不能表达该插件"
	}
	for k, v := range opts {
		if !slices.Contains([]string{"mode", "host", "path", "tls", "mux"}, k) || strings.ContainsAny(fmt.Sprint(v), ";\r\n,\"\\") {
			return "无法保留该插件参数"
		}
	}
	return ""
}

func appendProfileExtras(v *[]string, m fields, family string) {
	if opts := shadowOptions(m); opts != nil {
		putKV(v, "shadow-tls-password", strings.ReplaceAll(str(opts, "password"), "%", "%25"))
		putKV(v, "shadow-tls-sni", str(opts, "host"))
		putKV(v, "shadow-tls-version", str(opts, "version"))
	} else if m["type"] == "ss" && m["plugin"] != nil {
		o := sub(m, "plugin-opts")
		mode := str(o, "mode")
		if m["plugin"] == "v2ray-plugin" {
			mode = "ws"
			if o["tls"] == true {
				mode = "wss"
			}
			putKV(v, "obfs-uri", str(o, "path"))
		}
		putKV(v, "obfs", mode)
		putKV(v, "obfs-host", str(o, "host"))
	}
	if m["type"] == "hysteria2" {
		key := "salamander-password"
		if family == "rocket" {
			key = "obfsParam"
		}
		putKV(v, key, str(m, "obfs-password"))
	}
	protocols := splitValues(m["alpn"])
	if family == "qx" {
		var b []byte
		for _, s := range protocols {
			b = append(b, byte(len(s)))
			b = append(b, []byte(s)...)
		}
		putKV(v, "tls-alpn", hex.EncodeToString(b))
		putKV(v, "vless-flow", strings.TrimSuffix(str(m, "flow"), "-udp443"))
	} else {
		putKV(v, "alpn", strings.Join(protocols, ","))
	}
}

func singPlugin(out, m fields) {
	if m["plugin"] == nil || m["plugin"] == "shadow-tls" {
		return
	}
	o := sub(m, "plugin-opts")
	var opts []string
	if m["plugin"] == "v2ray-plugin" {
		out["plugin"] = "v2ray-plugin"
		opts = []string{"mode=websocket"}
		if o["tls"] == true {
			opts = append(opts, "tls")
		}
		if o["mux"] != nil {
			if o["mux"] == true {
				opts = append(opts, "mux=1")
			} else {
				opts = append(opts, "mux=0")
			}
		}
		putKV(&opts, "host", str(o, "host"))
		putKV(&opts, "path", str(o, "path"))
	} else {
		out["plugin"] = "obfs-local"
		putKV(&opts, "obfs", str(o, "mode"))
		putKV(&opts, "obfs-host", str(o, "host"))
	}
	out["plugin_opts"] = strings.Join(opts, ";")
}
