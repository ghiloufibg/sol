package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.math.Vec3;
import java.util.Arrays;

/** A growable array of floats. */
final class FloatList {

  private float[] values = new float[64];
  private int size;

  int size() {
    return size;
  }

  float get(final int index) {
    return values[index];
  }

  Vec3 vector(final int index) {
    return new Vec3(values[index * 3], values[index * 3 + 1], values[index * 3 + 2]);
  }

  void add(final Vec3 v) {
    add(v.x(), v.y(), v.z());
  }

  void add(final float... added) {
    if (size + added.length > values.length) {
      values = Arrays.copyOf(values, Math.max(values.length * 2, size + added.length));
    }
    System.arraycopy(added, 0, values, size, added.length);
    size += added.length;
  }

  void accumulate(final int index, final Vec3 v) {
    values[index * 3] += v.x();
    values[index * 3 + 1] += v.y();
    values[index * 3 + 2] += v.z();
  }

  float[] toArray() {
    return Arrays.copyOf(values, size);
  }
}
