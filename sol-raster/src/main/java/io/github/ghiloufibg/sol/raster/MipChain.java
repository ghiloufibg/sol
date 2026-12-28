package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.Srgb;
import io.github.ghiloufibg.sol.scene.Texture;
import io.github.ghiloufibg.sol.scene.Wrap;
import java.util.ArrayList;
import java.util.List;

/**
 * A texture and its successive halvings, down to one texel. Reading the level whose texels are
 * about as large as the screen pixels keeps distant textures from shimmering.
 */
final class MipChain {

  private static final float[] SRGB_DECODE = new float[256];
  private static final float[] RAW_DECODE = new float[256];

  static {
    for (int i = 0; i < 256; i++) {
      SRGB_DECODE[i] = Srgb.decode(i);
      RAW_DECODE[i] = i / 255f;
    }
  }

  private final PackedImage[] levels;
  private final float[] decode;
  private final Wrap wrapS;
  private final Wrap wrapT;

  private MipChain(final Texture texture, final boolean srgb) {
    this.decode = srgb ? SRGB_DECODE : RAW_DECODE;
    this.wrapS = texture.wrapS();
    this.wrapT = texture.wrapT();
    final List<PackedImage> images = new ArrayList<>(List.of(texture.image()));
    while (images.getLast().width() > 1 || images.getLast().height() > 1) {
      images.add(halve(images.getLast(), decode, srgb));
    }
    this.levels = images.toArray(PackedImage[]::new);
  }

  static MipChain ofColors(final Texture texture) {
    return new MipChain(texture, true);
  }

  static MipChain ofNormals(final Texture texture) {
    return new MipChain(texture, false);
  }

  int width() {
    return levels[0].width();
  }

  int height() {
    return levels[0].height();
  }

  int levelCount() {
    return levels.length;
  }

  PackedImage level(final int index) {
    return levels[index];
  }

  /**
   * Averages blocks of texels in linear light. When a size is odd, blocks overlap partially and
   * texels are weighted by the area they cover.
   */
  private static PackedImage halve(
      final PackedImage source, final float[] decode, final boolean srgb) {
    final int width = Math.max(source.width() / 2, 1);
    final int height = Math.max(source.height() / 2, 1);
    final PackedImage target = new PackedImage(width, height);
    final float[] sum = new float[3];
    for (int y = 0; y < height; y++) {
      for (int x = 0; x < width; x++) {
        average(source, decode, x, y, width, height, sum);
        target.set(x, y, srgb ? Srgb.pack(sum[0], sum[1], sum[2]) : packRaw(sum));
      }
    }
    return target;
  }

  private static void average(
      final PackedImage source,
      final float[] decode,
      final int x,
      final int y,
      final int width,
      final int height,
      final float[] sum) {
    final float scaleX = (float) source.width() / width;
    final float scaleY = (float) source.height() / height;
    float total = 0;
    sum[0] = sum[1] = sum[2] = 0;
    for (int sy = (int) (y * scaleY); sy < Math.min((y + 1) * scaleY, source.height()); sy++) {
      final float weightY = Math.min((y + 1) * scaleY, sy + 1) - Math.max(y * scaleY, sy);
      for (int sx = (int) (x * scaleX); sx < Math.min((x + 1) * scaleX, source.width()); sx++) {
        final float weightX = Math.min((x + 1) * scaleX, sx + 1) - Math.max(x * scaleX, sx);
        final float weight = weightX * weightY;
        final int texel = source.get(sx, sy);
        sum[0] += weight * decode[texel >> 16 & 0xFF];
        sum[1] += weight * decode[texel >> 8 & 0xFF];
        sum[2] += weight * decode[texel & 0xFF];
        total += weight;
      }
    }
    sum[0] /= total;
    sum[1] /= total;
    sum[2] /= total;
  }

  private static int packRaw(final float[] rgb) {
    return 0xFF000000
        | (int) (rgb[0] * 255 + 0.5f) << 16
        | (int) (rgb[1] * 255 + 0.5f) << 8
        | (int) (rgb[2] * 255 + 0.5f);
  }

  /**
   * Trilinear filtering of many pixels: bilinear in the two nearest levels, then a blend of both.
   *
   * @param lod level of detail of each pixel; 0 or less magnifies the full-size image
   */
  void sample(
      final float[] u,
      final float[] v,
      final float[] lod,
      final int count,
      final float[] r,
      final float[] g,
      final float[] b) {
    final float last = levels.length - 1;
    for (int i = 0; i < count; i++) {
      final float level = Math.min(Math.max(lod[i], 0f), last);
      final int fine = (int) level;
      bilinear(levels[fine], u[i], v[i], 1f, i, r, g, b, true);
      final float blend = level - fine;
      if (blend > 0) {
        r[i] *= 1 - blend;
        g[i] *= 1 - blend;
        b[i] *= 1 - blend;
        bilinear(levels[fine + 1], u[i], v[i], blend, i, r, g, b, false);
      }
    }
  }

  private void bilinear(
      final PackedImage level,
      final float u,
      final float v,
      final float weight,
      final int i,
      final float[] r,
      final float[] g,
      final float[] b,
      final boolean first) {
    final int width = level.width();
    final int height = level.height();
    // Texel centres are at half-integer coordinates.
    final float x = u * width - 0.5f;
    final float y = v * height - 0.5f;
    final int x0 = (int) Math.floor(x);
    final int y0 = (int) Math.floor(y);
    final float fx = x - x0;
    final float fy = y - y0;
    final int left = wrap(wrapS, x0, width);
    final int right = wrap(wrapS, x0 + 1, width);
    final int top = wrap(wrapT, y0, height) * width;
    final int bottom = wrap(wrapT, y0 + 1, height) * width;
    final int[] texels = level.pixels();
    final int a = texels[top + left];
    final int c = texels[top + right];
    final int d = texels[bottom + left];
    final int e = texels[bottom + right];
    final float wa = (1 - fx) * (1 - fy) * weight;
    final float wc = fx * (1 - fy) * weight;
    final float wd = (1 - fx) * fy * weight;
    final float we = fx * fy * weight;
    final float red = blend(a >> 16, c >> 16, d >> 16, e >> 16, wa, wc, wd, we);
    final float green = blend(a >> 8, c >> 8, d >> 8, e >> 8, wa, wc, wd, we);
    final float blue = blend(a, c, d, e, wa, wc, wd, we);
    r[i] = first ? red : r[i] + red;
    g[i] = first ? green : g[i] + green;
    b[i] = first ? blue : b[i] + blue;
  }

  private float blend(
      final int a,
      final int c,
      final int d,
      final int e,
      final float wa,
      final float wc,
      final float wd,
      final float we) {
    return decode[a & 0xFF] * wa
        + decode[c & 0xFF] * wc
        + decode[d & 0xFF] * wd
        + decode[e & 0xFF] * we;
  }

  private static int wrap(final Wrap mode, final int texel, final int size) {
    // Masking is the common case and avoids an integer division.
    return mode == Wrap.REPEAT && (size & size - 1) == 0
        ? texel & size - 1
        : mode.apply(texel, size);
  }
}
