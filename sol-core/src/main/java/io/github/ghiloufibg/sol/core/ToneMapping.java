package io.github.ghiloufibg.sol.core;

/** Compresses unbounded linear light into the displayable range. */
public enum ToneMapping {
  /** Cuts everything brighter than white. */
  CLAMP {
    @Override
    float apply(final float value) {
      return value;
    }
  },
  /** {@code x / (1 + x)}: never saturates, low contrast. */
  REINHARD {
    @Override
    float apply(final float value) {
      return value / (1f + value);
    }
  },
  /** Narkowicz's fit of the ACES film curve. */
  FILMIC {
    @Override
    float apply(final float value) {
      return value * (2.51f * value + 0.03f) / (value * (2.43f * value + 0.59f) + 0.14f);
    }
  };

  abstract float apply(float value);

  public void apply(final LinearImage source, final float exposure, final PackedImage target) {
    if (source.width() != target.width() || source.height() != target.height()) {
      throw new SolImageException("Tone mapping needs two images of the same size");
    }
    final float[] data = source.data();
    final int[] pixels = target.pixels();
    for (int i = 0; i < pixels.length; i++) {
      pixels[i] =
          Srgb.pack(
              apply(data[i * 3] * exposure),
              apply(data[i * 3 + 1] * exposure),
              apply(data[i * 3 + 2] * exposure));
    }
  }
}
