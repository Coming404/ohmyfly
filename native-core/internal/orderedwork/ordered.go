// 并行执行计算并按输入顺序提交结果；窗口随运行时CPU容量变化，不按节点数创建协程。
package orderedwork

import (
	"context"
	"iter"
	"runtime"
	"sync"
)

// Run 的输入与输出回调均由调用者协程执行，工作协程只处理独立数据。
func Run[T, R any](ctx context.Context, source iter.Seq[T], transform func(T) (R, error), emit func(R) error) error {
	ctx, cancel := context.WithCancel(ctx)
	var workers sync.WaitGroup
	defer func() { cancel(); workers.Wait() }()
	next, stop := iter.Pull(source)
	defer stop()
	type result struct {
		value R
		err   error
	}
	count := runtime.GOMAXPROCS(0)
	jobs := make([]chan T, count)
	results := make([]chan result, count)
	for i := range count {
		jobs[i] = make(chan T, 1)
		results[i] = make(chan result, 1)
		workers.Go(func() {
			for {
				select {
				case <-ctx.Done():
					return
				case item := <-jobs[i]:
					value, err := transform(item)
					select {
					case results[i] <- result{value, err}:
					case <-ctx.Done():
						return
					}
				}
			}
		})
	}
	pending := 0
	for i := range count {
		if err := ctx.Err(); err != nil {
			return err
		}
		item, ok := next()
		if !ok {
			break
		}
		jobs[i] <- item
		pending++
	}
	for i := 0; pending > 0; i = (i + 1) % count {
		var output result
		select {
		case <-ctx.Done():
			return ctx.Err()
		case output = <-results[i]:
		}
		if output.err != nil {
			return output.err
		}
		if err := emit(output.value); err != nil {
			return err
		}
		pending--
		if err := ctx.Err(); err != nil {
			return err
		}
		if item, ok := next(); ok {
			jobs[i] <- item
			pending++
		}
	}
	return ctx.Err()
}
