package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.SolRenderException;

/**
 * @param shadowMapSize width and height of the shadow maps, in texels
 * @param exposure brightness multiplier
 */
public record RasterSettings(int shadowMapSize, float exposure) {

  public static final RasterSettings DEFAULT = new RasterSettings(2048, 1);

  public RasterSettings {
    if (shadowMapSize < 16 || shadowMapSize > View.MAX_SIZE || !(exposure > 0)) {
      throw new SolRenderException(
          "Invalid settings: shadow map size %d, exposure %s".formatted(shadowMapSize, exposure));
    }
  }

  public RasterSettings withExposure(final float newExposure) {
    return new RasterSettings(shadowMapSize, newExposure);
  }
}
