// 导出标识只取生成日和实际条数，不从模版名、塔台名或 URL 拼接路径。
package templates

import (
	"strconv"
	"time"
)

// ExportTitle 将双端的本地日历日期固定到导出快照；非移动调用使用宿主日历。
func ExportTitle(day string, count int) string {
	const layout = "20060102"
	if _, err := time.Parse(layout, day); err != nil {
		day = time.Now().Format(layout)
	}
	return "OhMyFly-" + day + "-" + strconv.Itoa(count)
}
