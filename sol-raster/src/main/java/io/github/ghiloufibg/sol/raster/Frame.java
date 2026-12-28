package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.math.Vec3;

/**
 * Everything that stays the same while a frame is drawn.
 *
 * @param shadows one per light of the scene, null for lights without shadows
 * @param background packed colour of empty pixels
 */
record Frame(
    RasterScene scene,
    View view,
    Vec3 eye,
    ShadowMap[] shadows,
    float exposure,
    int background,
    int[] pixels) {}
