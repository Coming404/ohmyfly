// 规则库将远程文件正规化为本地快照。更新失败继续保留上一版；未被引用才允许删除。
package templates

import (
	"bytes"
	"context"
	"crypto/rand"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/netip"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"strings"
	"time"
	"unicode/utf8"

	"go.yaml.in/yaml/v3"
)

const maxResource = 16 << 20

type Feed struct {
	SRS      string `json:"srs,omitempty"`
	Hours    int    `json:"hours,omitempty"`
	Updated  int64  `json:"updated,omitempty"`
	ID       string `json:"id"`
	Name     string `json:"name"`
	URL      string `json:"url"`
	Format   string `json:"format"`
	Behavior string `json:"behavior"`
	File     string `json:"file,omitempty"`
	Count    int    `json:"count,omitempty"`
}

// 调用宿主已锁定版本的官方解码器，保持模版核心可以独立编译。
type MRSDecoder func([]byte, string, io.Writer) error

func (w *Workspace) SetMRSDecoder(decode MRSDecoder) { w.mrs = decode }

// 限制解码后的数据量，避免压缩输入绕过下载长度上限。
type limitedBuffer struct {
	bytes.Buffer
	overflow bool
}

func (b *limitedBuffer) Write(p []byte) (int, error) {
	if len(p)+b.Len() > maxResource {
		b.overflow = true
		return 0, errors.New("规则集过大")
	}
	return b.Buffer.Write(p)
}

func (w *Workspace) download(ctx context.Context, f Feed) ([]string, error) {
	if f.Hours != 0 && f.Hours != 1 && f.Hours != 24 {
		return nil, errors.New("更新周期无效")
	}
	if f.SRS != "" && !resourceURL(f.SRS) {
		return nil, errors.New("请使用有效的 HTTPS 规则集直链")
	}
	u, err := url.Parse(f.URL)
	if err != nil || u.Hostname() == "" || u.User != nil || u.Fragment != "" || (u.Scheme != "https" && u.Scheme != "http") || strings.Contains(u.Path, "/blob/") {
		return nil, errors.New("请使用 HTTP 或 HTTPS 规则文件直链")
	}
	if f.Behavior != "domain" && f.Behavior != "ipcidr" && f.Behavior != "classical" {
		return nil, errors.New("无效的规则类型")
	}
	if f.Format == "mrs" && f.Behavior == "classical" {
		return nil, errors.New("MRS 不支持混合规则")
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u.String(), nil)
	if err != nil {
		return nil, errors.New("规则地址无效")
	}
	client := http.Client{Timeout: 25 * time.Second}
	res, err := client.Do(req)
	if err != nil {
		return nil, errors.New("请求规则文件失败")
	}
	defer res.Body.Close()
	if res.StatusCode != 200 {
		return nil, fmt.Errorf("规则服务器响应 %d", res.StatusCode)
	}
	data, err := io.ReadAll(io.LimitReader(res.Body, maxResource+1))
	if err != nil || len(data) > maxResource {
		return nil, errors.New("读取规则失败或超过 16 MiB")
	}
	return w.decodeFeed(f, data)
}

func (w *Workspace) decodeFeed(f Feed, raw []byte) ([]string, error) {
	var lines []string
	switch f.Format {
	case "srs":
		return decodeSRS(raw, f.Behavior)
	case "mrs":
		var buf limitedBuffer
		if w.mrs == nil || w.mrs(raw, f.Behavior, &buf) != nil || buf.overflow {
			return nil, errors.New("MRS 解析失败，请核对类型与大小")
		}
		lines = strings.Split(buf.String(), "\n")
	case "yaml":
		var doc struct {
			Payload []string `yaml:"payload"`
		}
		if err := yaml.Unmarshal(raw, &doc); err != nil {
			return nil, errors.New("YAML 应包含 payload 字符串列表")
		}
		lines = doc.Payload
	case "text":
		if !utf8.Valid(raw) {
			return nil, errors.New("规则文本不是 UTF-8")
		}
		lines = strings.Split(string(raw), "\n")
	default:
		return nil, errors.New("未知的规则格式")
	}
	var data []string
	for i, line := range lines {
		s := strings.TrimSpace(line)
		if s == "" || strings.HasPrefix(s, "#") || strings.HasPrefix(s, "//") {
			continue
		}
		if !validEntry(f.Behavior, s) {
			return nil, fmt.Errorf("第 %d 条内容与所选规则类型不符", i+1)
		}
		data = append(data, s)
	}
	if len(data) == 0 {
		return nil, errors.New("没有可用规则")
	}
	return data, nil
}

// 混合规则只接受可明确识别的匹配条件，拒绝将源文件中的策略名拼进当前出口。
func validEntry(behavior, v string) bool {
	if strings.ContainsAny(v, "\r\n\x00\t ") {
		return false
	}
	switch behavior {
	case "domain":
		return !strings.ContainsAny(v, ",/:<>[]{}=\"#;") && strings.Trim(v, "*+.") != ""
	case "ipcidr":
		_, err := netip.ParsePrefix(v)
		return err == nil
	case "classical":
		if pattern, ok := strings.CutPrefix(v, "DOMAIN-REGEX,"); ok {
			_, err := regexp.Compile(pattern)
			return err == nil && pattern != "" && !strings.Contains(pattern, ",")
		}
		parts := strings.Split(v, ",")
		if len(parts) != 2 && (len(parts) != 3 || parts[2] != "no-resolve") {
			return false
		}
		switch parts[0] {
		case "DOMAIN", "DOMAIN-SUFFIX", "DOMAIN-KEYWORD":
			return len(parts) == 2 && validEntry("domain", parts[1])
		case "IP-CIDR", "IP-CIDR6":
			return validEntry("ipcidr", parts[1])
		}
	}
	return false
}

func (s State) feed(id string) (Feed, bool) {
	for _, f := range s.Feeds {
		if f.ID == id {
			return f, true
		}
	}
	return Feed{}, false
}

// 切换缓存文件前必须成功提交元数据。清理失败不会影响新旧文件的可用性。
func (w *Workspace) commitFeed(f Feed, data []string, revision int64) error {
	if w.state.Revision != revision {
		return errors.New("规则库已变化，请重新打开")
	}
	old, exists := w.state.feed(f.ID)
	if f.ID != "" && !exists {
		return errors.New("自定义规则已删除")
	}
	if !validName(f.Name) {
		return errors.New("请填写有效的规则名称")
	}
	if !exists {
		f.ID = "feed-" + rand.Text()
	}
	for _, r := range w.index.Rules {
		if r.Name == f.Name {
			return errors.New("与内置规则同名")
		}
	}
	next := w.state
	next.Feeds = slices.Clone(next.Feeds)
	for _, x := range next.Feeds {
		if x.ID != f.ID && x.Name == f.Name {
			return errors.New("规则名称重复")
		}
	}
	f.File = rand.Text() + ".list"
	f.Count = len(data)
	f.Updated = time.Now().Unix()
	file := filepath.Join(w.root, f.File)
	if err := os.WriteFile(file, []byte(strings.Join(data, "\n")), 0600); err != nil {
		return err
	}
	if exists {
		for i, x := range next.Feeds {
			if x.ID == f.ID {
				next.Feeds[i] = f
			}
		}
	} else {
		next.Feeds = append(next.Feeds, f)
	}
	if err := w.save(next); err != nil {
		os.Remove(file)
		return err
	}
	w.stop()
	if exists {
		os.Remove(filepath.Join(w.root, old.File))
	}
	return nil
}

func (w *Workspace) deleteFeed(id string) error {
	f, ok := w.state.feed(id)
	if !ok {
		return errors.New("规则已不存在")
	}
	for _, p := range w.state.Plans {
		for _, r := range p.Rules {
			if slices.Contains(r.Sets, id) {
				return fmt.Errorf("请先从模版「%s」移除这条分流", p.Name)
			}
		}
	}
	next := w.state
	next.Feeds = slices.DeleteFunc(slices.Clone(next.Feeds), func(x Feed) bool { return x.ID == id })
	if err := w.save(next); err != nil {
		return err
	}
	w.stop()
	return os.Remove(filepath.Join(w.root, f.File))
}
