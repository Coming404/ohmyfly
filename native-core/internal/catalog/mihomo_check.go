// 导出检查只更新兼容元数据；节点配置并发变化时拒绝覆盖旧快照。
package catalog

import (
	"context"
	"encoding/json"

	"github.com/Coming404/ohmyfly/native-core/internal/mihomocheck"
)

func (s *Store) CheckMihomo(ctx context.Context, id int64) (mihomocheck.Result, error) {
	var raw string
	if err := s.readDB.QueryRowContext(ctx, "SELECT config FROM nodes WHERE id=?", id).Scan(&raw); err != nil {
		return mihomocheck.Result{}, err
	}
	var node Node
	if err := json.Unmarshal([]byte(raw), &node); err != nil {
		return mihomocheck.Result{}, err
	}
	if node.MihomoCheck != nil && node.MihomoCheck.Version == mihomocheck.Version {
		return *node.MihomoCheck, nil
	}
	config, err := mihomocheck.Configuration(node.Name, node.Fields)
	if err != nil {
		return mihomocheck.Result{}, err
	}
	record := checkedNode{id: id, raw: raw, check: mihomocheck.Check(config)}
	if err = s.saveMihomoChecks(ctx, []checkedNode{record}); err != nil {
		return mihomocheck.Result{}, err
	}
	return record.check, nil
}

// 封装核对结果，detail API 可标记核心版本并触发首次加载检查。
type checkedNode struct {
	id    int64
	raw   string
	check mihomocheck.Result
}

func (s *Store) saveMihomoChecks(ctx context.Context, records []checkedNode) error {
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	statement, err := tx.PrepareContext(ctx, `UPDATE nodes SET config=json_set(config,'$.mihomoCheck',json(?)) WHERE id=? AND config=?`)
	if err != nil {
		return err
	}
	defer statement.Close()
	for _, record := range records {
		encoded, err := json.Marshal(record.check)
		if err != nil {
			return err
		}
		result, err := statement.ExecContext(ctx, string(encoded), record.id, record.raw)
		if err != nil {
			return err
		}
		count, err := result.RowsAffected()
		if err != nil {
			return err
		}
		if count != 1 {
			return ErrStale
		}
	}
	return tx.Commit()
}
