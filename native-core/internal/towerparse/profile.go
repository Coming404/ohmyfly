// 仅在专用分区内解析节点。DNS、重写、策略和脚本中的网址不属于航班。
package towerparse

import (
	"bufio"
	"context"
	"io"
	"net/url"
	"regexp"
	"strconv"
	"strings"

	"github.com/Coming404/ohmyfly/native-core/internal/flight"
)

var profileSection = regexp.MustCompile(`(?mi)^[ \t]*\[proxy\][ \t]*\r?$`)
var profileLine = regexp.MustCompile(`(?mi)^[^\r\n=]+=[ \t]*(?:(?:snell|ss)[ \t]*,[^\r\n]+,[^\r\n,]+,[^\r\n]*=|masque[ \t]*,)`)
var adjacentLinks = regexp.MustCompile(`[\t ]+[A-Za-z][A-Za-z0-9+.-]*://`)

// 仅在下一个 URI 前切分，保留带空格的原始节点备注。
func emitLinkLine(text string, yield func(string) bool) bool {
	if !schemeLine.MatchString(text) {
		return yield(text)
	}
	for {
		at := adjacentLinks.FindStringIndex(text)
		if at == nil {
			return yield(text)
		}
		if !yield(strings.TrimSpace(text[:at[0]])) {
			return false
		}
		text = strings.TrimLeft(text[at[0]:], " \t")
	}
}

// profile 既支持单独复制的代理行，也支持完整分区文档。
func parseProfile(ctx context.Context, source io.Reader, sections bool, emit func(flight.Flight) error, stats Stats) (Stats, error) {
	sc := bufio.NewScanner(source)
	sc.Buffer(make([]byte, scanInitialBufferBytes), maxScanLineBytes)
	active := !sections
	line := 0
	for sc.Scan() {
		if err := ctx.Err(); err != nil {
			return stats, err
		}
		line++
		s := strings.TrimSpace(strings.TrimPrefix(sc.Text(), "\ufeff"))
		if s == "" || strings.HasPrefix(s, "//") || strings.ContainsAny(s[:1], ";#") {
			continue
		}
		if strings.HasPrefix(s, "[") && strings.HasSuffix(s, "]") {
			active = strings.EqualFold(s, "[Proxy]")
			continue
		}
		if !active {
			continue
		}
		node := profileNode(s)
		if node == nil {
			stats.Candidates++
			stats.skip("unsupported profile item")
			continue
		}
		if err := emitYAMLRecord(node, emit, &stats); err != nil {
			return stats, err
		}
	}
	if err := sc.Err(); err != nil {
		return stats, scanInputError(err, line+1, "profile")
	}
	return stats, nil
}

// 引号内的逗号不是字段分隔符，不能将未知转义解释成明文。
func splitProfile(value string) []string {
	var values []string
	quoted, escaped, start := false, false, 0
	for i, r := range value {
		switch {
		case escaped:
			escaped = false
		case quoted && r == '\\':
			escaped = true
		case r == '"':
			quoted = !quoted
		case !quoted && r == ',':
			values = append(values, strings.TrimSpace(value[start:i]))
			start = i + 1
		}
	}
	if quoted {
		return nil
	}
	return append(values, strings.TrimSpace(value[start:]))
}

// 对不能保留的字段拒绝整条记录，不把受限节点降为普通代理。
func profileNode(line string) map[string]any {
	label, raw, ok := strings.Cut(line, "=")
	args := splitProfile(raw)
	label = strings.TrimSpace(label)
	if !ok || label == "" || len(args) < 3 || args[1] == "" {
		return nil
	}
	kind := strings.ToLower(args[0])
	port, err := strconv.Atoi(args[2])
	if err != nil || port < 1 || port > 65535 {
		return nil
	}
	m := map[string]any{"name": label, "type": kind, "server": strings.Trim(args[1], "[]"), "port": port}
	opts := map[string]string{}
	for _, pair := range args[3:] {
		key, value, has := strings.Cut(pair, "=")
		key = strings.ToLower(strings.TrimSpace(key))
		value = strings.TrimSpace(value)
		if _, dup := opts[key]; !has || dup || key == "" {
			return nil
		}
		if strings.HasPrefix(value, "\"") {
			value, err = strconv.Unquote(value)
			if err != nil {
				return nil
			}
		}
		if key == "shadow-tls-password" {
			value, err = url.PathUnescape(value)
			if err != nil {
				return nil
			}
		}
		if strings.ContainsAny(value, "\r\n\x00") {
			return nil
		}
		opts[key] = value
	}
	if !mapProfileOptions(m, kind, opts) {
		return nil
	}
	return m
}

// 只接受能明确区分的认证方式。账户型 MASQUE 不可伪装成密钥型 CONNECT-IP。
func mapProfileOptions(m map[string]any, kind string, opts map[string]string) bool {
	take := func(key string) string { v := opts[key]; delete(opts, key); return v }
	switch kind {
	case "ss":
		for _, key := range []string{"encrypt-method", "method", "cipher"} {
			if value := take(key); value != "" {
				m["cipher"] = value
				break
			}
		}
		if m["cipher"] == nil || opts["password"] == "" {
			return false
		}
		m["password"] = take("password")
	case "snell":
		if opts["psk"] == "" {
			return false
		}
		m["psk"] = take("psk")
		if v := take("version"); v != "" {
			n, err := strconv.Atoi(v)
			if err != nil || n < 1 || n > 6 {
				return false
			}
			m["version"] = n
		}
	case "masque":
		m["masque-mode"] = "http-basic"
		m["tls"] = true
		for _, key := range []string{"username", "password", "sni"} {
			if v := take(key); v != "" {
				m[key] = v
			}
		}
		if v := take("alpn"); v != "" {
			m["alpn"] = strings.Split(v, ",")
		}
		if v := take("skip-cert-verify"); v != "" {
			b, err := strconv.ParseBool(v)
			if err != nil {
				return false
			}
			m["skip-cert-verify"] = b
		}
	default:
		return false
	}
	if udp := take("udp-relay"); udp != "" {
		b, err := strconv.ParseBool(udp)
		if err != nil {
			return false
		}
		m["udp"] = b
	}
	if kind == "masque" {
		return len(opts) == 0
	}
	return profilePlugin(m, kind, opts, take)
}

// 独立包装层与协议凭据分开处理，未消费的参数不能静默丢弃。
func profilePlugin(m map[string]any, kind string, opts map[string]string, take func(string) string) bool {
	plugin := "obfs"
	var details map[string]any
	if sni := take("shadow-tls-sni"); sni != "" {
		password := take("shadow-tls-password")
		version, err := strconv.Atoi(take("shadow-tls-version"))
		if err != nil || version < 1 || version > 3 || password == "" {
			return false
		}
		plugin = "shadow-tls"
		details = map[string]any{"host": sni, "password": password, "version": version}
	} else if mode := take("obfs"); mode != "" && mode != "none" {
		if mode != "http" && mode != "tls" {
			return false
		}
		details = map[string]any{"mode": mode}
		if host := take("obfs-host"); host != "" {
			details["host"] = host
		}
	}
	if details != nil {
		if kind == "snell" {
			if plugin == "shadow-tls" {
				details["mode"] = plugin
			}
			m["obfs-opts"] = details
		} else {
			m["plugin"], m["plugin-opts"] = plugin, details
		}
	}
	return len(opts) == 0
}
