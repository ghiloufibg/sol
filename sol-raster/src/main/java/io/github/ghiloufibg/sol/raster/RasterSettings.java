package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.SolRenderException;

/**
 * @param shadowMapSize width and height of the shadow maps, in texels
 * @param exposure brightness multiplier
 * @param vectorized whether to process several pixels per instruction; the image is the same
 */
public record RasterSettings(int shadowMapSize, float exposure, boolean vectorized) {

  public static final RasterSettings DEFAULT = new RasterSettings(2048, 1, true);

  public RasterSettings {
    if (shadowMapSize < 16 || shadowMapSize > View.MAX_SIZE || !(exposure > 0)) {
      throw new SolRenderException(
          "Invalid settings: shadow map size %d, exposure %s".formatted(shadowMapSize, exposure));
    }
  }

  public RasterSettings withExposure(final float newExposure) {
    return new RasterSettings(shadowMapSize, newExposure, vectorized);
  }

  public RasterSettings withShadowMapSize(final int newSize) {
    return new RasterSettings(newSize, exposure, vectorized);
  }

  public RasterSettings withVectorized(final boolean newVectorized) {
    return new RasterSettings(shadowMapSize, exposure, newVectorized);
  }
}
