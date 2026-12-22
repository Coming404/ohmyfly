// 仅为链接导出提供已有规范字段的逆映射。订阅识别、解码和默认值保持原样。
package towerparse

import (
	"encoding/json"
	"net/url"
	"strings"
)

// ValidVLESSEncryption 沿用导入端的格式检查，不改变认证参数。
func ValidVLESSEncryption(value string) bool { return isVLESSMLKEMEncryption(value) }

// ExportXHTTP 对应源 XHTTP 选项。不能还原的下载、请求头、复用参数必须阻止输出。
func ExportXHTTP(opts map[string]any, q url.Values) bool {
	extra := map[string]any{}
	for k, v := range opts {
		switch k {
		case "mode", "host", "path":
			if s, ok := v.(string); ok && s != "" {
				q.Set(k, s)
			}
		case "reuse-settings":
			reuse, ok := reverseOptions(v, xhttpReuseFields)
			if !ok {
				return false
			}
			extra["xmux"] = reuse
		case "download-settings":
			src, ok := v.(map[string]any)
			if !ok {
				return false
			}
			download, ok := exportDownload(src)
			if !ok {
				return false
			}
			extra["downloadSettings"] = download
		default:
			name := originalKey(xhttpExtraFields, k)
			if name == "" {
				return false
			}
			extra[name] = v
		}
	}
	if len(extra) > 0 {
		raw, err := json.Marshal(extra)
		if err != nil {
			return false
		}
		q.Set("extra", string(raw))
	}
	return true
}

// originalKey 只使用已有字段表，拒绝猜测大小写缩写。
func originalKey(keys map[string]string, canonical string) string {
	for original, key := range keys {
		if key == canonical {
			return original
		}
	}
	return ""
}

func reverseOptions(v any, keys map[string]string) (map[string]any, bool) {
	src, ok := v.(map[string]any)
	if !ok {
		return nil, false
	}
	result := map[string]any{}
	for k, v := range src {
		name := originalKey(keys, k)
		if name == "" {
			return nil, false
		}
		result[name] = v
	}
	return result, true
}

// 分离下行连接的地址、传输与安全层。不能将出站的安全选项错误套用到下行。
func exportDownload(src map[string]any) (map[string]any, bool) {
	if src["server"] == nil || src["port"] == nil {
		return nil, false
	}
	out := map[string]any{"network": "xhttp", "address": src["server"], "port": src["port"]}
	settings, secure := map[string]any{}, map[string]any{}
	security := "none"
	if src["tls"] == true {
		security = "tls"
	}
	for k, v := range src {
		switch k {
		case "port", "server", "tls":
		case "host", "path", "headers":
			settings[k] = v
		case "reuse-settings":
			xmux, ok := reverseOptions(v, xhttpReuseFields)
			if !ok {
				return nil, false
			}
			settings["xmux"] = xmux
		case "servername":
			secure["serverName"] = v
		case "client-fingerprint":
			secure["fingerprint"] = v
		case "alpn":
			secure["alpn"] = v
		case "skip-cert-verify":
			secure["allowInsecure"] = v
		case "ech-opts":
			ech, ok := v.(map[string]any)
			if !ok || ech["enable"] != false || len(ech) > 1 {
				return nil, false
			}
		case "reality-opts":
			reality, ok := v.(map[string]any)
			if !ok {
				return nil, false
			}
			if key, ok := reality["public-key"].(string); ok && strings.TrimSpace(key) != "" {
				security = "reality"
				secure["publicKey"] = key
				for name, value := range reality {
					switch name {
					case "public-key":
					case "short-id":
						secure["shortId"] = value
					case "support-x25519mlkem768":
						secure[name] = value
					default:
						return nil, false
					}
				}
			}
		default:
			return nil, false
		}
	}
	out["security"] = security
	out["xhttpSettings"] = settings
	if security != "none" {
		out[security+"Settings"] = secure
	}
	return out, true
}
