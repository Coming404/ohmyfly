// 模版备份包含被引用资源的正规化文本，不携带设备内缓存路径，也不在导入时请求外部地址。
package templates

import (
	"crypto/rand"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"slices"
	"strings"
)

// 不导出无关规则库；远程地址单独保留供用户主动更新。
type backup struct {
	Plan
	Resources []backupFeed `json:"resources,omitempty"`
}
type backupFeed struct {
	Feed
	Payload []string `json:"payload"`
}

func (w *Workspace) backup(p Plan, day string) (any, error) {
	doc := backup{Plan: p}
	for _, f := range w.state.Feeds {
		if !slices.ContainsFunc(p.Rules, func(r Rule) bool { return slices.Contains(r.Sets, f.ID) }) {
			continue
		}
		data, err := w.entries(f.ID)
		if err != nil {
			return nil, err
		}
		f.File = ""
		doc.Resources = append(doc.Resources, backupFeed{f, data})
	}
	data, err := json.Marshal(doc)
	if err != nil {
		return nil, err
	}
	if len(data) > 384*1024 {
		return nil, errors.New("模版备份超过 384 KiB，请精简自定义规则")
	}
	return map[string]string{"text": string(data), "file": ExportTitle(day, len(p.Rules)) + ".json"}, nil
}

// 完整校验后一次性提交模版和资源。复用同内容资源，同名不同内容则拒绝覆盖。
func (w *Workspace) restore(text string) error {
	var doc backup
	if err := json.Unmarshal([]byte(text), &doc); err != nil {
		return errors.New("请选择 OhMyFly 模版 JSON 文件")
	}
	p := doc.Plan
	p.ID = rand.Text()
	p.Modified = true
	if p.Towers == nil {
		p.Towers = []int64{}
	}
	if p.Rules == nil {
		p.Rules = []Rule{}
	}
	next := w.state
	next.Feeds = slices.Clone(next.Feeds)
	var created []string
	committed := false
	defer func() {
		if !committed {
			for _, path := range created {
				os.Remove(path)
			}
		}
	}()
	for _, item := range doc.Resources {
		if err := item.validate(p); err != nil {
			return err
		}
		if old, ok := w.state.feed(item.ID); ok {
			data, err := w.entries(old.ID)
			if err != nil {
				return err
			}
			if old.URL != item.URL || old.SRS != item.SRS || old.Behavior != item.Behavior || !slices.Equal(data, item.Payload) {
				return fmt.Errorf("规则集「%s」与本地版本冲突", old.Name)
			}
			continue
		}
		if slices.ContainsFunc(next.Feeds, func(f Feed) bool { return f.Name == item.Name || f.ID == item.ID }) {
			return errors.New("自定义规则集名称或标识冲突")
		}
		item.File = rand.Text() + ".list"
		item.Count = len(item.Payload)
		path := filepath.Join(w.root, item.File)
		created = append(created, path)
		if err := os.WriteFile(path, []byte(strings.Join(item.Payload, "\n")), 0600); err != nil {
			return err
		}
		next.Feeds = append(next.Feeds, item.Feed)
	}
	for i := range p.Rules {
		if p.Rules[i].ID == "" {
			p.Rules[i].ID = rand.Text()
		}
	}
	if err := w.validateWith(p, next); err != nil {
		return err
	}
	if slices.ContainsFunc(next.Plans, func(x Plan) bool { return x.Name == p.Name }) {
		return errors.New("模版名称已存在，请换名后导入")
	}
	next.Plans = append(slices.Clone(next.Plans), p)
	next.Active = p.ID
	if err := w.save(next); err != nil {
		return err
	}
	committed = true
	w.stop()
	return nil
}

// 导入的资源必须确实被当前模版使用，且通过与在线资源相同的条目校验。
func (item *backupFeed) validate(p Plan) error {
	if !strings.HasPrefix(item.ID, "feed-") || !slices.ContainsFunc(p.Rules, func(r Rule) bool { return slices.Contains(r.Sets, item.ID) }) {
		return errors.New("模版包含无效资源引用")
	}
	if item.SRS != "" && !resourceURL(item.SRS) {
		return errors.New("无效的 SRS 资源地址")
	}
	// 导入备份不会自动访问未知地址；用户主动更新时再选择周期。
	item.Hours, item.Updated = 0, 0
	if !validName(item.Name) || len(item.Payload) == 0 || !slices.Contains([]string{"yaml", "mrs", "srs", "text"}, item.Format) {
		return errors.New("规则集信息不完整")
	}
	for _, s := range item.Payload {
		if !validEntry(item.Behavior, s) {
			return errors.New("规则集内容错误")
		}
	}
	return nil
}
