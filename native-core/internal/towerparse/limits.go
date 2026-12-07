// 集中维护解析器内部预算；保留既有默认值，不与订阅下载大小设置联动。
package towerparse

const (
	// 格式探测只预读前缀；这些字节仍保留在缓冲区供正文解析使用。
	peekSize = 64 * 1024
	// 链接和 YAML 逐行扫描共用初始缓冲容量，按需增长到单行上限。
	scanInitialBufferBytes = 64 * 1024
	// bufio.Scanner 的缓冲上限，包含识别行结束符所需的空间。
	maxScanLineBytes = 4 * 1024 * 1024
	// 仅限制 YAML 逐项扫描时单条记录的累计字节数，独立于单行上限。
	maxYAMLItemBytes = 4 * 1024 * 1024
	// 完整 YAML 文档的装载阈值；更大的正文改用逐项扫描，并非拒绝导入。
	yamlDocumentLoadThresholdBytes = 16 * 1024 * 1024
	// 连续解码的最大嵌套层数，超过后明确返回解析错误。
	maxBase64Layers = 3
)
