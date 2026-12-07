// 节点配置检查只创建并释放官方适配器，不执行拨号、测速或全局核心启动。
package mihomocheck

import (
	"context"
	"encoding/json"
	"fmt"
	"net"
	"net/netip"
	"runtime/debug"
	"strings"

	"github.com/metacubex/mihomo/adapter"
	"go.yaml.in/yaml/v3"
)

// 检查状态独立于连通性；未知错误不得被误归类为协议不支持。
const (
	Supported   = "supported"
	Unsupported = "unsupported"
	Failed      = "error"
)

// Result 随节点配置保存，版本来自实际链接的核心模块。
type Result struct {
	Status  string `json:"status"`
	Reason  string `json:"reason,omitempty"`
	Version string `json:"version"`
}

// Version 只读取构建模块信息，避免与 go.mod 重复维护版本号。
var Version = coreVersion()

func coreVersion() string {
	info, ok := debug.ReadBuildInfo()
	if ok {
		for _, dependency := range info.Deps {
			if dependency.Path == "github.com/metacubex/mihomo" {
				return dependency.Version
			}
		}
	}
	return "unknown"
}

// Configuration 为导入检查和导出生成同一份配置；不修改目录保存的原始字段。
func Configuration(name string, fields json.RawMessage) (map[string]any, error) {
	// JSON 是 YAML 子集；直接解出整数、布尔和集合，防止 json.Number 被导出成字符串。
	var config map[string]any
	if err := yaml.Unmarshal(fields, &config); err != nil {
		return nil, err
	}
	if config == nil {
		return nil, fmt.Errorf("节点配置为空")
	}
	config["name"] = name
	// HTTPS 分享链接使用独立类型；Mihomo 配置使用 HTTP 加 TLS 标志。
	if config["type"] == "https" {
		config["type"] = "http"
		config["tls"] = true
	}
	return config, nil
}

// 这些协议的构造会注册全局服务、启动本地后台，或读取用户主机文件。
func unavailableReason(config map[string]any) string {
	switch config["type"] {
	case "zerotier", "easytier":
		return "该协议加载会初始化本地网络服务，导入阶段未启动服务检查"
	case "ssh":
		if key, ok := config["private-key"].(string); ok && key != "" && !strings.Contains(key, "PRIVATE KEY") {
			return "SSH 私钥指向本地文件，导入阶段未读取主机文件"
		}
	}
	if dialer, ok := config["dialer-proxy"].(string); ok && strings.TrimSpace(dialer) != "" {
		return "该配置引用 dialer-proxy，单节点检查未校验代理引用关系"
	}
	return ""
}

// 核心拨号注入保持 ParseProxy 在配置检查期间不会建立外网连接。
type noNetworkDialer struct{}

func (noNetworkDialer) DialContext(context.Context, string, string) (net.Conn, error) {
	return nil, fmt.Errorf("Mihomo 配置检查不执行拨号")
}

func (noNetworkDialer) ListenPacket(context.Context, string, string, netip.AddrPort) (net.PacketConn, error) {
	return nil, fmt.Errorf("Mihomo 配置检查不执行拨号")
}

// Check 使用调用方生成的独立配置；成功创建的适配器在返回前释放。
func Check(config map[string]any) Result {
	result := Result{Status: Supported, Version: Version}
	kind, hasType := config["type"].(string)
	if !hasType || kind == "" {
		result.Status = Failed
		result.Reason = "缺少协议类型"
		return result
	}
	if reason := unavailableReason(config); reason != "" {
		result.Status = Failed
		result.Reason = reason
		return result
	}
	// 先用无外部资源的 direct 检查 Mux，防止官方包装失败时遗失已创建的协议适配器。
	if mux, exists := config["smux"].(map[string]any); exists {
		probe, err := adapter.ParseProxy(map[string]any{"name": "mux-check", "type": "direct", "smux": mux},
			adapter.WithDialerForAPI(noNetworkDialer{}))
		if err != nil {
			result.Status, result.Reason = Failed, redactReason(err.Error(), config)
			return result
		}
		if err := probe.Close(); err != nil {
			result.Status, result.Reason = Failed, "释放 Mux 检查资源失败："+redactReason(err.Error(), config)
			return result
		}
	}
	proxy, err := adapter.ParseProxy(config, adapter.WithDialerForAPI(noNetworkDialer{}))
	if err != nil {
		result.Status = Failed
		if strings.HasPrefix(err.Error(), "unsupport proxy type:") {
			result.Status, result.Reason = Unsupported, "当前核心不支持该协议"
			return result
		}
		if strings.Contains(err.Error(), "support is disabled by") {
			result.Status = Unsupported
			result.Reason = "当前 Mihomo 移动构建未启用该协议"
			return result
		}
		result.Reason = redactReason(err.Error(), config)
		return result
	}
	if err := proxy.Close(); err != nil {
		result.Status = Failed
		result.Reason = "释放检查资源失败：" + redactReason(err.Error(), config)
	}
	return result
}

// 核心错误保留字段原因，但不复制节点密钥及认证值到检查状态中。
func redactReason(reason string, value any) string {
	switch value := value.(type) {
	case map[string]any:
		for key, child := range value {
			key = strings.ToLower(key)
			if strings.Contains(key, "password") || strings.Contains(key, "secret") ||
				strings.Contains(key, "key") || strings.Contains(key, "token") || key == "uuid" || key == "authorization" {
				if text, ok := child.(string); ok && text != "" {
					reason = strings.ReplaceAll(reason, text, "[已隐藏]")
				}
			}
			reason = redactReason(reason, child)
		}
	case []any:
		for _, child := range value {
			reason = redactReason(reason, child)
		}
	}
	return reason
}
