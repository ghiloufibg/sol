package io.github.ghiloufibg.sol.viewer;

import java.util.Arrays;

/** Durations of the most recent frames. */
public final class FrameStatistics {

  private final long[] nanoseconds;
  private int next;
  private int count;

  public FrameStatistics(final int capacity) {
    if (capacity < 1) {
      throw new IllegalArgumentException("Capacity must be positive: " + capacity);
    }
    this.nanoseconds = new long[capacity];
  }

  public void add(final long frameNanoseconds) {
    nanoseconds[next] = frameNanoseconds;
    next = (next + 1) % nanoseconds.length;
    count = Math.min(count + 1, nanoseconds.length);
  }

  public double averageMilliseconds() {
    return Arrays.stream(nanoseconds, 0, count).average().orElse(0) / 1e6;
  }

  public double framesPerSecond() {
    final double average = averageMilliseconds();
    return average > 0 ? 1000 / average : 0;
  }

  /** Time under which the given share of frames, between 0 and 1, was completed. */
  public double percentileMilliseconds(final double share) {
    if (count == 0) {
      return 0;
    }
    final long[] sorted = Arrays.copyOf(nanoseconds, count);
    Arrays.sort(sorted);
    return sorted[Math.clamp((int) Math.ceil(share * count) - 1, 0, count - 1)] / 1e6;
  }

  public String summary() {
    return "%.0f fps  %.1f ms (99%%: %.1f ms)"
        .formatted(framesPerSecond(), averageMilliseconds(), percentileMilliseconds(0.99));
  }
}
