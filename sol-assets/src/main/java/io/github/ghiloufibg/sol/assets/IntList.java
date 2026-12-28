package io.github.ghiloufibg.sol.assets;

import java.util.Arrays;

/** A growable array of integers. */
final class IntList {

  private int[] values = new int[64];
  private int size;

  int size() {
    return size;
  }

  void add(final int value) {
    if (size == values.length) {
      values = Arrays.copyOf(values, size * 2);
    }
    values[size++] = value;
  }

  int[] toArray() {
    return Arrays.copyOf(values, size);
  }
}
