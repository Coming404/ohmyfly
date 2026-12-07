// SSH 字段由 Mihomo 官方适配器检查；规范化必须保留无法加载的节点供详情标记。
package flight

import "testing"

func TestNormalizeSSHPreservesFieldsForMihomoCheck(t *testing.T) {
	for _, fields := range []map[string]any{
		{"username": "root", "password": "p"},
		{"username": "root", "private-key": "-----BEGIN OPENSSH PRIVATE KEY-----"},
		{"password": "p"},
		{"username": "root"},
	} {
		node := map[string]any{"type": "ssh", "server": "ssh.example.com", "port": 22}
		for key, value := range fields {
			node[key] = value
		}
		parsed, err := Normalize(node)
		if err != nil {
			t.Fatalf("Normalize() error = %v", err)
		}
		for key, want := range fields {
			if parsed.Fields[key] != want {
				t.Fatalf("Normalize() lost %s: got %v, want %v", key, parsed.Fields[key], want)
			}
		}
	}
}
