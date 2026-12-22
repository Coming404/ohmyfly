// 在完整目录上解析塔台范围，专用航班不会扩展自动选择的成员。
package templates

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"strconv"
	"strings"
)

// 只向界面传递名称和标识，输出阶段才解码配置。
type Choice struct {
	ID   int64  `json:"id"`
	Name string `json:"name"`
}
type flight struct {
	issue  string
	id     int64
	shared bool
	name   string
	config map[string]any
}

// validRoute 只允许内置出口或显式的正整数航班引用。
func validRoute(value string) bool {
	switch value {
	case "DIRECT", "REJECT", "auto", "manual":
		return true
	}
	id, err := strconv.ParseInt(value, 10, 64)
	return err == nil && id > 0 && strconv.FormatInt(id, 10) == value
}

// scopeArgs 在 SQL 绑定数组前合并兜底和每条分流引用的航班。
func scopeArgs(p Plan) (string, string, error) {
	var ids []int64
	for _, g := range p.Groups {
		ids = append(ids, g.Members...)
	}
	for _, r := range append(p.Rules[:len(p.Rules):len(p.Rules)], Rule{Route: p.Final}) {
		if id, err := strconv.ParseInt(r.Route, 10, 64); err == nil {
			ids = append(ids, id)
		}
	}
	t, err := json.Marshal(p.Towers)
	if err != nil {
		return "", "", err
	}
	f, err := json.Marshal(ids)
	return string(t), string(f), err
}

const scopeSQL = `WITH available AS (
 SELECT DISTINCT tn.node_id AS id,coalesce(src.parent_id,tn.tower_id) AS tower
 FROM tower_nodes tn LEFT JOIN tower_sources src ON src.source_id=tn.tower_id
 LEFT JOIN node_controls c ON c.node_id=tn.node_id WHERE tn.eligible=1 AND coalesce(c.enabled,1)=1
), chosen AS (
 SELECT id,max(tower IN (SELECT value FROM json_each(?))) AS shared FROM available
 GROUP BY id HAVING shared=1 OR id IN (SELECT value FROM json_each(?))
) `

// lookup 分页选取来源和航班，可查询范围外的单独航班。
func (w *Workspace) lookup(ctx context.Context, kind, search string, anchor int64) ([]Choice, error) {
	query := `SELECT id,coalesce(nullif(name,''),'塔台 '||id) FROM towers
 WHERE id>? AND id NOT IN (SELECT source_id FROM tower_sources)
 AND instr(lower(name),lower(?))>0 ORDER BY id LIMIT 50`
	if kind == "flights" {
		query = `SELECT n.id,n.name FROM nodes n LEFT JOIN node_controls c ON c.node_id=n.id
 WHERE n.id>? AND instr(lower(n.name),lower(?))>0 AND coalesce(c.enabled,1)=1
 AND EXISTS(SELECT 1 FROM tower_nodes a WHERE a.node_id=n.id AND a.eligible=1) ORDER BY n.id LIMIT 50`
	}
	rows, err := w.db.QueryContext(ctx, query, anchor, search)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	list := []Choice{}
	for rows.Next() {
		var c Choice
		if err := rows.Scan(&c.ID, &c.Name); err != nil {
			return nil, err
		}
		list = append(list, c)
	}
	return list, rows.Err()
}

// snapshot 在一条查询内固定合并塔台、停用资格与专用出口。
func (w *Workspace) snapshot(ctx context.Context, p Plan) ([]flight, error) {
	towers, ids, err := scopeArgs(p)
	if err != nil {
		return nil, err
	}
	rows, err := w.db.QueryContext(ctx, scopeSQL+`SELECT n.id,n.name,n.config,chosen.shared
 FROM chosen JOIN nodes n ON n.id=chosen.id ORDER BY n.id`, towers, ids)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var list []flight
	mihomo := w.target(w.state.Options.Client).Family == "mihomo"
	for rows.Next() {
		var n flight
		var raw string
		if err := rows.Scan(&n.id, &n.name, &raw, &n.shared); err != nil {
			return nil, err
		}
		n.config, err = w.decode(raw, mihomo)
		if err != nil {
			n.issue = "无法读取航班配置"
			if mihomo {
				n.issue = "航班未通过 Mihomo 核心检查"
			}
			n.config = fields{}
		}
		name := strings.Map(func(r rune) rune {
			if strings.ContainsRune(",=\n\r[]#;", r) {
				return '_'
			}
			return r
		}, n.name)
		n.name = fmt.Sprintf("%s (%d)", name, n.id)
		n.config["name"] = n.name
		list = append(list, n)
	}
	if err := rows.Err(); err != nil {
		return nil, err
	}
	if len(list) == 0 {
		return nil, errors.New("请先选择有可用航班的塔台")
	}
	return list, nil
}

// summary 只读取数量，避免首页把全部节点送过桥接。
func (w *Workspace) summary(ctx context.Context, p Plan) (int, error) {
	t, f, err := scopeArgs(p)
	if err != nil {
		return 0, err
	}
	var n int
	err = w.db.QueryRowContext(ctx, scopeSQL+`SELECT count(*) FROM chosen`, t, f).Scan(&n)
	return n, err
}

// 根据当前作用范围只返回实际协议类型，不加载凭据或节点正文。
func (w *Workspace) protocols(ctx context.Context, p Plan) ([]string, error) {
	t, f, err := scopeArgs(p)
	if err != nil {
		return nil, err
	}
	rows, err := w.db.QueryContext(ctx, scopeSQL+`SELECT DISTINCT n.type FROM chosen JOIN nodes n ON n.id=chosen.id ORDER BY n.type`, t, f)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	types := []string{}
	for rows.Next() {
		var value string
		if err := rows.Scan(&value); err != nil {
			return nil, err
		}
		types = append(types, value)
	}
	return types, rows.Err()
}
