// 有序执行器的并发、失败与取消必须在返回前收回全部工作协程。
package orderedwork

import (
	"context"
	"errors"
	"reflect"
	"runtime"
	"slices"
	"sync/atomic"
	"testing"
	"time"
)

// 后项先完成时仍按输入顺序写出，不依赖计时等待来制造重排。
func TestRunPreservesOrder(t *testing.T) {
	old := runtime.GOMAXPROCS(2)
	defer runtime.GOMAXPROCS(old)
	ctx, cancel := context.WithTimeout(context.Background(), 5*time.Second)
	defer cancel()
	second := make(chan struct{})
	var output []int
	err := Run(ctx, slices.Values([]int{0, 1, 2, 3, 4}), func(value int) (int, error) {
		if value == 0 {
			select {
			case <-second:
			case <-ctx.Done():
				return 0, ctx.Err()
			}
		}
		if value == 1 {
			close(second)
		}
		return value, nil
	}, func(value int) error { output = append(output, value); return nil })
	if err != nil || !reflect.DeepEqual(output, []int{0, 1, 2, 3, 4}) {
		t.Fatalf("output=%v err=%v", output, err)
	}
}

// 取消或回调失败时停止继续写出，并等待已有计算结束。
func TestRunStopsAndJoins(t *testing.T) {
	for _, mode := range []string{"cancel", "transform", "emit"} {
		t.Run(mode, func(t *testing.T) {
			ctx, cancel := context.WithCancel(context.Background())
			defer cancel()
			expected := errors.New(mode)
			var active atomic.Int32
			emitted := 0
			err := Run(ctx, slices.Values([]int{0, 1, 2, 3, 4, 5}), func(value int) (int, error) {
				active.Add(1)
				defer active.Add(-1)
				if mode == "transform" && value == 0 {
					return 0, expected
				}
				return value, nil
			}, func(value int) error {
				emitted++
				if mode == "cancel" {
					cancel()
					return nil
				}
				return expected
			})
			if mode == "cancel" {
				expected = context.Canceled
			}
			if !errors.Is(err, expected) || active.Load() != 0 || emitted > 1 {
				t.Fatalf("err=%v active=%d emitted=%d", err, active.Load(), emitted)
			}
		})
	}
}
