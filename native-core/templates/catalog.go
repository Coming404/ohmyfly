// 出厂目录定义模版和规则；用户修改是独立副本，删除标记与出厂资源分开保存。
package templates

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"slices"
)

type Client struct {
	Icon           string   `json:"icon,omitempty"`
	Providers      bool     `json:"providers"`
	EndpointOption bool     `json:"endpointOption"`
	LinksOnly      bool     `json:"linksOnly"`
	Ciphers        []string `json:"ciphers,omitempty"`
	Family         string   `json:"family"`
	Protocols      []string `json:"protocols"`
	Install        string   `json:"install"`
	Subscription   string   `json:"subscription"`
	Nodes          bool     `json:"nodes"`
	Name           string   `json:"name"`
	Format         string   `json:"format"`
}

type catalog struct {
	Revision  string   `json:"revision"`
	Default   string   `json:"default"`
	Templates []string `json:"templates"`
	Rules     []Rule   `json:"rules"`
	Options   Options  `json:"options"`
	Clients   []Client `json:"clients"`
}

// loadCatalog 不从 UI 或用户文件拼接系统资源路径。
func (w *Workspace) loadCatalog() error {
	raw, err := bundle.ReadFile("assets/catalog.json")
	if err != nil {
		return err
	}
	if err := json.Unmarshal(raw, &w.index); err != nil {
		return err
	}
	w.assets = filepath.Join(w.root, w.index.Revision)
	if err := w.install(); err != nil {
		return err
	}
	w.presets = make(map[string]Plan)
	definitions := map[string]Rule{}
	for _, r := range w.index.Rules {
		if r.ID == "" || definitions[r.ID].ID != "" {
			return errors.New("内置规则标识重复或为空")
		}
		definitions[r.ID] = r
	}
	base, err := os.ReadFile(filepath.Join(w.assets, "base.yaml"))
	if err != nil {
		return err
	}
	for _, id := range w.index.Templates {
		var ref struct {
			ID, Name, Final string
			Rules           []string
		}
		data, err := os.ReadFile(filepath.Join(w.assets, id+".json"))
		if err != nil {
			return err
		}
		if err = json.Unmarshal(data, &ref); err != nil {
			return err
		}
		if ref.ID != id || w.presets[id].ID != "" {
			return errors.New("模版目录标识错误")
		}
		p := Plan{Version: 1, ID: id, Name: ref.Name, Template: id, Final: ref.Final, Base: string(base), Towers: []int64{}, Rules: []Rule{}}
		for _, key := range ref.Rules {
			rule, ok := definitions[key]
			if !ok {
				return fmt.Errorf("模版 %s 缺少规则 %s", id, key)
			}
			p.Rules = append(p.Rules, rule)
		}
		if err := w.validate(p); err != nil {
			return err
		}
		w.presets[id] = p
	}
	if _, ok := w.presets[w.index.Default]; !ok {
		return errors.New("未指定有效的默认模版")
	}
	return nil
}

// reconcile 仅补齐新发布的模版，不覆盖已修改副本，也不复活用户删除的条目。
func (w *Workspace) reconcile() error {
	local := w.state.Plans
	seen := map[string]bool{}
	for _, p := range local {
		seen[p.ID] = true
	}
	for _, id := range w.index.Templates {
		if seen[id] || slices.Contains(w.state.Hidden, id) {
			continue
		}
		w.state.Plans = append(w.state.Plans, w.presets[id])
	}
	if len(w.state.Plans) == 0 {
		return errors.New("没有可用模版")
	}
	if _, err := w.state.current(); err != nil {
		w.state.Active = w.state.Plans[0].ID
	}
	if w.target(w.state.Options.Client).Format == "" {
		w.state.Options.Client = w.index.Options.Client
	}
	if !w.target(w.state.Options.Client).Nodes {
		w.state.Options.NodesOnly = false
	}
	return w.state.Options.validate(w)
}

// 本地文件只写改过的模版；原样使用的模版在升级时跟随新资源。
func (w *Workspace) local(next State) State {
	next.Plans = slices.DeleteFunc(slices.Clone(next.Plans), func(p Plan) bool {
		_, builtin := w.presets[p.ID]
		return builtin && !p.Modified
	})
	return next
}

// 已撤下的出厂模版仍保留用户修改副本；只有仍有原件的模版才可还原。
func (w *Workspace) preset(id string) (Plan, error) {
	p, ok := w.presets[id]
	if !ok {
		return Plan{}, errors.New("没有对应的出厂模版")
	}
	return p, nil
}
