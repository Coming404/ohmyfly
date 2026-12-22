// 识别从客户端直接复制的 JSON；普通 Clash 对象、数组仍走原有 YAML 路径。
package towerparse

import (
	"bytes"
	"encoding/json"
	"io"
	"slices"
	"strconv"
	"strings"
)

// 按 JSON 对象边界分隔，避免名称或请求头中的花括号影响下一条记录。
func clientRecords(data []byte) ([]any, bool) {
	data = bytes.TrimSpace(data)
	if len(data) == 0 || (data[0] != '{' && data[0] != '[') ||
		!(bytes.Contains(data, []byte(`"masque-client"`)) || bytes.Contains(data, []byte(`"host"`)) && bytes.Contains(data, []byte(`"password"`))) {
		return nil, false
	}
	dec := json.NewDecoder(bytes.NewReader(data))
	var records []any
	for {
		var raw any
		if err := dec.Decode(&raw); err == io.EOF {
			break
		} else if err != nil {
			return nil, false
		}
		switch value := raw.(type) {
		case []any:
			records = append(records, value...)
		case map[string]any:
			if value["proxies"] != nil || value["proxy-providers"] != nil {
				return nil, false
			}
			if endpoints, ok := value["endpoints"].([]any); ok {
				records = append(records, endpoints...)
				outbounds, _ := value["outbounds"].([]any)
				for _, out := range outbounds {
					node, _ := out.(map[string]any)
					switch node["type"] {
					case "direct", "selector", "block", "dns", "urltest":
						continue
					}
					records = append(records, map[string]any{})
				}
			} else {
				records = append(records, value)
			}
		default:
			return nil, false
		}
	}
	recognized := false
	for i, value := range records {
		node, ok := value.(map[string]any)
		if !ok {
			continue
		}
		switch {
		case node["type"] == "vmess" && node["server"] == nil && node["host"] != nil:
			converted := rocketVMess(node)
			if converted == nil {
				converted = map[string]any{}
			}
			records[i] = converted
			recognized = true
		case node["type"] == "masque-client":
			converted := masqueEndpoint(node)
			if converted == nil {
				converted = map[string]any{}
			}
			records[i] = converted
			recognized = true
		}
	}
	return records, recognized
}

// Shadowrocket 的 host 是服务器地址，obfsParam 才是传输层的主机头。
func rocketVMess(src map[string]any) map[string]any {
	for _, key := range []string{"cert", "hpkp", "chain", "plugin", "ech", "tlsProfile", "privateKey", "publicKey"} {
		if v := src[key]; v != nil && v != "" {
			return nil
		}
	}
	host, _ := src["host"].(string)
	id, _ := src["password"].(string)
	name, _ := src["title"].(string)
	if name == "" {
		name = host
	}
	if id == "" || host == "" {
		return nil
	}
	m := map[string]any{"type": "vmess", "uuid": id, "name": name, "server": host, "port": src["port"]}
	for k, dst := range map[string]string{"peer": "servername", "method": "cipher", "alterId": "alterId"} {
		if v := src[k]; v != nil && v != "" {
			m[dst] = v
		}
	}
	for _, key := range []string{"udp", "tls"} {
		switch v := src[key].(type) {
		case nil:
			continue
		case bool:
			m[key] = v
		case string:
			if v != "" {
				b, err := strconv.ParseBool(v)
				if err != nil {
					return nil
				}
				m[key] = b
			}
		case float64:
			if v != 0 && v != 1 {
				return nil
			}
			m[key] = v == 1
		default:
			return nil
		}
	}
	if ap, ok := src["alpn"].(string); ok && ap != "" {
		m["alpn"] = strings.Split(ap, ",")
	}
	return rocketTransport(src, m)
}

// 专有输入必须先解出完整传输，无法表示的记录交给既有跳过计数处理。
func rocketTransport(src, m map[string]any) map[string]any {
	transport, _ := src["obfs"].(string)
	transport = strings.ToLower(transport)
	path, _ := src["path"].(string)
	param, _ := src["obfsParam"].(string)
	switch transport {
	case "", "none", "tcp":
		if param != "" || path != "" {
			return nil
		}
	case "websocket", "ws", "httpupgrade", "http-upgrade":
		network := "ws"
		if strings.HasPrefix(transport, "http") {
			network = "httpupgrade"
		}
		m["network"] = network
		opts := map[string]any{"path": path}
		if param != "" {
			heads := map[string]string{"Host": param}
			if strings.HasPrefix(strings.TrimSpace(param), "{") {
				if json.Unmarshal([]byte(param), &heads) != nil {
					return nil
				}
				if heads["Host"] == param {
					delete(heads, "Host")
				}
			}
			opts["headers"] = heads
		}
		m[network+"-opts"] = opts
	case "grpc":
		m["network"] = "grpc"
		m["grpc-opts"] = map[string]any{"grpc-service-name": path, "grpc-authority": param}
	default:
		return nil
	}
	return m
}

// CONNECT-IP 使用独立的端点数据，保留原字段供支持此方言的目标写出。
func masqueEndpoint(src map[string]any) map[string]any {
	keys := []string{"type", "tag", "server", "server_port", "username", "password", "version", "path", "headers", "system", "mtu", "disable_version_fallback", "tls"}
	for k := range src {
		if !slices.Contains(keys, k) {
			return nil
		}
	}
	if src["system"] != nil && src["system"] != false {
		return nil
	}
	if src["tls"] != nil {
		tls, ok := src["tls"].(map[string]any)
		if !ok {
			return nil
		}
		for k := range tls {
			if !slices.Contains([]string{"enabled", "server_name", "insecure", "alpn", "certificate"}, k) {
				return nil
			}
		}
	}
	host, _ := src["server"].(string)
	tag, _ := src["tag"].(string)
	if tag == "" {
		tag = host
	}
	return map[string]any{"name": tag, "type": "masque", "server": host, "port": src["server_port"], "masque-mode": "connect-ip", "endpoint": src}
}
