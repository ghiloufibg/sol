package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.Srgb;
import io.github.ghiloufibg.sol.scene.Texture;

/** Bilinear lookups in the full-size image of a texture. */
final class TextureReader {

  private final Texture texture;
  private final float[] decode = new float[256];

  private TextureReader(final Texture texture, final boolean srgb) {
    this.texture = texture;
    for (int i = 0; i < 256; i++) {
      decode[i] = srgb ? Srgb.decode(i) : i / 255f;
    }
  }

  /** Null for a plain white texture, which changes nothing. */
  static TextureReader ofColors(final Texture texture) {
    return texture.equals(Texture.WHITE) ? null : new TextureReader(texture, true);
  }

  /** Null for a flat normal map, which changes nothing. */
  static TextureReader ofNormals(final Texture texture) {
    return texture.equals(Texture.FLAT) ? null : new TextureReader(texture, false);
  }

  void read(final float u, final float v, final float[] target) {
    final PackedImage image = texture.image();
    final float x = u * image.width() - 0.5f;
    final float y = v * image.height() - 0.5f;
    final int x0 = (int) Math.floor(x);
    final int y0 = (int) Math.floor(y);
    final float fx = x - x0;
    final float fy = y - y0;
    target[0] = target[1] = target[2] = 0;
    add(x0, y0, (1 - fx) * (1 - fy), target);
    add(x0 + 1, y0, fx * (1 - fy), target);
    add(x0, y0 + 1, (1 - fx) * fy, target);
    add(x0 + 1, y0 + 1, fx * fy, target);
  }

  private void add(final int x, final int y, final float weight, final float[] target) {
    final PackedImage image = texture.image();
    final int texel =
        image.get(
            texture.wrapS().apply(x, image.width()), texture.wrapT().apply(y, image.height()));
    target[0] += weight * decode[texel >> 16 & 0xFF];
    target[1] += weight * decode[texel >> 8 & 0xFF];
    target[2] += weight * decode[texel & 0xFF];
  }
}
