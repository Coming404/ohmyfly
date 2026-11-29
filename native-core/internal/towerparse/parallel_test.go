// 并行正规化必须保留跨节点 YAML 锚点的原始字段与来源顺序。
package towerparse

import (
	"context"
	"testing"

	"github.com/Coming404/ohmyfly/native-core/internal/flight"
)

// 两个节点共用传输选项时，规范化其中一个不能改变另一个的原始 YAML。
func TestParallelYAMLKeepsSharedOptions(t *testing.T) {
	options := map[string]any{"path": "/socket?ed=1024"}
	values := []any{}
	for _, name := range []string{"first", "second"} {
		values = append(values, map[string]any{"name": name, "type": "vless", "server": "example.com", "port": 443,
			"uuid": "11111111-1111-4111-8111-111111111111", "network": "ws", "ws-opts": options})
	}
	stats := Stats{}
	var nodes []flight.Flight
	err := emitYAMLValues(context.Background(), values, func(value flight.Flight) error { nodes = append(nodes, value); return nil }, &stats)
	if err != nil || len(nodes) != 2 {
		t.Fatalf("nodes=%d stats=%+v err=%v", len(nodes), stats, err)
	}
	if options["path"] != "/socket?ed=1024" || len(options) != 1 {
		t.Fatalf("shared input mutated: %v", options)
	}
	if nodes[0].Name != "first" || nodes[1].Name != "second" {
		t.Fatal("source order changed")
	}
	for _, node := range nodes {
		normalized := node.Fields["ws-opts"].(map[string]any)
		if normalized["path"] != "/socket" {
			t.Fatalf("path not normalized: %v", normalized)
		}
	}
}
