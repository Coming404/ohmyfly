// 本地配置交接只监听设备回环地址，每个交接会话拥有单独的路由和到期时间。
package templates

import (
	"crypto/rand"
	"errors"
	"net"
	"net/http"
	"strconv"
	"strings"
	"syscall"
	"time"
)

const loopback = "127.0.0.1"

// Options 只存储用户选择；IP、令牌和实际绑定端口始终取自运行中的会话。
type Options struct {
	Endpoint  bool            `json:"endpoint,omitempty"`
	Modes     map[string]bool `json:"modes,omitempty"`
	Excluded  []string        `json:"excluded,omitempty"`
	Port      int             `json:"port"`
	Minutes   int             `json:"minutes"`
	Client    string          `json:"client"`
	NodesOnly bool            `json:"nodesOnly"`
}

// SessionInfo 仅通过设置或交接面板返回，不持久化。
type SessionInfo struct {
	ImportURL string `json:"importURL"`
	IP        string `json:"ip"`
	Port      int    `json:"port"`
	Token     string `json:"token"`
	URL       string `json:"url"`
	Expires   int64  `json:"expires"`
}

type session struct {
	info   SessionInfo
	server *http.Server
	timer  *time.Timer
}

// validate 拒绝自定义越界值，零仅用于系统自动分配。
func (o Options) validate(w *Workspace) error {
	if o.Port < 0 || o.Port > 65535 {
		return errors.New("端口范围为 1 至 65535")
	}
	if o.Minutes < 1 || o.Minutes > 3 {
		return errors.New("有效期只能为 1、2、3 分钟")
	}
	client := w.target(o.Client)
	if client.LinksOnly && !o.NodesOnly {
		return errors.New("此客户端仅支持节点订阅")
	}
	if o.NodesOnly && !client.Nodes {
		return errors.New("此客户端只支持完整配置")
	}
	if client.Format == "" {
		return errors.New("不支持的客户端")
	}
	return nil
}

// listen 绑定本身就是端口预留。零端口由系统原子选择，避免先探测再监听的竞争。
func listen(port int) (net.Listener, error) {
	address := net.JoinHostPort(loopback, strconv.Itoa(port))
	for {
		l, err := net.Listen("tcp4", address)
		if port == 0 && errors.Is(err, syscall.EADDRINUSE) {
			continue
		}
		if err != nil {
			return nil, errors.New("无法监听本机端口，请检查占用或端口权限")
		}
		return l, nil
	}
}

// 客户端显示名不含扩展名，文件名仅由导出器生成。
func exportStem(file string) string { title, _, _ := strings.Cut(file, "."); return title }

// start 交接一份不可变输出，后续编辑不得改变其他客户端正在读取的配置。
func (w *Workspace) start() error {
	if w.output == nil {
		return errors.New("请先生成配置")
	}
	o := w.state.Options
	if err := o.validate(w); err != nil {
		return err
	}
	w.stop()
	l, err := listen(o.Port)
	if err != nil {
		return err
	}
	token := rand.Text()
	out := w.output
	route := "/" + token + "/" + out.File
	expires := time.Now().Add(time.Duration(o.Minutes) * time.Minute)
	info := SessionInfo{IP: loopback, Port: l.Addr().(*net.TCPAddr).Port, Token: token,
		URL: "http://" + l.Addr().String() + route, Expires: expires.UnixMilli()}
	info.ImportURL = w.target(o.Client).importURL(info.URL, o.NodesOnly, exportStem(out.File))
	handler := http.HandlerFunc(func(rw http.ResponseWriter, r *http.Request) {
		if r.URL.Path != route || time.Now().After(expires) || (r.Method != "GET" && r.Method != "HEAD") {
			http.NotFound(rw, r)
			return
		}
		body, contentType, name := out.Data, out.MIME, out.File
		if len(out.Document) > 0 {
			rw.Header().Set("Vary", anywhereFormat)
			if acceptsDocument(r.Header.Get(anywhereFormat)) {
				body, contentType, name = out.Document, mime["json"], out.documentFile
			} else if out.Structured == out.Count {
				http.Error(rw, "AJSON/1 required", http.StatusNotAcceptable)
				return
			}
		}
		rw.Header().Set("Content-Disposition", `attachment; filename="`+name+`"`)
		rw.Header().Set("Profile-Title", exportStem(name))
		rw.Header().Set("Content-Type", contentType)
		rw.Header().Set("Cache-Control", "no-store")
		rw.Header().Set("Content-Length", strconv.Itoa(len(body)))
		if r.Method == "GET" {
			if _, err := rw.Write(body); err != nil {
				return
			}
		}
	})
	srv := &http.Server{Handler: handler, ReadHeaderTimeout: 5 * time.Second, IdleTimeout: 5 * time.Second}
	s := &session{server: srv, info: info}
	w.session = s
	s.timer = time.AfterFunc(time.Until(expires), func() {
		w.mu.Lock()
		defer w.mu.Unlock()
		if w.session == s {
			w.stop()
		}
	})
	go func() {
		if err := srv.Serve(l); err != nil && !errors.Is(err, http.ErrServerClosed) {
			w.mu.Lock()
			defer w.mu.Unlock()
			if w.session == s {
				w.stop()
			}
		}
	}()
	return nil
}

// stop 仅关停当前监听器，旧的计时器不能关停后续的交接。
func (w *Workspace) stop() {
	if w.session == nil {
		return
	}
	w.session.timer.Stop()
	w.session.server.Close()
	w.session = nil
}
