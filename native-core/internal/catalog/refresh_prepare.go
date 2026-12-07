// 完整节点解码和键计算在最终写事务之外分批完成，写事务仅保存已准备数据。
package catalog

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"github.com/Coming404/ohmyfly/native-core/internal/flight"
	"github.com/Coming404/ohmyfly/native-core/internal/mihomocheck"
	"github.com/Coming404/ohmyfly/native-core/internal/orderedwork"
	"slices"
	"strings"
)

type preparedRules struct{ tower, output string }
type refreshInput struct {
	ordinal int
	payload string
	trusted bool
}
type preparedNode struct {
	Ordinal  int    `json:"ordinal"`
	Hash     string `json:"hash"`
	Name     string `json:"name"`
	Advanced string `json:"advanced"`
	Eligible bool   `json:"eligible"`
	Config   string `json:"config"`
	Output   string `json:"output"`
	Source   string `json:"source"`
}

func (s *Store) prepareRefresh(ctx context.Context, r Refresh) (preparedRules, error) {
	var rules preparedRules
	err := s.readDB.QueryRowContext(ctx, `SELECT dedup_rules,output_rules FROM towers,catalog_meta WHERE towers.id=? AND catalog_meta.id=1`, r.ID).Scan(&rules.tower, &rules.output)
	if errors.Is(err, sql.ErrNoRows) {
		return rules, ErrStale
	}
	if err != nil {
		return rules, err
	}
	var tower, output flight.DeduplicationConfig
	if err = json.Unmarshal([]byte(rules.tower), &tower); err != nil {
		return rules, err
	}
	if err = json.Unmarshal([]byte(rules.output), &output); err != nil {
		return rules, err
	}
	reportRefresh(ctx, "准备入库", 0, r.Count)
	for next := 0; next < r.Count; {
		inputs, err := s.refreshInputs(ctx, r, next)
		if err != nil {
			return rules, err
		}
		if len(inputs) == 0 {
			return rules, errors.New("incomplete catalog refresh")
		}
		values := make([]preparedNode, 0, len(inputs))
		err = orderedwork.Run(ctx, slices.Values(inputs), func(input refreshInput) (preparedNode, error) {
			return prepareNode(input, tower, output)
		}, func(value preparedNode) error {
			if value.Ordinal != next || next >= r.Count {
				return errors.New("noncontiguous catalog refresh")
			}
			values = append(values, value)
			next++
			return nil
		})
		if err != nil {
			return rules, err
		}
		if err = s.savePrepared(ctx, r, values); err != nil {
			return rules, err
		}
		reportRefresh(ctx, "准备入库", next, r.Count)
	}
	reportRefresh(ctx, "提交", 0, 0)
	return rules, nil
}

func (s *Store) refreshInputs(ctx context.Context, r Refresh, start int) ([]refreshInput, error) {
	rows, err := s.readDB.QueryContext(ctx, `SELECT ordinal,payload,EXISTS(SELECT 1 FROM refresh_origin o
 WHERE o.tower_id=n.tower_id AND o.generation=n.generation AND o.ordinal=n.ordinal)
 FROM refresh_nodes n WHERE tower_id=? AND generation=? AND ordinal>=? AND complete=1 ORDER BY ordinal`, r.ID, r.Generation, start)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	result := []refreshInput{}
	bytes := 0
	for rows.Next() {
		var input refreshInput
		if err = rows.Scan(&input.ordinal, &input.payload, &input.trusted); err != nil {
			return nil, err
		}
		if len(result) > 0 && bytes+len(input.payload) > ParseBatchBytes {
			break
		}
		result = append(result, input)
		bytes += len(input.payload)
		if bytes >= ParseBatchBytes {
			break
		}
	}
	return result, rows.Err()
}

func prepareNode(input refreshInput, tower, output flight.DeduplicationConfig) (preparedNode, error) {
	var node Node
	if err := json.Unmarshal([]byte(input.payload), &node); err != nil {
		return preparedNode{}, err
	}
	value, err := nodeFlight(node)
	if err != nil {
		return preparedNode{}, err
	}
	hash := node.ContentHash
	// 只有从Go解析会话直接复制的节点才能复用哈希；外部stage仍在边界重新验证。
	if !input.trusted {
		hash = flight.ContentHash(value)
	}
	if hash == "" {
		return preparedNode{}, errors.New("invalid node content hash")
	}
	source, err := json.Marshal(struct {
		Source   json.RawMessage `json:"source"`
		Name     string          `json:"name"`
		RawInput string          `json:"rawInput"`
		Format   string          `json:"format"`
		Base64   bool            `json:"base64"`
	}{node.Source, node.Name, node.RawInput, node.SourceFormat, node.FromBase64})
	if err != nil {
		return preparedNode{}, err
	}
	name := strings.TrimSpace(node.Name)
	advanced := flight.DeduplicationKey(value, tower)
	node.Name = name
	node.ContentHash = hash
	value.Name = name
	// 加载失败仍保存原始节点，由详情展示原因，不把兼容失败混入解析跳过。
	proxyConfig, err := mihomocheck.Configuration(name, node.Fields)
	if err != nil {
		return preparedNode{}, err
	}
	check := mihomocheck.Check(proxyConfig)
	node.MihomoCheck = &check
	config, err := json.Marshal(node)
	if err != nil {
		return preparedNode{}, err
	}
	return preparedNode{input.ordinal, hash, name, advanced, node.Eligible, string(config), flight.DeduplicationKey(value, output), string(source)}, nil
}

func (s *Store) savePrepared(ctx context.Context, r Refresh, values []preparedNode) error {
	if err := s.WaitForInteraction(ctx); err != nil {
		return err
	}
	tx, err := s.db.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()
	if err = checkTicket(ctx, tx, r.ID, r.Generation); err != nil {
		return err
	}
	// 按完整主键更新，避免每个暂存节点重复扫描整批 JSON 虚拟表。
	update, err := tx.PrepareContext(ctx, `UPDATE refresh_nodes SET content_hash=?,name=?,advanced_key=?,eligible=?
 WHERE tower_id=? AND generation=? AND ordinal=?`)
	if err != nil {
		return err
	}
	defer update.Close()
	insert, err := tx.PrepareContext(ctx, `INSERT INTO refresh_prepared(tower_id,generation,ordinal,config,output_key,source)
 VALUES(?,?,?,?,?,?) ON CONFLICT(tower_id,generation,ordinal) DO UPDATE SET
 config=excluded.config,output_key=excluded.output_key,source=excluded.source`)
	if err != nil {
		return err
	}
	defer insert.Close()
	for _, value := range values {
		if _, err = update.ExecContext(ctx, value.Hash, value.Name, value.Advanced, value.Eligible,
			r.ID, r.Generation, value.Ordinal); err != nil {
			return err
		}
		if _, err = insert.ExecContext(ctx, r.ID, r.Generation, value.Ordinal,
			value.Config, value.Output, value.Source); err != nil {
			return err
		}
	}
	return tx.Commit()
}
