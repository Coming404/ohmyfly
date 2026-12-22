// 本地读取 SRS 中能按原义落为域名、关键词或目标网段的条件。
// 整份资源校验成功后才替换旧版本，不能把否定、交集或进程约束变成并集。
package templates

import (
	"bytes"
	"compress/zlib"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net/netip"
	"strings"
	"unicode/utf8"

	"github.com/metacubex/sing/common/domain"
	"go4.org/netipx"
)

const (
	srsDomain  = 2
	srsKeyword = 3
	srsPattern = 4
	srsNetwork = 6
	srsEnd     = 255
	srsVersion = 5
	maxNesting = 100
)

var invalidSRS = errors.New("SRS 内容损坏或超出资源限制")

// 地址集合使用有界解压；声明长度必须能在当前正文内兑现。
func decodeSRS(raw []byte, behavior string) ([]string, error) {
	if len(raw) < 5 || string(raw[:3]) != "SRS" {
		return nil, errors.New("不是 SRS 规则文件")
	}
	if raw[3] < 1 || raw[3] > srsVersion {
		return nil, fmt.Errorf("不支持 SRS 版本 %d", raw[3])
	}
	compressed, err := zlib.NewReader(bytes.NewReader(raw[4:]))
	if err != nil {
		return nil, invalidSRS
	}
	defer compressed.Close()
	data, err := io.ReadAll(io.LimitReader(compressed, maxResource+1))
	if err != nil || len(data) > maxResource {
		return nil, invalidSRS
	}
	r := srsReader{Reader: bytes.NewReader(data), behavior: behavior}
	if err = r.rules(0); err != nil {
		return nil, err
	}
	if r.Len() != 0 || len(r.entries) == 0 {
		return nil, invalidSRS
	}
	return r.entries, nil
}

type srsReader struct {
	*bytes.Reader
	behavior string
	size     int
	entries  []string
}

// SRS 根节点和 OR 子树有相同的计数编码。
func (r *srsReader) rules(depth int) error {
	n, err := binary.ReadUvarint(r)
	if err != nil || n == 0 || n > uint64(r.Len()) || depth > maxNesting {
		return invalidSRS
	}
	for range n {
		typ, err := r.ReadByte()
		if err != nil {
			return invalidSRS
		}
		switch typ {
		case 0:
			err = r.items()
		case 1:
			mode, e := r.ReadByte()
			if e != nil {
				return invalidSRS
			}
			if mode != 1 {
				return errors.New("SRS 包含不能拆分的逻辑交集")
			}
			err = r.rules(depth + 1)
		default:
			return invalidSRS
		}
		if err != nil {
			return err
		}
		inverse, e := r.ReadByte()
		if e != nil {
			return invalidSRS
		}
		if inverse != 0 {
			return errors.New("SRS 含反向匹配，不能按普通规则导入")
		}
	}
	return nil
}

// 一个普通规则中，目标域名、关键词与目标 IP 属于同一匹配集合。
func (r *srsReader) items() error {
	start := len(r.entries)
	for {
		typ, err := r.ReadByte()
		if err != nil {
			return invalidSRS
		}
		switch typ {
		case srsDomain:
			err = r.domains()
		case srsKeyword:
			err = r.patterns("DOMAIN-KEYWORD")
		case srsPattern:
			err = r.patterns("DOMAIN-REGEX")
		case srsNetwork:
			err = r.networks()
		case srsEnd:
			if len(r.entries) == start {
				return invalidSRS
			}
			return nil
		default:
			return fmt.Errorf("SRS 条件 %d 无法等价转换，保留原有规则", typ)
		}
		if err != nil {
			return err
		}
	}
}

// 仅按用户显式选择的类型存储，避免把并列的 IP 条件误写成域名。
func (r *srsReader) add(kind, value string) error {
	switch r.behavior {
	case "classical":
		value = kind + "," + value
	case "domain":
		if kind == "DOMAIN-SUFFIX" {
			if !strings.HasPrefix(value, ".") {
				value = "+." + value
			}
		} else if kind != "DOMAIN" {
			return errors.New("SRS 含非域名条件，请选择混合规则")
		}
	case "ipcidr":
		if !strings.HasPrefix(kind, "IP-CIDR") {
			return errors.New("SRS 含非网段条件，请选择混合规则")
		}
	default:
		return invalidSRS
	}
	r.size += len(value) + 1
	if r.size > maxResource || !utf8.ValidString(value) || !validEntry(r.behavior, value) {
		return invalidSRS
	}
	r.entries = append(r.entries, value)
	return nil
}

// 按线格式预检分配长度和树深，避免外部声明驱动无限分配或递归。
func (r *srsReader) domains() error {
	start, _ := r.Seek(0, io.SeekCurrent)
	version, e := r.ReadByte()
	if e != nil || version != 0 {
		return invalidSRS
	}
	if !r.validTree() {
		return invalidSRS
	}
	_, _ = r.Seek(start, io.SeekStart)
	matcher, err := domain.ReadMatcher(r)
	if err != nil {
		return invalidSRS
	}
	exact, suffix := matcher.Dump()
	for _, v := range exact {
		if err = r.add("DOMAIN", v); err != nil {
			return err
		}
	}
	for _, v := range suffix {
		if err = r.add("DOMAIN-SUFFIX", v); err != nil {
			return err
		}
	}
	return nil
}

// 关键字逐条展开，不能把它当成域名后缀。
func (r *srsReader) patterns(kind string) error {
	count, err := binary.ReadUvarint(r)
	if err != nil || count > uint64(r.Len()) {
		return invalidSRS
	}
	for range count {
		n, err := binary.ReadUvarint(r)
		if err != nil || n == 0 || n > uint64(r.Len()) {
			return invalidSRS
		}
		buf := make([]byte, n)
		if _, err = io.ReadFull(r, buf); err != nil {
			return invalidSRS
		}
		if err = r.add(kind, string(buf)); err != nil {
			return err
		}
	}
	return nil
}

// IP 集合采用起止地址对，按地址族拆成最少 CIDR。
func (r *srsReader) networks() error {
	version, err := r.ReadByte()
	if err != nil || version != 1 {
		return invalidSRS
	}
	var count uint64
	if binary.Read(r, binary.BigEndian, &count) != nil || count > uint64(r.Len()/10) {
		return invalidSRS
	}
	for range count {
		first, err := r.addr()
		if err != nil {
			return err
		}
		last, err := r.addr()
		if err != nil {
			return err
		}
		span := netipx.IPRangeFrom(first, last)
		if !span.IsValid() {
			return invalidSRS
		}
		kind := "IP-CIDR"
		if first.Is6() {
			kind = "IP-CIDR6"
		}
		for _, p := range span.Prefixes() {
			if err = r.add(kind, p.String()); err != nil {
				return err
			}
		}
	}
	return nil
}

// 地址长度与版本必须一致。
func (r *srsReader) addr() (netip.Addr, error) {
	n, err := binary.ReadUvarint(r)
	if err != nil || n != 4 && n != 16 {
		return netip.Addr{}, invalidSRS
	}
	var b [16]byte
	if _, err = io.ReadFull(r, b[:n]); err != nil {
		return netip.Addr{}, invalidSRS
	}
	addr, _ := netip.AddrFromSlice(b[:n])
	return addr, nil
}

// 压缩树按广度优先排列，每个零位代表一个孩子，一位结束当前父节点。
// 长度来自远端，先验证树可遍历、标签数和展开体积，再交给现有匹配器。
func (r *srsReader) validTree() bool {
	var tables [2][]uint64
	for i := range tables {
		n, err := binary.ReadUvarint(r)
		if err != nil || n == 0 || n > uint64(r.Len()/8) {
			return false
		}
		tables[i] = make([]uint64, n)
		if binary.Read(r, binary.BigEndian, tables[i]) != nil {
			return false
		}
	}
	n, err := binary.ReadUvarint(r)
	if err != nil || n == 0 || n > uint64(r.Len()) || uint64(len(tables[0]))*64 <= n {
		return false
	}
	leaves, edges := tables[0], tables[1]
	bit := func(words []uint64, i int) bool { return words[i/64]&(uint64(1)<<(i%64)) != 0 }
	nodes, at, depth, next, expanded := 1, 0, 0, 1, 0
	if bit(leaves, 0) {
		return false
	}
	for id := 0; id < nodes; id++ {
		if id == next {
			depth++
			next = nodes
		}
		if depth > 255 {
			return false
		}
		if bit(leaves, id) {
			expanded += depth + 1
			if expanded > maxResource {
				return false
			}
		}
		for {
			if at >= len(edges)*64 {
				return false
			}
			end := bit(edges, at)
			at++
			if end {
				break
			}
			nodes++
			if nodes > int(n)+1 {
				return false
			}
		}
	}
	return nodes == int(n)+1
}
