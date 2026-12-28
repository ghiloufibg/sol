package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.math.Vec3;
import java.util.Map;

/**
 * Everything that stays the same while a frame is drawn.
 *
 * @param shadows shadow maps of the directional lights, by index in the lights of the scene
 * @param background packed colour of empty pixels
 */
record Frame(
    RasterScene scene,
    View view,
    Vec3 eye,
    Map<Integer, ShadowMap> shadows,
    float exposure,
    int background,
    int[] pixels) {}
