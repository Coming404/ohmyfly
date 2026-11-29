// 链接与YAML节点各自计算；输出与统计按原顺序合并，保持来源序号和错误语义。
package towerparse

import (
	"context"
	"iter"
	"strings"

	"github.com/Coming404/ohmyfly/native-core/internal/flight"
	"github.com/Coming404/ohmyfly/native-core/internal/orderedwork"
)

type parsedRecord struct {
	value flight.Flight
	stats Stats
}

func parseLinkRecord(text string, fromBase64 bool) (parsedRecord, error) {
	result := parsedRecord{stats: Stats{Candidates: 1}}
	match := linkScheme.FindStringSubmatch(text)
	if match == nil {
		result.stats.skip("malformed link")
		return result, nil
	}
	node, encoded, supported, err := parseLink(text)
	protocol := strings.ToLower(match[1])
	if !supported {
		result.stats.skip("unsupported protocol: " + protocol)
		return result, nil
	}
	if err != nil {
		result.stats.skip("invalid " + protocol + " link")
		return result, nil
	}
	if protocol == "mieru" {
		result.value, err = flight.NormalizeYAML(node)
	} else {
		result.value, err = flight.Normalize(node)
	}
	if err != nil {
		result.stats.skip("invalid " + protocol + " link")
		return result, nil
	}
	result.value.RawInput = text
	result.value.SourceFormat = string(FormatLink)
	result.value.FromBase64 = encoded || fromBase64
	result.stats.Parsed = 1
	return result, nil
}

func emitYAMLValues(ctx context.Context, values []any, emit func(flight.Flight) error, stats *Stats) error {
	source := func(yield func(any) bool) {
		for _, value := range values {
			if !yield(value) {
				return
			}
		}
	}
	return orderedwork.Run(ctx, iter.Seq[any](source), func(value any) (parsedRecord, error) {
		result := parsedRecord{}
		err := emitYAMLValue(value, func(value flight.Flight) error { result.value = value; return nil }, &result.stats)
		return result, err
	}, func(result parsedRecord) error { return emitParsedRecord(result, emit, stats) })
}

func emitParsedRecord(result parsedRecord, emit func(flight.Flight) error, stats *Stats) error {
	stats.Candidates += result.stats.Candidates
	stats.Skipped += result.stats.Skipped
	stats.init()
	for reason, count := range result.stats.SkippedByReason {
		stats.SkippedByReason[reason] += count
	}
	if result.stats.Parsed == 0 {
		return nil
	}
	if err := emit(result.value); err != nil {
		return err
	}
	stats.Parsed++
	return nil
}
