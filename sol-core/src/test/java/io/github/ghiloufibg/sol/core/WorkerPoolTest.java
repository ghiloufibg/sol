package io.github.ghiloufibg.sol.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicIntegerArray;
import org.junit.jupiter.api.Test;

class WorkerPoolTest {

  @Test
  void every_index_runs_exactly_once() {
    for (final int workers : new int[] {1, 2, 7}) {
      try (WorkerPool pool = new WorkerPool(workers)) {
        for (final int count : new int[] {0, 1, 5, 1000}) {
          final AtomicIntegerArray runs = new AtomicIntegerArray(count + 1);
          pool.forEach(
              count, (worker, index) -> runs.incrementAndGet(worker < workers ? index : count));
          for (int i = 0; i < count; i++) {
            assertThat(runs.get(i)).isEqualTo(1);
          }
          assertThat(runs.get(count)).isZero();
        }
      }
    }
  }

  @Test
  void failures_reach_the_caller() {
    try (WorkerPool pool = new WorkerPool(3)) {
      assertThatThrownBy(
              () ->
                  pool.forEach(
                      50,
                      (worker, index) -> {
                        throw new SolRenderException("broken tile");
                      }))
          .isInstanceOf(SolRenderException.class)
          .hasMessageContaining("broken tile");
      pool.forEach(3, (worker, index) -> {});
    }
    assertThatThrownBy(() -> new WorkerPool(0)).isInstanceOf(SolRenderException.class);
  }
}
