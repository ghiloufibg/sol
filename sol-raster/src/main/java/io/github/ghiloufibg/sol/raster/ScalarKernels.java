package io.github.ghiloufibg.sol.raster;

import static io.github.ghiloufibg.sol.raster.TriangleSlots.BARYCENTRIC_1;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.BARYCENTRIC_2;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.BASE;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.DELTA_1;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.DELTA_2;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.STRIDE;

import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Vec3;

/** One pixel at a time: the reference for {@link VectorKernels}. */
final class ScalarKernels implements RasterKernels {

  static final float INVERSE_PI = (float) (1 / Math.PI);

  /** Keeps logarithms finite where a texture does not vary. */
  static final float MIN_FOOTPRINT = 1e-20f;

  /** Avoids dividing by zero for a light or an eye touching the surface. */
  static final float MIN_SQUARED_DISTANCE = 1e-8f;

  @Override
  public void fill(
      final TriangleRasterizer triangle, final int slot, final float[] depth, final int[] slots) {
    triangle.fillScalar(slot, depth, slots);
  }

  @Override
  public void interpolate(
      final PixelBatch batch,
      final int length,
      final float[] slots,
      final int slot,
      final int x,
      final int y) {
    final int o = slot * STRIDE;
    final float rowW = slots[o] + slots[o + 2] * y;
    final float stepW = slots[o + 1];
    final float row1 = slots[o + BARYCENTRIC_1] + slots[o + BARYCENTRIC_1 + 2] * y;
    final float step1 = slots[o + BARYCENTRIC_1 + 1];
    final float row2 = slots[o + BARYCENTRIC_2] + slots[o + BARYCENTRIC_2 + 2] * y;
    final float step2 = slots[o + BARYCENTRIC_2 + 1];
    final int first = batch.count;
    for (int i = 0; i < length; i++) {
      final float w = 1f / (rowW + stepW * (x + i));
      final float b1 = (row1 + step1 * (x + i)) * w;
      final float b2 = (row2 + step2 * (x + i)) * w;
      final int target = first + i;
      batch.px[target] = attribute(slots, o, b1, b2);
      batch.py[target] = attribute(slots, o + 1, b1, b2);
      batch.pz[target] = attribute(slots, o + 2, b1, b2);
      batch.nx[target] = attribute(slots, o + Attributes.NORMAL, b1, b2);
      batch.ny[target] = attribute(slots, o + Attributes.NORMAL + 1, b1, b2);
      batch.nz[target] = attribute(slots, o + Attributes.NORMAL + 2, b1, b2);
      if (batch.shader.colorMap() != null || batch.shader.normalMap() != null) {
        batch.u[target] = attribute(slots, o + Attributes.UV, b1, b2);
        batch.v[target] = attribute(slots, o + Attributes.UV + 1, b1, b2);
        batch.lod[target] = levelOfDetail(slots, o, w, b1, b2);
      }
      if (batch.shader.normalMap() != null) {
        batch.tx[target] = attribute(slots, o + Attributes.TANGENT, b1, b2);
        batch.ty[target] = attribute(slots, o + Attributes.TANGENT + 1, b1, b2);
        batch.tz[target] = attribute(slots, o + Attributes.TANGENT + 2, b1, b2);
        batch.ts[target] = attribute(slots, o + Attributes.TANGENT + 3, b1, b2);
      }
    }
  }

  private static float attribute(
      final float[] slots, final int offset, final float b1, final float b2) {
    return slots[offset + BASE] + slots[offset + DELTA_1] * b1 + slots[offset + DELTA_2] * b2;
  }

  /**
   * Measures how fast texture coordinates move between neighbouring pixels, from the exact
   * derivative of a quotient: {@code (a / w)' = (a' - (a / w) * w') / w}.
   */
  private static float levelOfDetail(
      final float[] slots, final int o, final float w, final float b1, final float b2) {
    final float b1x = (slots[o + BARYCENTRIC_1 + 1] - b1 * slots[o + 1]) * w;
    final float b1y = (slots[o + BARYCENTRIC_1 + 2] - b1 * slots[o + 2]) * w;
    final float b2x = (slots[o + BARYCENTRIC_2 + 1] - b2 * slots[o + 1]) * w;
    final float b2y = (slots[o + BARYCENTRIC_2 + 2] - b2 * slots[o + 2]) * w;
    final float u1 = slots[o + DELTA_1 + Attributes.UV];
    final float v1 = slots[o + DELTA_1 + Attributes.UV + 1];
    final float u2 = slots[o + DELTA_2 + Attributes.UV];
    final float v2 = slots[o + DELTA_2 + Attributes.UV + 1];
    final float ux = b1x * u1 + b2x * u2;
    final float vx = b1x * v1 + b2x * v2;
    final float uy = b1y * u1 + b2y * u2;
    final float vy = b1y * v1 + b2y * v2;
    final float footprint = Math.max(ux * ux + vx * vx, uy * uy + vy * vy);
    return 0.5f * FastMath.log2(Math.max(footprint, MIN_FOOTPRINT));
  }

  @Override
  public void prepareNormals(final PixelBatch p, final boolean mapped) {
    for (int i = 0; i < p.count; i++) {
      float nx = p.nx[i];
      float ny = p.ny[i];
      float nz = p.nz[i];
      if (mapped) {
        final float mx = p.mx[i] * 2f - 1f;
        final float my = (p.my[i] * 2f - 1f) * p.ts[i];
        final float mz = p.mz[i] * 2f - 1f;
        final float bx = ny * p.tz[i] - nz * p.ty[i];
        final float by = nz * p.tx[i] - nx * p.tz[i];
        final float bz = nx * p.ty[i] - ny * p.tx[i];
        nx = p.tx[i] * mx + bx * my + nx * mz;
        ny = p.ty[i] * mx + by * my + ny * mz;
        nz = p.tz[i] * mx + bz * my + nz * mz;
      }
      final float scale = inverseLength(nx, ny, nz);
      p.nx[i] = nx * scale;
      p.ny[i] = ny * scale;
      p.nz[i] = nz * scale;
    }
  }

  @Override
  public void projectToShadowMap(final PixelBatch p, final ShadowMap map) {
    final Vec3 light = map.toLight();
    final float[] m = map.matrix();
    final float half = map.size() * 0.5f;
    for (int i = 0; i < p.count; i++) {
      final float cosine = p.gx[i] * light.x() + p.gy[i] * light.y() + p.gz[i] * light.z();
      final float sine = (float) Math.sqrt(Math.max(1f - cosine * cosine, 0f));
      final float offset = sine * map.normalOffset();
      final float x = p.gx[i] * offset + p.px[i];
      final float y = p.gy[i] * offset + p.py[i];
      final float z = p.gz[i] * offset + p.pz[i];
      p.facing[i] = cosine;
      p.shadowX[i] = (x * m[0] + y * m[4] + z * m[8] + (m[12] + 1f)) * half;
      p.shadowY[i] = (x * m[1] + y * m[5] + z * m[9] + (m[13] - 1f)) * -half;
      p.shadowZ[i] = (x * m[2] + y * m[6] + z * m[10] + (m[14] - 1f)) * -0.5f + map.bias();
    }
  }

  @Override
  public void addDirectional(
      final PixelBatch batch, final Vec3 eye, final Vec3 toLight, final Vec3 irradiance) {
    for (int i = 0; i < batch.count; i++) {
      addLight(batch, i, eye, toLight.x(), toLight.y(), toLight.z(), 1f, irradiance);
    }
  }

  @Override
  public void addPoint(
      final PixelBatch batch, final Vec3 eye, final Vec3 position, final Vec3 intensity) {
    for (int i = 0; i < batch.count; i++) {
      final float lx = position.x() - batch.px[i];
      final float ly = position.y() - batch.py[i];
      final float lz = position.z() - batch.pz[i];
      final float falloff = 1f / Math.max(lx * lx + ly * ly + lz * lz, MIN_SQUARED_DISTANCE);
      final float scale = (float) Math.sqrt(falloff);
      addLight(batch, i, eye, lx * scale, ly * scale, lz * scale, falloff, intensity);
    }
  }

  private static void addLight(
      final PixelBatch p,
      final int i,
      final Vec3 eye,
      final float lx,
      final float ly,
      final float lz,
      final float falloff,
      final Vec3 light) {
    final SurfaceShader shader = p.shader;
    final float nx = p.nx[i];
    final float ny = p.ny[i];
    final float nz = p.nz[i];
    final float facing = Math.max(nx * lx + ny * ly + nz * lz, 0f);

    float vx = eye.x() - p.px[i];
    float vy = eye.y() - p.py[i];
    float vz = eye.z() - p.pz[i];
    final float viewScale = inverseLength(vx, vy, vz);
    vx *= viewScale;
    vy *= viewScale;
    vz *= viewScale;
    final float hx = lx + vx;
    final float hy = ly + vy;
    final float hz = lz + vz;
    final float alignment = Math.max((nx * hx + ny * hy + nz * hz) * inverseLength(hx, hy, hz), 0f);
    // Dividing by this keeps the reflected energy constant whatever the shininess.
    final float normalization = (shader.shininess() + 8f) * (INVERSE_PI / 8f) * shader.specular();
    final float highlight = normalization * FastMath.pow(alignment, shader.shininess());

    final float received = facing * falloff * p.visibility[i];
    final float matte = shader.diffuse() * INVERSE_PI;
    final float white = highlight * (1f - shader.tint());
    final float tinted = matte + highlight * shader.tint();
    p.r[i] += (p.albedoR[i] * tinted + white) * received * light.x();
    p.g[i] += (p.albedoG[i] * tinted + white) * received * light.y();
    p.b[i] += (p.albedoB[i] * tinted + white) * received * light.z();
  }

  private static float inverseLength(final float x, final float y, final float z) {
    return 1f / (float) Math.sqrt(Math.max(x * x + y * y + z * z, MIN_SQUARED_DISTANCE));
  }
}
