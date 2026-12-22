// 前台和系统任务共用一处到期判断，后台不得覆盖用户修改或打断正在交接的配置。
package templates

import (
	"context"
	"slices"
	"time"
)

// RefreshDue 不持锁等待网络，失败只计数，旧规则和上一次成功时间保持不变。
func (w *Workspace) RefreshDue(ctx context.Context) map[string]int {
	ctx, cancel := context.WithTimeout(ctx, 22*time.Second)
	defer cancel()
	result := map[string]int{"updated": 0, "failed": 0}
	w.mu.Lock()
	feeds := slices.Clone(w.state.Feeds)
	w.mu.Unlock()
	for _, f := range feeds {
		if ctx.Err() != nil {
			result["failed"]++
			break
		}
		if f.Hours == 0 || time.Since(time.Unix(f.Updated, 0)) < time.Duration(f.Hours)*time.Hour {
			continue
		}
		w.mu.Lock()
		current, ok := w.state.feed(f.ID)
		rev := w.state.Revision
		available := ok && current == f && w.session == nil && !w.updating[f.ID]
		if available {
			w.updating[f.ID] = true
		}
		w.mu.Unlock()
		if !available {
			continue
		}
		entries, err := w.download(ctx, f)
		w.mu.Lock()
		delete(w.updating, f.ID)
		if err == nil && ctx.Err() == nil && w.session == nil && w.state.Revision == rev {
			err = w.commitFeed(f, entries, rev)
			if err == nil {
				result["updated"]++
			}
		}
		w.mu.Unlock()
		if err != nil || ctx.Err() != nil {
			result["failed"]++
		}
	}
	return result
}
