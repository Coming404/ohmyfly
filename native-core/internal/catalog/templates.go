// 在目录包内复用已有节点校验；模版模块仅取得只读连接和正规化函数。
package catalog

import (
	"errors"
	"io"

	P "github.com/metacubex/mihomo/constant/provider"
	"github.com/metacubex/mihomo/rules/provider"

	"github.com/Coming404/ohmyfly/native-core/internal/mihomocheck"
	"github.com/Coming404/ohmyfly/native-core/templates"
)

// OpenTemplates 随私有目录打开，避免二次连接不同的数据库。
func (s *Store) OpenTemplates(path string) (*templates.Workspace, error) {
	workspace, err := templates.Open(path, s.readDB, func(raw string, mihomo bool) (map[string]any, error) {
		if !mihomo {
			return decodeExportNode(raw)
		}
		node, err := prepareExportNode(checkedNode{raw: raw})
		if err != nil {
			return nil, err
		}
		if node.record.check.Status != mihomocheck.Supported {
			return nil, errors.New("航班未通过核心检查")
		}
		return node.config, nil
	})
	if err != nil {
		return nil, err
	}
	workspace.SetMRSDecoder(func(data []byte, kind string, dst io.Writer) error {
		behavior, err := P.ParseBehavior(kind)
		if err != nil {
			return err
		}
		// 以 MRS 作为输入格式时，核心输出等价文本。
		return provider.ConvertToMrs(data, behavior, P.MrsRule, dst)
	})
	return workspace, nil
}
