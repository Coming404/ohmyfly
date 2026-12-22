// 移动桥接入口按操作返回模板快照；不把完整航班配置交给 UI。
package templates

import (
	"context"
	"crypto/rand"
	"encoding/json"
	"errors"
	"net/netip"
	"os"
	"slices"
	"strings"
	"unicode/utf8"
)

type Request struct {
	Day       string   `json:"day"`
	Order     []string `json:"order"`
	Providers []string `json:"providers"`
	Feed      Feed     `json:"feed"`
	Op        string   `json:"op"`
	Revision  int64    `json:"revision"`
	ID        string   `json:"id"`
	Plan      Plan     `json:"plan"`
	Options   Options  `json:"options"`
	Text      string   `json:"text"`
	Anchor    int64    `json:"anchor"`
}

// 状态只回传当前模版，其他方案由列表提供名称。
type response struct {
	Feeds   []Feed            `json:"feeds,omitempty"`
	Kinds   []string          `json:"kinds"`
	Origin  string            `json:"origin"`
	Clients []Client          `json:"clients"`
	Removed map[string]string `json:"removed"`

	Revision int64             `json:"revision"`
	Plan     Plan              `json:"plan"`
	Plans    map[string]string `json:"plans"`
	Options  Options           `json:"options"`
	Count    int               `json:"count"`
	Session  SessionInfo       `json:"session"`
}

// Call 对模版文件和交接快照串行化。消息不向上层暴露路径、凭据或 SQL。
func (w *Workspace) Call(ctx context.Context, raw string) any {
	var req Request
	if err := json.Unmarshal([]byte(raw), &req); err != nil {
		return map[string]string{"error": "模版请求格式错误"}
	}
	// 网络读取在锁外完成，不阻塞滚动查询、交接到期或停止。
	if req.Op == "feed" {
		lines, err := w.download(ctx, req.Feed)
		if err != nil {
			return map[string]string{"error": err.Error()}
		}
		w.mu.Lock()
		defer w.mu.Unlock()
		if err = w.commitFeed(req.Feed, lines, req.Revision); err != nil {
			return map[string]string{"error": err.Error()}
		}
		value, err := w.read(ctx)
		if err != nil {
			return map[string]string{"error": err.Error()}
		}
		return value
	}
	w.mu.Lock()
	defer w.mu.Unlock()
	value, err := w.invoke(ctx, req)
	if err != nil {
		var fileErr *os.PathError
		if errors.As(err, &fileErr) {
			err = errors.New("无法读写模版文件")
		}
		return map[string]string{"error": err.Error()}
	}
	return value
}

// invoke 区分只读快照、写入、文件生成与临时交接。
func (w *Workspace) invoke(ctx context.Context, r Request) (any, error) {
	p, err := w.state.current()
	if err != nil {
		return nil, err
	}
	if r.Op != "read" && r.Revision != w.state.Revision {
		return nil, errors.New("模版已改变，请重新打开")
	}
	switch r.Op {
	case "towers", "flights":
		choices, err := w.lookup(ctx, r.Op, r.Text, r.Anchor)
		return map[string]any{"items": choices}, err
	case "protocols":
		kinds, err := w.protocols(ctx, p)
		return map[string]any{"items": kinds}, err
	case "formatBase":
		return formatBase(r.Text)
	case "library":
		return map[string]any{"rules": w.index.Rules}, nil
	case "deleteFeed":
		if err := w.deleteFeed(r.ID); err != nil {
			return nil, err
		}
	case "backup":
		return w.backup(p, r.Day)
	case "import":
		if err := w.restore(r.Text); err != nil {
			return nil, err
		}
	case "read":
	case "generate":
		// 不能让上一次预览对应的地址继续返回旧配置。
		w.stop()
		w.output = nil
		all, err := w.snapshot(ctx, p)
		if err != nil {
			return nil, err
		}
		w.output, err = w.generate(p, all, r.Day, r.Providers...)
		if w.output != nil && w.output.Blocked != "" {
			out := w.output
			w.output = nil
			return out, nil
		}
		return w.output, err
	case "part":
		if w.output == nil || r.Anchor < 0 || r.Anchor > int64(len(w.output.Data)) {
			return nil, errors.New("请重新生成文件")
		}
		data := w.output.Data
		end := min(int(r.Anchor)+128*1024, len(data))
		for end < len(data) && !utf8.RuneStart(data[end]) {
			end--
		}
		return map[string]any{"text": string(data[r.Anchor:end]), "next": end, "done": end == len(data)}, nil
	case "start":
		if err := w.start(); err != nil {
			return nil, err
		}
	case "stop":
		w.stop()
	case "impact":
		index, err := w.indexOrder(ctx, p, r.Order)
		if err != nil {
			return nil, err
		}
		return index.compare(ctx)
	case "query":
		return w.query(p, r.Text)
	default:
		if err := w.change(p, r); err != nil {
			return nil, err
		}
	}
	return w.read(ctx)
}

// read 与设置抽屉共用会话信息，过期后不返回旧令牌。
func (w *Workspace) read(ctx context.Context) (response, error) {
	s := w.state
	p, err := s.current()
	if err != nil {
		return response{}, err
	}
	count, err := w.summary(ctx, p)
	if err != nil {
		return response{}, errors.New("读取航班范围失败")
	}
	result := response{Revision: s.Revision, Plan: p, Options: s.Options, Count: count, Plans: map[string]string{}, Session: SessionInfo{IP: loopback}}
	result.Origin = w.presets[p.Template].Name
	result.Clients = w.index.Clients
	result.Feeds = s.Feeds
	result.Kinds = policyKinds
	result.Removed = map[string]string{}
	for _, id := range s.Hidden {
		if item, ok := w.presets[id]; ok {
			result.Removed[id] = item.Name
		}
	}
	if w.session != nil {
		result.Session = w.session.info
	}
	for _, item := range s.Plans {
		result.Plans[item.ID] = item.Name
	}
	return result, nil
}

// change 保留已有 ID，导入时另建副本，禁止覆盖其他模版。
func (w *Workspace) change(p Plan, r Request) error {
	next := w.state
	next.Plans = slices.Clone(next.Plans)
	switch r.Op {
	case "select":
		next.Active = r.ID
		if _, err := next.current(); err != nil {
			return err
		}
	case "options":
		if err := r.Options.validate(w); err != nil {
			return err
		}
		next.Options = r.Options
	case "delete":
		if len(next.Plans) == 1 {
			return errors.New("请至少保留一份模版")
		}
		if _, ok := w.presets[p.ID]; ok {
			next.Hidden = append(slices.Clone(next.Hidden), p.ID)
		}
		next.Plans = slices.DeleteFunc(next.Plans, func(x Plan) bool { return x.ID == p.ID })
		next.Active = next.Plans[0].ID
	case "undelete":
		if !slices.Contains(next.Hidden, r.ID) {
			return errors.New("未删除该模版")
		}
		preset, err := w.preset(r.ID)
		if err != nil {
			return err
		}
		next.Hidden = slices.DeleteFunc(slices.Clone(next.Hidden), func(id string) bool { return id == r.ID })
		next.Plans = append(next.Plans, preset)
		next.Active = r.ID
	case "save", "reset", "copy":
		updated := r.Plan
		switch r.Op {
		case "save":
			updated.ID = p.ID
			updated.Template = p.Template
		case "reset":
			preset, err := w.preset(p.Template)
			if err != nil {
				return err
			}
			updated = preset
			updated.ID = p.ID
			updated.Towers = p.Towers
			if p.ID != p.Template {
				updated.Name = p.Name
			}
		case "copy":
			updated = p
			updated.Name = strings.TrimSpace(r.Text)
			updated.ID = rand.Text()
		}
		updated.Modified = r.Op != "reset" || len(updated.Towers) > 0 || updated.ID != updated.Template
		for i := range updated.Rules {
			if updated.Rules[i].ID == "" {
				updated.Rules[i].ID = rand.Text()
			}
		}
		if err := w.validate(updated); err != nil {
			return err
		}
		if err := next.replacePlan(p, updated); err != nil {
			return err
		}
	default:
		return errors.New("无法识别模版操作")
	}
	if err := w.save(next); err != nil {
		return err
	}
	w.stop()
	return nil
}

// query 按真实优先级查询域名或 IP，不向 DNS 或远端提供用户输入。
func (w *Workspace) query(p Plan, input string) (map[string]string, error) {
	value := strings.TrimSuffix(strings.ToLower(strings.TrimSpace(input)), ".")
	ids := make([]string, len(p.Rules))
	for i, r := range p.Rules {
		ids[i] = r.ID
	}
	index, err := w.indexOrder(context.Background(), p, ids)
	if err != nil {
		return nil, err
	}
	var hit winner
	if ip, err := netip.ParseAddr(value); err == nil {
		hit = index.address(ip)
	} else {
		if value == "" || strings.ContainsAny(value, "/: ") {
			return nil, errors.New("请输入域名或 IP 地址")
		}
		hit = index.domain(value)
	}
	if hit.before == 0 {
		return map[string]string{"name": "其余流量", "route": p.Final}, nil
	}
	rule := p.Rules[hit.before-1]
	return map[string]string{"name": rule.Name, "route": rule.Route}, nil
}

// 复用原 ID 的修改只能覆盖当前方案；复制时追加一个独立快照。
func (next *State) replacePlan(p, updated Plan) error {
	for i, item := range next.Plans {
		if item.ID != updated.ID && item.Name == updated.Name {
			return errors.New("模版名称已存在，请换名后再保存")
		}
		if item.ID == updated.ID {
			next.Plans[i] = updated
		}
	}
	if updated.ID != p.ID {
		next.Plans = append(next.Plans, updated)
		next.Active = updated.ID
	}
	return nil
}
