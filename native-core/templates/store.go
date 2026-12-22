// 包 templates 持久化用户模版，并只在首次启动或资源版本变化时释放内置内容。
package templates

import (
	"archive/zip"
	"bytes"
	"database/sql"
	"embed"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"os"
	"path/filepath"
	"strings"
	"sync"

	"go.yaml.in/yaml/v3"
)

//go:embed assets/*
var bundle embed.FS

const (
	stateFile = "local.json"
)

// Workspace 的文件操作与交接快照共用锁，导出过程不修改目录。
type Workspace struct {
	updating map[string]bool
	mrs      MRSDecoder
	mu       sync.Mutex
	root     string
	assets   string
	db       *sql.DB
	decode   func(string, bool) (map[string]any, error)
	index    catalog
	presets  map[string]Plan
	state    State
	session  *session
	output   *Output
}

// State 将当前方案与本地副本作为一个原子提交单元。
type State struct {
	Feeds    []Feed   `json:"feeds,omitempty"`
	Active   string   `json:"active"`
	Plans    []Plan   `json:"plans"`
	Hidden   []string `json:"hidden"`
	Options  Options  `json:"options"`
	Revision int64    `json:"revision"`
}

// Plan 仅保存选择与引用，不复制订阅凭据。
type Plan struct {
	Groups   []Group `json:"groups,omitempty"`
	Modified bool    `json:"modified,omitempty"`
	Version  int     `json:"version"`
	ID       string  `json:"id"`
	Name     string  `json:"name"`
	Template string  `json:"template"`
	Towers   []int64 `json:"towers"`
	Final    string  `json:"final"`
	Rules    []Rule  `json:"rules"`
	Base     string  `json:"base"`
}

// Rule 使用内置规则集或一条自定义域名规则。出口可指向指定航班。
type Rule struct {
	ID     string   `json:"id"`
	Name   string   `json:"name"`
	Icon   string   `json:"icon,omitempty"`
	Color  string   `json:"color,omitempty"`
	Route  string   `json:"route"`
	Sets   []string `json:"sets,omitempty"`
	Domain string   `json:"domain,omitempty"`
	Exact  bool     `json:"exact,omitempty"`
}

// Open 由目录初始化调用。旧用户副本损坏时保留原件，不能静默恢复出厂值。
func Open(path string, db *sql.DB, decode func(string, bool) (map[string]any, error)) (*Workspace, error) {
	root := filepath.Join(filepath.Dir(filepath.Dir(path)), "templates")
	if err := os.MkdirAll(root, 0700); err != nil {
		return nil, err
	}
	w := &Workspace{updating: map[string]bool{}, root: root, db: db, decode: decode}
	if err := w.loadCatalog(); err != nil {
		return nil, err
	}
	raw, err := os.ReadFile(filepath.Join(root, stateFile))
	fresh := errors.Is(err, os.ErrNotExist)
	if fresh {
		w.state = State{Active: w.index.Default, Options: w.index.Options}
	} else if err != nil {
		return nil, err
	} else if err := json.Unmarshal(raw, &w.state); err != nil {
		return nil, err
	}
	if err := w.reconcile(); err != nil {
		return nil, err
	}
	if fresh {
		if err := w.save(w.state); err != nil {
			return nil, err
		}
	}
	return w, nil
}

// install 先在同一文件系统内完整释放，进程中断不会暴露半套资源。
func (w *Workspace) install() error {
	if _, err := os.Stat(w.assets); !errors.Is(err, os.ErrNotExist) {
		return err
	}
	dir, err := os.MkdirTemp(w.root, ".install-")
	if err != nil {
		return err
	}
	defer os.RemoveAll(dir)
	files, err := bundle.ReadDir("assets")
	if err != nil {
		return err
	}
	for _, file := range files {
		name := file.Name()
		data, err := bundle.ReadFile("assets/" + name)
		if err != nil {
			return err
		}
		if name == "rules.zip" {
			if err := extract(dir, data); err != nil {
				return err
			}
			continue
		}
		if err := os.WriteFile(filepath.Join(dir, name), data, 0600); err != nil {
			return err
		}
	}
	return os.Rename(dir, w.assets)
}

// extract 仅接受打包时生成的纯文件名，不展开目录路径。
func extract(dir string, data []byte) error {
	archive, err := zip.NewReader(bytes.NewReader(data), int64(len(data)))
	if err != nil {
		return err
	}
	for _, file := range archive.File {
		if filepath.Base(file.Name) != file.Name || !strings.HasSuffix(file.Name, ".list") {
			return errors.New("内置规则文件名无效")
		}
		input, err := file.Open()
		if err != nil {
			return err
		}
		payload, err := io.ReadAll(input)
		closeErr := input.Close()
		if err != nil || closeErr != nil {
			return errors.Join(err, closeErr)
		}
		if err := os.WriteFile(filepath.Join(dir, file.Name), payload, 0600); err != nil {
			return err
		}
	}
	return nil
}

// current 从同一状态版本取出当前生效的模版。
func (s State) current() (Plan, error) {
	for _, p := range s.Plans {
		if p.ID == s.Active {
			return p, nil
		}
	}
	return Plan{}, errors.New("当前模版不存在")
}

// save 先持久化，再发布到内存；写入失败不切换用户模版。
func (w *Workspace) save(next State) error {
	next.Revision++
	data, err := json.Marshal(w.local(next))
	if err != nil {
		return err
	}
	f, err := os.CreateTemp(w.root, ".save-")
	if err != nil {
		return err
	}
	defer os.Remove(f.Name())
	_, err = f.Write(data)
	if err == nil {
		err = f.Sync()
	}
	if err = errors.Join(err, f.Close()); err != nil {
		return err
	}
	if err = os.Rename(f.Name(), filepath.Join(w.root, stateFile)); err != nil {
		return err
	}
	w.state = next
	w.output = nil
	return nil
}

// parseBase 禁止用户 YAML 抢占由模版生成的节点、策略和分流字段。
func parseBase(text string) (map[string]any, error) {
	var base map[string]any
	decoder := yaml.NewDecoder(strings.NewReader(text))
	if err := decoder.Decode(&base); err != nil || base["mode"] != "rule" {
		return nil, errors.New("请输入有效的 YAML 并保留 mode: rule")
	}
	if err := decoder.Decode(new(any)); err != io.EOF {
		return nil, errors.New("基础配置只能包含一份 YAML 文档")
	}
	for _, k := range []string{"proxies", "proxy-groups", "proxy-providers", "rules", "rule-providers"} {
		if _, exists := base[k]; exists {
			return nil, fmt.Errorf("%s 由模版生成，请从基础配置移除", k)
		}
	}
	return base, nil
}

// validate 界面保存与本地 JSON 导入共用边界。
func (w *Workspace) validate(p Plan) error { return w.validateWith(p, w.state) }

// 恢复备份时先针对未提交的资源快照校验。
func (w *Workspace) validateWith(p Plan, state State) error {
	if p.Version != 1 || !validName(p.Name) || !p.hasTarget(p.Final) {
		return errors.New("检查模版版本、名称和兜底出口")
	}
	if _, err := parseBase(p.Base); err != nil {
		return err
	}
	names := map[string]bool{"其余流量": true, "自动选择": true, "手动选择": true, "DIRECT": true, "REJECT": true}
	if err := p.validateGroups(names); err != nil {
		return err
	}
	ids := map[string]bool{}
	for _, r := range p.Rules {
		if r.ID == "" || ids[r.ID] {
			return errors.New("分流标识重复或为空")
		}
		ids[r.ID] = true
		if !validName(r.Name) || names[r.Name] || !p.hasTarget(r.Route) {
			return errors.New("规则名称重复或出口无效")
		}
		names[r.Name] = true
		if (r.Domain == "") == (len(r.Sets) == 0) {
			return errors.New("每项分流需要域名或规则集")
		}
		if r.Domain != "" && (!validName(r.Domain) || strings.ContainsAny(r.Domain, " /:*")) {
			return errors.New("请输入完整域名")
		}
		for _, key := range r.Sets {
			if !validName(key) || filepath.Base(key) != key {
				return errors.New("规则集名称无效")
			}
			if _, ok := state.feed(key); ok {
				continue
			}
			if _, err := os.Stat(filepath.Join(w.assets, key+".list")); err != nil {
				return fmt.Errorf("规则集 %s 不存在", key)
			}
		}
	}
	return nil
}

// validName 保证可嵌入规则与分区配置，不产生额外字段。
// formatBase 使用语法树而非映射重排，保留注释、锚点和字段顺序。
func formatBase(text string) (map[string]string, error) {
	if _, err := parseBase(text); err != nil {
		return nil, err
	}
	var doc yaml.Node
	if err := yaml.Unmarshal([]byte(text), &doc); err != nil {
		return nil, err
	}
	var formatted strings.Builder
	enc := yaml.NewEncoder(&formatted)
	enc.SetIndent(2)
	if err := enc.Encode(&doc); err != nil {
		return nil, err
	}
	if err := enc.Close(); err != nil {
		return nil, err
	}
	return map[string]string{"text": formatted.String()}, nil
}

// validName 拒绝会改变分区或分隔符含义的名称。
func validName(v string) bool {
	return strings.TrimSpace(v) != "" && !strings.ContainsAny(v, "\r\n,=[]\x00")
}
