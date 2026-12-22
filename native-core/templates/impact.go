// 先把规则编译成真实的域名、后缀、关键字和网段索引，再比较两份顺序的首个命中。
// 排序只传规则 ID。判断依据必须来自当前工作区，不接受界面传入的规则内容或外部路径。
package templates

import (
	"context"
	"errors"
	"maps"
	"net/netip"
	"regexp"
	"slices"
	"strconv"
	"strings"

	"go4.org/netipx"
)

// before 和 after 是原始规则下标加一，零表示未命中。
type winner struct{ before, after int }
type matchIndex struct {
	patterns               map[*regexp.Regexp]winner
	rules                  []Rule
	order                  []int
	exact, suffix, keyword map[string]winner
	networks               map[netip.Prefix]winner
	unknown                bool
}

// 对同一条件只保留各自的首个命中；顺序与前缀长度无关。
func (x *matchIndex) merge(a, b winner) winner {
	if a.before == 0 || b.before > 0 && b.before < a.before {
		a.before = b.before
	}
	if a.after == 0 || b.after > 0 && x.order[b.after] < x.order[a.after] {
		a.after = b.after
	}
	return a
}

// 复用导出条件迭代，避免查询与实际写出对网段、混合规则有两套解释。
func (w *Workspace) indexOrder(ctx context.Context, p Plan, ids []string) (*matchIndex, error) {
	positions := make(map[string]int, len(ids))
	for i, id := range ids {
		positions[id] = i + 1
	}
	if len(ids) != len(p.Rules) || len(positions) != len(ids) {
		return nil, errors.New("匹配顺序不完整")
	}
	x := &matchIndex{patterns: map[*regexp.Regexp]winner{}, rules: p.Rules, order: make([]int, len(ids)+1), exact: map[string]winner{}, suffix: map[string]winner{}, keyword: map[string]winner{}, networks: map[netip.Prefix]winner{}}
	for i, r := range p.Rules {
		if err := ctx.Err(); err != nil {
			return nil, err
		}
		if positions[r.ID] == 0 {
			return nil, errors.New("分流已经改变，请重新排序")
		}
		x.order[i+1] = positions[r.ID]
		hit := winner{i + 1, i + 1}
		one := compiled{plan: Plan{Rules: []Rule{r}}}
		err := w.walk(one, func(kind, value, _ string) {
			if kind == "DOMAIN-REGEX" {
				expr, e := regexp.Compile(value)
				if e != nil {
					x.unknown = true
					return
				}
				x.patterns[expr] = hit
				return
			}
			value = strings.ToLower(strings.TrimSuffix(value, "."))
			switch kind {
			case "DOMAIN":
				x.exact[value] = x.merge(x.exact[value], hit)
			case "DOMAIN-SUFFIX":
				x.suffix[value] = x.merge(x.suffix[value], hit)
			case "DOMAIN-KEYWORD":
				x.keyword[value] = x.merge(x.keyword[value], hit)
			case "IP-CIDR", "IP-CIDR6":
				prefix, e := netip.ParsePrefix(value)
				if e != nil {
					x.unknown = true
					return
				}
				prefix = prefix.Masked()
				x.networks[prefix] = x.merge(x.networks[prefix], hit)
			default:
				x.unknown = true
			}
		})
		if err != nil {
			return nil, err
		}
	}
	return x, nil
}

// 先合并所有可能命中的父域名，再比较关键字，而不是默认最具体的条件胜出。
func (x *matchIndex) domain(s string) winner {
	best := x.exact[s]
	for label := s; label != ""; {
		if label != s {
			best = x.merge(best, x.suffix["."+label])
		}
		best = x.merge(best, x.suffix[label])
		_, label, _ = strings.Cut(label, ".")
	}
	for pattern, rule := range x.patterns {
		if pattern.MatchString(s) {
			best = x.merge(best, rule)
		}
	}
	for key, rule := range x.keyword {
		if strings.Contains(s, key) {
			best = x.merge(best, rule)
		}
	}
	return best
}

// 包含该地址的前缀在每个掩码长度上至多一个。
func (x *matchIndex) address(ip netip.Addr) winner {
	var best winner
	for bits := 0; bits <= ip.BitLen(); bits++ {
		prefix := netip.PrefixFrom(ip, bits).Masked()
		best = x.merge(best, x.networks[prefix])
	}
	return best
}

type impact struct {
	Before  string `json:"before"`
	After   string `json:"after"`
	Example string `json:"example"`
}

// 各域名边界及子域名分别检查。正反两种顺序都比较实际首命中，排除被第三条规则遮挡的假冲突。
func (x *matchIndex) compare(ctx context.Context) (map[string]any, error) {
	changed := map[winner]string{}
	record := func(v winner, example string) {
		if v.before == v.after || v.before == 0 || v.after == 0 || x.rules[v.before-1].Route == x.rules[v.after-1].Route {
			return
		}
		if prev := changed[v]; prev == "" || len(example) < len(prev) || len(example) == len(prev) && example < prev {
			changed[v] = example
		}
	}
	// 每个域名边界都核对。正则与关键词不能穷举所有字符串，合成样本按固定顺序且有界。
	const comparisonBudget = 2_000_000
	budget := comparisonBudget / max(1, len(x.keyword)+len(x.patterns))
	keywords := slices.Sorted(maps.Keys(x.keyword))
	probe := func(s string) {
		if budget == 0 || len(s) > 253 || strings.Contains(s, "..") {
			return
		}
		budget--
		record(x.domain(s), s)
	}
	for _, key := range keywords {
		if budget == 0 {
			break
		}
		probe(key + ".example")
		for _, other := range keywords {
			if budget == 0 {
				break
			}
			if x.keyword[key] != x.keyword[other] {
				probe(key + "." + other + ".example")
			}
		}
	}
	for s := range x.exact {
		record(x.domain(s), s)
	}
	for _, suffix := range slices.Sorted(maps.Keys(x.suffix)) {
		if err := ctx.Err(); err != nil {
			return nil, err
		}
		s := strings.TrimPrefix(suffix, ".")
		record(x.domain(s), s)
		// 根域名和深一层是两种不同的命中区间；避免 www 自己被更具体的规则遮挡。
		for i := 0; ; i++ {
			label := "www"
			if i != 0 {
				label = "check" + strconv.Itoa(i)
			}
			v := label + "." + s
			if len(v) > 253 {
				break
			}
			if x.exact[v].before == 0 && x.suffix[v].before == 0 {
				record(x.domain(v), v)
				break
			}
		}
		for _, key := range keywords {
			if budget == 0 {
				break
			}
			probe(key + "." + s)
		}
	}
	if err := x.compareNetworks(ctx, record); err != nil {
		return nil, err
	}
	rows := make([]impact, 0, len(changed))
	for pair, example := range changed {
		rows = append(rows, impact{x.rules[pair.before-1].ID, x.rules[pair.after-1].ID, example})
	}
	slices.SortFunc(rows, func(a, b impact) int { return strings.Compare(a.Example, b.Example) })
	return map[string]any{"changes": rows, "limited": x.unknown || len(x.keyword) > 0 || len(x.patterns) > 0}, nil
}

// 网段独立于域名：只按前缀边界比较，不向外部请求解析。
func (x *matchIndex) compareNetworks(ctx context.Context, record func(winner, string)) error {
	// IP 首命中只可能在某网段的起点或终点后改变，IPv6 也不需要枚举整段。
	for prefix := range x.networks {
		if err := ctx.Err(); err != nil {
			return err
		}
		span := netipx.RangeOfPrefix(prefix)
		for _, ip := range []netip.Addr{span.From(), span.To().Next()} {
			if ip.IsValid() {
				record(x.address(ip), ip.String())
			}
		}
	}
	return nil
}
