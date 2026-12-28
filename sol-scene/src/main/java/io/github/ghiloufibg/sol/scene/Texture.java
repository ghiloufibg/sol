package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.core.PackedImage;

/** An image applied to a surface. Colour textures hold sRGB values, normal maps hold raw ones. */
public record Texture(String name, PackedImage image, Wrap wrapS, Wrap wrapT) {

  /** Leaves the colour it multiplies unchanged. */
  public static final Texture WHITE = solid("white", 0xFFFFFFFF);

  /** A normal map that leaves normals unchanged. */
  public static final Texture FLAT = solid("flat", 0xFF8080FF);

  private static Texture solid(final String name, final int argb) {
    return new Texture(name, new PackedImage(1, 1, new int[] {argb}), Wrap.REPEAT, Wrap.REPEAT);
  }
}
