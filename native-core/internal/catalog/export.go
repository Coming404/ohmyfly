// 导出当前正式节点为 Mihomo proxies YAML；只读取已选节点的规范化配置。
package catalog

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"slices"

	"github.com/Coming404/ohmyfly/native-core/internal/mihomocheck"
	"github.com/Coming404/ohmyfly/native-core/internal/orderedwork"

	"go.yaml.in/yaml/v3"
)

// ExportYAML 并发检查独立配置，按节点 ID 顺序返回完整 YAML 与待确认的警告。
func (s *Store) ExportYAML(ctx context.Context, ids []int64) (string, []string, error) {
	if len(ids) == 0 || len(ids) > 100 {
		return "", nil, errors.New("export requires 1..100 nodes")
	}
	records, err := s.exportNodeConfigs(ctx, ids)
	if err != nil {
		return "", nil, err
	}
	proxies := make([]map[string]any, 0, len(records))
	checked := make([]checkedNode, 0, len(records))
	warnings := []string{}
	// 沿用导入的 CPU 有界并发；输出回调串行汇总，避免并发写库或打乱节点顺序。
	err = orderedwork.Run(ctx, slices.Values(records), prepareExportNode, func(value exportedNode) error {
		checked = append(checked, value.record)
		proxies = append(proxies, value.config)
		if value.record.check.Status != mihomocheck.Supported {
			warnings = append(warnings, fmt.Sprintf("%s：%s", value.config["name"], value.record.check.Reason))
		}
		return nil
	})
	if err != nil {
		return "", nil, err
	}
	// 每批仅用一个事务保存结果，含警告的节点也保持在导出快照中。
	if err = s.saveMihomoChecks(ctx, checked); err != nil {
		return "", nil, err
	}
	out, err := yaml.Marshal(map[string]any{"proxies": proxies})
	if err != nil {
		return "", warnings, err
	}
	return string(out), warnings, nil
}

// exportedNode 将检查结果与同一次加载使用的配置绑定，交给顺序回调汇总。
type exportedNode struct {
	record checkedNode
	config map[string]any
}

// decodeExportNode 只还原目录中的字段。非 Mihomo 目标不能以本机核心支持性作为准入条件。
func decodeExportNode(raw string) (map[string]any, error) {
	var node Node
	if err := json.Unmarshal([]byte(raw), &node); err != nil {
		return nil, err
	}
	fields := node.Fields
	if len(fields) == 0 {
		fields = json.RawMessage(raw)
	}
	return mihomocheck.Configuration(node.Name, fields)
}

// 原有本机导出仍执行真实核心加载检查。
func prepareExportNode(record checkedNode) (exportedNode, error) {
	config, err := decodeExportNode(record.raw)
	if err != nil {
		return exportedNode{}, err
	}
	record.check = mihomocheck.Check(config)
	return exportedNode{record: record, config: config}, nil
}

// 单条查询取得一致的导出快照，完成读取后再执行核心加载检查。
func (s *Store) exportNodeConfigs(ctx context.Context, ids []int64) ([]checkedNode, error) {
	encoded, err := json.Marshal(ids)
	if err != nil {
		return nil, err
	}
	rows, err := s.readDB.QueryContext(ctx, "SELECT id,config FROM nodes WHERE id IN (SELECT value FROM json_each(?)) ORDER BY id", string(encoded))
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	records := make([]checkedNode, 0, len(ids))
	for rows.Next() {
		var record checkedNode
		if err = rows.Scan(&record.id, &record.raw); err != nil {
			return nil, err
		}
		records = append(records, record)
	}
	if err = rows.Err(); err != nil {
		return nil, err
	}
	if len(records) != len(ids) {
		return nil, ErrStale
	}
	return records, nil
}
