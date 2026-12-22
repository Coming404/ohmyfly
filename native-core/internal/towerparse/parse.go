// 塔台解析公共入口；YAML 文档与逐项恢复共用节点规范化出口。
package towerparse

import (
	"bufio"
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"iter"
	"maps"
	"math"
	"regexp"
	"strings"

	"go.yaml.in/yaml/v3"

	"github.com/Coming404/ohmyfly/native-core/internal/flight"
	"github.com/Coming404/ohmyfly/native-core/internal/orderedwork"
)

var linkScheme = regexp.MustCompile(`^([A-Za-z][A-Za-z0-9+.-]*):\/\/`)

func parseReader(source io.Reader, emit func(flight.Flight) error) (Stats, error) {
	return parseReaderContext(context.Background(), source, emit)
}

func parseReaderContext(ctx context.Context, source io.Reader, emit func(flight.Flight) error) (Stats, error) {
	stats := Stats{}
	reader, prefix, err := peekReader(source)
	if err != nil {
		return stats, err
	}
	format := DetectFormat(prefix)
	for format == FormatBase64 && stats.Base64Layers < maxBase64Layers {
		stats.Base64Layers++
		stats.Base64++
		reader, prefix, err = peekReader(newBase64StreamReader(reader))
		if err != nil {
			stats.skip("invalid base64")
			return stats, err
		}
		format = DetectFormat(prefix)
	}
	stats.init()
	if stats.Base64Layers > 0 {
		stats.FormatCounts[string(FormatBase64)] = stats.Base64Layers
	}
	if format == FormatBase64 {
		stats.skip("base64 depth exceeded")
		return stats, fmt.Errorf("Base64 嵌套超过解析上限（%d 层）", maxBase64Layers)
	}
	stats.FormatCounts[string(format)]++
	switch format {
	case formatProfile:
		return parseProfile(ctx, reader, profileSection.Match(prefix), emit, stats)
	case FormatYAML:
		stats.YAML++
		return parseYAMLContext(ctx, reader, emit, stats)
	case FormatLink:
		stats.Links++
		return parseLinks(ctx, reader, emit, stats)
	default:
		stats.skip("unknown format")
		return stats, nil
	}
}

func peekReader(source io.Reader) (*bufio.Reader, []byte, error) {
	reader := bufio.NewReaderSize(source, peekSize)
	prefix, err := reader.Peek(peekSize)
	if err == bufio.ErrBufferFull {
		return reader, prefix, nil
	}
	if err != nil && err != io.EOF {
		return nil, nil, err
	}
	return reader, prefix, nil
}

func parseLinks(ctx context.Context, source io.Reader, emit func(flight.Flight) error, stats Stats) (Stats, error) {
	scanner := bufio.NewScanner(source)
	scanner.Buffer(make([]byte, scanInitialBufferBytes), maxScanLineBytes)
	line := 0
	input := func(yield func(string) bool) {
		for scanner.Scan() {
			line++
			text := jsTrimSpace(scanner.Text())
			if text == "" || strings.HasPrefix(text, "#") {
				continue
			}
			if !emitLinkLine(text, yield) {
				return
			}
		}
	}
	err := orderedwork.Run(ctx, iter.Seq[string](input), func(text string) (parsedRecord, error) {
		return parseLinkRecord(text, stats.Base64Layers > 0)
	}, func(result parsedRecord) error { return emitParsedRecord(result, emit, &stats) })
	if err != nil {
		return stats, err
	}
	if err := scanner.Err(); err != nil {
		stats.skip(scanErrReason(err))
		return stats, scanInputError(err, line+1, "link")
	}
	return stats, nil
}

type yamlItem struct {
	start int
	lines []string
}

// 优先完整装载 YAML；装载失败或超过文档装载阈值时，改用逐项扫描。
// 逐项扫描只跳过损坏的条目，不将装载阈值当作来源大小上限。
func parseYAML(source io.Reader, emit func(flight.Flight) error, stats Stats) (Stats, error) {
	return parseYAMLContext(context.Background(), source, emit, stats)
}

func parseYAMLContext(ctx context.Context, source io.Reader, emit func(flight.Flight) error, stats Stats) (Stats, error) {
	data, err := io.ReadAll(io.LimitReader(source, yamlDocumentLoadThresholdBytes+1))
	if err != nil {
		stats.skip(scanErrReason(err))
		return stats, err
	}
	if len(data) > yamlDocumentLoadThresholdBytes {
		return scanYAML(io.MultiReader(bytes.NewReader(data), source), emit, stats)
	}
	if records, ok := clientRecords(data); ok {
		return emitYAMLDocument(ctx, records, emit, stats)
	}
	value, err := loadClashYAML(string(data))
	if err != nil {
		return scanYAML(bytes.NewReader(data), emit, stats)
	}
	return emitYAMLDocument(ctx, value, emit, stats)
}

// emitYAMLDocument mirrors the three root shapes upstream accepts: a map with a
// proxies array, a map that is itself one node, and a top-level node list.
func emitYAMLDocument(ctx context.Context, value any, emit func(flight.Flight) error, stats Stats) (Stats, error) {
	if items, ok := value.([]any); ok {
		if err := emitYAMLValues(ctx, items, emit, &stats); err != nil {
			return stats, err
		}
		return stats, nil
	}
	root, ok := yamlMapping(value)
	if !ok {
		if isFalsyYAML(value) {
			stats.skip("empty YAML")
		} else {
			stats.skip("unrecognized YAML")
		}
		return stats, nil
	}
	if proxies, ok := root["proxies"].([]any); ok {
		if err := emitYAMLValues(ctx, proxies, emit, &stats); err != nil {
			return stats, err
		}
	} else if err := emitYAMLValue(root, emit, &stats); err != nil {
		return stats, err
	}
	if providers, ok := yamlMapping(root["proxy-providers"]); ok {
		collectProviders(providers, &stats)
	}
	return stats, nil
}

func emitYAMLValue(value any, emit func(flight.Flight) error, stats *Stats) error {
	// 上游忽略列表中的标量；数组仍是对象，进入缺失类型的失败分支。
	if !isYAMLCollection(value) {
		return nil
	}
	stats.Candidates++
	record, ok := yamlMapping(value)
	if !ok {
		stats.skip("malformed YAML item")
		return nil
	}
	return emitYAMLRecord(record, emit, stats)
}

func emitYAMLRecord(record map[string]any, emit func(flight.Flight) error, stats *Stats) error {
	// 保存规范化前字段的 YAML 表示；不声称保留源文档空白、注释或锚点布局。
	raw, err := yaml.Marshal(record)
	if err != nil {
		return err
	}
	record = maps.Clone(record)
	if err := normalizeYAMLNode(record); err != nil {
		stats.skip("invalid YAML item")
		return nil
	}
	flightValue, err := flight.NormalizeYAML(record)
	if err != nil {
		stats.skip("invalid YAML item")
		return nil
	}
	flightValue.RawInput = string(raw)
	flightValue.SourceFormat = string(FormatYAML)
	if err := emit(flightValue); err != nil {
		return err
	}
	stats.Parsed++
	return nil
}

func isYAMLCollection(value any) bool {
	switch value.(type) {
	case map[string]any, map[any]any, []any:
		return true
	}
	return false
}

// isFalsyYAML matches the JS falsy roots upstream reports as an empty config.
func isFalsyYAML(value any) bool {
	switch v := value.(type) {
	case nil:
		return true
	case bool:
		return !v
	case int:
		return v == 0
	case int64:
		return v == 0
	case uint64:
		return v == 0
	case float64:
		return v == 0 || math.IsNaN(v)
	case string:
		return v == ""
	}
	return false
}

func yamlMapping(value any) (map[string]any, bool) {
	switch value.(type) {
	case map[string]any, map[any]any:
		return asMap(value)
	}
	return nil, false
}

func leadingSpaces(line string) int {
	for index := 0; index < len(line); index++ {
		if line[index] != ' ' && line[index] != '\t' {
			return index
		}
	}
	return len(line)
}

func rootKey(line string) (string, string, bool) {
	key, value, ok := yamlMappingKey(line)
	return key, value, ok && (key == "proxies" || key == "proxy-providers")
}

// emitYAMLItem handles one item from the fallback scanner with the same
// scalar rules as the whole-document path.
func emitYAMLItem(item yamlItem, emit func(flight.Flight) error, stats *Stats) error {
	stats.Candidates++
	value, err := decodeSingleYAML(strings.Join(item.lines, "\n"))
	if err != nil {
		stats.skip("malformed YAML item")
		return nil
	}
	record, ok := asMap(value)
	if !ok {
		stats.skip("malformed YAML item")
		return nil
	}
	return emitYAMLRecord(record, emit, stats)
}

// 扫描超限只返回预算信息，其他读取失败保留行号且不包含输入原文。
func scanInputError(err error, line int, format string) error {
	if errors.Is(err, bufio.ErrTooLong) {
		return fmt.Errorf("内容单行超过解析上限（%d MiB）", maxScanLineBytes/(1024*1024))
	}
	return fmt.Errorf("line %d: %s input error", line, format)
}

func scanErrReason(err error) string {
	if errors.Is(err, bufio.ErrTooLong) {
		return "line too long"
	}
	return "read error"
}

func asMap(value any) (map[string]any, bool) {
	switch record := value.(type) {
	case map[string]any:
		return record, true
	case map[any]any:
		out := make(map[string]any, len(record))
		for key, child := range record {
			name, ok := key.(string)
			if !ok {
				return nil, false
			}
			out[name] = child
		}
		return out, true
	case []any:
		if len(record) != 1 {
			return nil, false
		}
		return asMap(record[0])
	default:
		return nil, false
	}
}

func extractProvider(item yamlItem, stats *Stats) {
	value, err := decodeSingleYAML(strings.Join(item.lines, "\n"))
	if err == nil && value == nil {
		return
	}
	providers, ok := yamlMapping(value)
	if err != nil || !ok {
		stats.skip("malformed proxy-provider")
		return
	}
	collectProviders(providers, stats)
}

func collectProviders(providers map[string]any, stats *Stats) {
	for name, raw := range providers {
		fields, ok := asMap(raw)
		if !ok {
			stats.skip("malformed proxy-provider")
			continue
		}
		url, _ := fields["url"].(string)
		stats.provider(ProxyProvider{Name: name, URL: url, Fields: fields})
	}
}
