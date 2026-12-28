package io.github.ghiloufibg.sol.scene;

/** How a texture continues outside of its [0, 1] square. */
public enum Wrap {
  REPEAT,
  CLAMP,
  MIRROR;

  /** Maps any texel coordinate into {@code [0, size)}. */
  public int apply(final int texel, final int size) {
    return switch (this) {
      case REPEAT -> Math.floorMod(texel, size);
      case CLAMP -> Math.min(Math.max(texel, 0), size - 1);
      case MIRROR -> {
        final int position = Math.floorMod(texel, 2 * size);
        yield position < size ? position : 2 * size - 1 - position;
      }
    };
  }
}
