package io.github.ghiloufibg.sol.core;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A fixed pool of platform threads for CPU-bound rendering. Only one thread at a time may submit
 * work.
 */
public final class WorkerPool implements AutoCloseable {

  private final int workers;
  private final ExecutorService executor;

  public WorkerPool(final int workers) {
    if (workers < 1) {
      throw new SolRenderException("A pool needs at least one worker, got " + workers);
    }
    this.workers = workers;
    // The calling thread is a worker too.
    this.executor =
        workers == 1
            ? null
            : Executors.newFixedThreadPool(
                workers - 1, Thread.ofPlatform().daemon().name("sol-worker-", 1).factory());
  }

  public static WorkerPool ofAllProcessors() {
    return new WorkerPool(Runtime.getRuntime().availableProcessors());
  }

  public int workers() {
    return workers;
  }

  /**
   * Runs the task for every index in {@code [0, count)} and waits for all of them. Indices are
   * given to whichever worker is free, so results must not depend on which worker computed them.
   */
  public void forEach(final int count, final Task task) {
    final AtomicInteger next = new AtomicInteger();
    final int helpers = Math.min(workers, count) - 1;
    final Future<?>[] futures = new Future<?>[Math.max(helpers, 0)];
    for (int i = 0; i < helpers; i++) {
      final int worker = i + 1;
      futures[i] = executor.submit(() -> drain(worker, next, count, task));
    }
    RuntimeException failure = null;
    try {
      drain(0, next, count, task);
    } catch (final RuntimeException e) {
      next.set(count);
      failure = e;
    }
    for (final Future<?> future : futures) {
      failure = await(future, failure);
    }
    if (failure != null) {
      throw failure;
    }
  }

  private static void drain(
      final int worker, final AtomicInteger next, final int count, final Task task) {
    for (int i = next.getAndIncrement(); i < count; i = next.getAndIncrement()) {
      task.run(worker, i);
    }
  }

  private static RuntimeException await(final Future<?> future, final RuntimeException failure) {
    try {
      future.get();
      return failure;
    } catch (final InterruptedException e) {
      Thread.currentThread().interrupt();
      return new SolRenderException("Rendering was interrupted", e);
    } catch (final ExecutionException e) {
      return failure != null
          ? failure
          : new SolRenderException("Rendering failed: " + e.getCause(), e.getCause());
    }
  }

  @Override
  public void close() {
    if (executor != null) {
      executor.shutdownNow();
    }
  }

  /** Work on one index; {@code worker} identifies scratch memory that no other thread uses. */
  @FunctionalInterface
  public interface Task {
    void run(int worker, int index);
  }
}
