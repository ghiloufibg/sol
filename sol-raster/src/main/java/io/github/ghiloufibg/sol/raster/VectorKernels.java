package io.github.ghiloufibg.sol.raster;

import static io.github.ghiloufibg.sol.raster.ScalarKernels.INVERSE_PI;
import static io.github.ghiloufibg.sol.raster.ScalarKernels.MIN_FOOTPRINT;
import static io.github.ghiloufibg.sol.raster.ScalarKernels.MIN_SQUARED_DISTANCE;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.BARYCENTRIC_1;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.BARYCENTRIC_2;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.BASE;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.DELTA_1;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.DELTA_2;
import static io.github.ghiloufibg.sol.raster.TriangleSlots.STRIDE;

import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Vec3;
import java.util.Arrays;
import jdk.incubator.vector.FloatVector;
import jdk.incubator.vector.IntVector;
import jdk.incubator.vector.VectorMask;
import jdk.incubator.vector.VectorOperators;
import jdk.incubator.vector.VectorSpecies;

/**
 * Several pixels per instruction. Each expression mirrors {@link ScalarKernels} operation by
 * operation, without fused multiply-adds, so that both give the same bits.
 *
 * <p>The work is cut into small loops that hand over arrays, never vectors: when the compiler does
 * not inline a call, vectors passed to it become objects, which is slower than not using vectors.
 */
final class VectorKernels implements RasterKernels {

  private static final VectorSpecies<Float> F = FloatVector.SPECIES_PREFERRED;
  private static final VectorSpecies<Integer> I = IntVector.SPECIES_PREFERRED;
  private static final int LANES = F.length();
  private static final IntVector IOTA = IntVector.zero(I).addIndex(1);
  private static final FloatVector FLOAT_IOTA = FloatVector.zero(F).addIndex(1);

  /**
   * Starts at a multiple of the vector length, so that vectors never cross the end of a row. The
   * extra pixels are outside of the triangle and fail the edge tests.
   */
  @Override
  public void fill(
      final TriangleRasterizer t, final int slot, final float[] depth, final int[] slots) {
    final int step0 = t.stepX(0);
    final int step1 = t.stepX(1);
    final int step2 = t.stepX(2);
    final IntVector ramp0 = IOTA.mul(step0);
    final IntVector ramp1 = IOTA.mul(step1);
    final IntVector ramp2 = IOTA.mul(step2);
    final int start = t.minX() & -LANES;
    for (int y = t.minY(); y <= t.maxY(); y++) {
      final int e0 = t.rowEdge(0, y);
      final int e1 = t.rowEdge(1, y);
      final int e2 = t.rowEdge(2, y);
      final float rowDepth = t.rowDepth(y);
      for (int x = start; x <= t.maxX(); x += LANES) {
        final IntVector union =
            ramp0.add(e0 + step0 * x).or(ramp1.add(e1 + step1 * x)).or(ramp2.add(e2 + step2 * x));
        final VectorMask<Integer> covered = union.compare(VectorOperators.GE, 0);
        if (covered.anyTrue()) {
          final int pixel = y * View.TILE + x;
          final FloatVector d = FLOAT_IOTA.add(x).mul(t.depthStepX()).add(rowDepth);
          final FloatVector old = FloatVector.fromArray(F, depth, pixel);
          final VectorMask<Float> visible = d.compare(VectorOperators.GT, old).and(covered.cast(F));
          old.blend(d, visible).intoArray(depth, pixel);
          IntVector.fromArray(I, slots, pixel).blend(slot, visible.cast(I)).intoArray(slots, pixel);
        }
      }
    }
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
    final int start = batch.count;
    final int end = start + length;
    barycentric(batch, start, end, slots, o, x, y);
    attribute(batch, start, end, slots, o + Attributes.POSITION, batch.px);
    attribute(batch, start, end, slots, o + Attributes.POSITION + 1, batch.py);
    attribute(batch, start, end, slots, o + Attributes.POSITION + 2, batch.pz);
    attribute(batch, start, end, slots, o + Attributes.NORMAL, batch.nx);
    attribute(batch, start, end, slots, o + Attributes.NORMAL + 1, batch.ny);
    attribute(batch, start, end, slots, o + Attributes.NORMAL + 2, batch.nz);
    if (batch.shader.colorMap() != null || batch.shader.normalMap() != null) {
      attribute(batch, start, end, slots, o + Attributes.UV, batch.u);
      attribute(batch, start, end, slots, o + Attributes.UV + 1, batch.v);
      levelOfDetail(batch, start, end, slots, o);
    }
    if (batch.shader.normalMap() != null) {
      attribute(batch, start, end, slots, o + Attributes.TANGENT, batch.tx);
      attribute(batch, start, end, slots, o + Attributes.TANGENT + 1, batch.ty);
      attribute(batch, start, end, slots, o + Attributes.TANGENT + 2, batch.tz);
      attribute(batch, start, end, slots, o + Attributes.TANGENT + 3, batch.ts);
    }
  }

  private static void barycentric(
      final PixelBatch batch,
      final int start,
      final int end,
      final float[] slots,
      final int o,
      final int x,
      final int y) {
    final float rowW = slots[o] + slots[o + 2] * y;
    final float row1 = slots[o + BARYCENTRIC_1] + slots[o + BARYCENTRIC_1 + 2] * y;
    final float row2 = slots[o + BARYCENTRIC_2] + slots[o + BARYCENTRIC_2 + 2] * y;
    for (int i = start; i < end; i += LANES) {
      final FloatVector column = FLOAT_IOTA.add(x + i - start);
      final FloatVector w = FloatVector.broadcast(F, 1f).div(column.mul(slots[o + 1]).add(rowW));
      w.intoArray(batch.w, i);
      column.mul(slots[o + BARYCENTRIC_1 + 1]).add(row1).mul(w).intoArray(batch.b1, i);
      column.mul(slots[o + BARYCENTRIC_2 + 1]).add(row2).mul(w).intoArray(batch.b2, i);
    }
  }

  private static void attribute(
      final PixelBatch batch,
      final int start,
      final int end,
      final float[] slots,
      final int offset,
      final float[] target) {
    final float base = slots[offset + BASE];
    final float delta1 = slots[offset + DELTA_1];
    final float delta2 = slots[offset + DELTA_2];
    for (int i = start; i < end; i += LANES) {
      FloatVector.fromArray(F, batch.b1, i)
          .mul(delta1)
          .add(base)
          .add(FloatVector.fromArray(F, batch.b2, i).mul(delta2))
          .intoArray(target, i);
    }
  }

  /**
   * The footprint is accumulated one screen direction at a time: 1 selects the steps in x of the
   * plane equations, and 2 those in y.
   */
  private static void levelOfDetail(
      final PixelBatch batch, final int start, final int end, final float[] slots, final int o) {
    footprint(batch, start, end, slots, o, 1, batch.lod);
    footprint(batch, start, end, slots, o, 2, batch.footprintY);
    for (int i = start; i < end; i += LANES) {
      FloatVector.fromArray(F, batch.lod, i)
          .max(FloatVector.fromArray(F, batch.footprintY, i))
          .max(MIN_FOOTPRINT)
          .intoArray(batch.lod, i);
    }
    log2(batch.lod, start, end, 0.5f);
  }

  private static void footprint(
      final PixelBatch batch,
      final int start,
      final int end,
      final float[] slots,
      final int o,
      final int step,
      final float[] target) {
    final float stepW = slots[o + step];
    final float step1 = slots[o + BARYCENTRIC_1 + step];
    final float step2 = slots[o + BARYCENTRIC_2 + step];
    final float u1 = slots[o + DELTA_1 + Attributes.UV];
    final float v1 = slots[o + DELTA_1 + Attributes.UV + 1];
    final float u2 = slots[o + DELTA_2 + Attributes.UV];
    final float v2 = slots[o + DELTA_2 + Attributes.UV + 1];
    for (int i = start; i < end; i += LANES) {
      final FloatVector w = FloatVector.fromArray(F, batch.w, i);
      final FloatVector d1 =
          FloatVector.broadcast(F, step1)
              .sub(FloatVector.fromArray(F, batch.b1, i).mul(stepW))
              .mul(w);
      final FloatVector d2 =
          FloatVector.broadcast(F, step2)
              .sub(FloatVector.fromArray(F, batch.b2, i).mul(stepW))
              .mul(w);
      final FloatVector du = d1.mul(u1).add(d2.mul(u2));
      final FloatVector dv = d1.mul(v1).add(d2.mul(v2));
      du.mul(du).add(dv.mul(dv)).intoArray(target, i);
    }
  }

  @Override
  public void prepareNormals(final PixelBatch p, final boolean mapped) {
    if (mapped) {
      bendNormals(p);
    }
    normalize(p.nx, p.ny, p.nz, p.count);
  }

  private static void normalize(
      final float[] x, final float[] y, final float[] z, final int count) {
    for (int i = 0; i < count; i += LANES) {
      final FloatVector vx = FloatVector.fromArray(F, x, i);
      final FloatVector vy = FloatVector.fromArray(F, y, i);
      final FloatVector vz = FloatVector.fromArray(F, z, i);
      final FloatVector scale =
          FloatVector.broadcast(F, 1f)
              .div(
                  vx.mul(vx)
                      .add(vy.mul(vy))
                      .add(vz.mul(vz))
                      .max(MIN_SQUARED_DISTANCE)
                      .lanewise(VectorOperators.SQRT));
      vx.mul(scale).intoArray(x, i);
      vy.mul(scale).intoArray(y, i);
      vz.mul(scale).intoArray(z, i);
    }
  }

  /** Vectors from each pixel to a point. */
  private static void towards(
      final PixelBatch p, final Vec3 point, final float[] x, final float[] y, final float[] z) {
    for (int i = 0; i < p.count; i += LANES) {
      FloatVector.broadcast(F, point.x()).sub(FloatVector.fromArray(F, p.px, i)).intoArray(x, i);
      FloatVector.broadcast(F, point.y()).sub(FloatVector.fromArray(F, p.py, i)).intoArray(y, i);
      FloatVector.broadcast(F, point.z()).sub(FloatVector.fromArray(F, p.pz, i)).intoArray(z, i);
    }
  }

  private static void bendNormals(final PixelBatch p) {
    for (int i = 0; i < p.count; i += LANES) {
      final FloatVector nx = FloatVector.fromArray(F, p.nx, i);
      final FloatVector ny = FloatVector.fromArray(F, p.ny, i);
      final FloatVector nz = FloatVector.fromArray(F, p.nz, i);
      final FloatVector tx = FloatVector.fromArray(F, p.tx, i);
      final FloatVector ty = FloatVector.fromArray(F, p.ty, i);
      final FloatVector tz = FloatVector.fromArray(F, p.tz, i);
      final FloatVector mx = FloatVector.fromArray(F, p.mx, i).mul(2f).sub(1f);
      final FloatVector side = FloatVector.fromArray(F, p.ts, i);
      final FloatVector my = FloatVector.fromArray(F, p.my, i).mul(2f).sub(1f).mul(side);
      final FloatVector mz = FloatVector.fromArray(F, p.mz, i).mul(2f).sub(1f);
      final FloatVector bx = ny.mul(tz).sub(nz.mul(ty));
      final FloatVector by = nz.mul(tx).sub(nx.mul(tz));
      final FloatVector bz = nx.mul(ty).sub(ny.mul(tx));
      tx.mul(mx).add(bx.mul(my)).add(nx.mul(mz)).intoArray(p.nx, i);
      ty.mul(mx).add(by.mul(my)).add(ny.mul(mz)).intoArray(p.ny, i);
      tz.mul(mx).add(bz.mul(my)).add(nz.mul(mz)).intoArray(p.nz, i);
    }
  }

  @Override
  public void projectToShadowMap(final PixelBatch p, final ShadowMap map) {
    final Vec3 light = map.toLight();
    final float[] m = map.matrix();
    final float half = map.size() * 0.5f;
    for (int i = 0; i < p.count; i += LANES) {
      final FloatVector gx = FloatVector.fromArray(F, p.gx, i);
      final FloatVector gy = FloatVector.fromArray(F, p.gy, i);
      final FloatVector gz = FloatVector.fromArray(F, p.gz, i);
      final FloatVector cosine = gx.mul(light.x()).add(gy.mul(light.y())).add(gz.mul(light.z()));
      final FloatVector offset =
          FloatVector.broadcast(F, 1f)
              .sub(cosine.mul(cosine))
              .max(0f)
              .lanewise(VectorOperators.SQRT)
              .mul(map.normalOffset());
      cosine.intoArray(p.facing, i);
      gx.mul(offset).add(FloatVector.fromArray(F, p.px, i)).intoArray(p.shadowX, i);
      gy.mul(offset).add(FloatVector.fromArray(F, p.py, i)).intoArray(p.shadowY, i);
      gz.mul(offset).add(FloatVector.fromArray(F, p.pz, i)).intoArray(p.shadowZ, i);
    }
    for (int i = 0; i < p.count; i += LANES) {
      final FloatVector x = FloatVector.fromArray(F, p.shadowX, i);
      final FloatVector y = FloatVector.fromArray(F, p.shadowY, i);
      final FloatVector z = FloatVector.fromArray(F, p.shadowZ, i);
      x.mul(m[0])
          .add(y.mul(m[4]))
          .add(z.mul(m[8]))
          .add(m[12] + 1f)
          .mul(half)
          .intoArray(p.shadowX, i);
      x.mul(m[1])
          .add(y.mul(m[5]))
          .add(z.mul(m[9]))
          .add(m[13] - 1f)
          .mul(-half)
          .intoArray(p.shadowY, i);
      x.mul(m[2])
          .add(y.mul(m[6]))
          .add(z.mul(m[10]))
          .add(m[14] - 1f)
          .mul(-0.5f)
          .add(map.bias())
          .intoArray(p.shadowZ, i);
    }
  }

  @Override
  public void addDirectional(
      final PixelBatch batch, final Vec3 eye, final Vec3 toLight, final Vec3 irradiance) {
    Arrays.fill(batch.lx, 0, batch.count, toLight.x());
    Arrays.fill(batch.ly, 0, batch.count, toLight.y());
    Arrays.fill(batch.lz, 0, batch.count, toLight.z());
    Arrays.fill(batch.falloff, 0, batch.count, 1f);
    addLight(batch, eye, irradiance);
  }

  @Override
  public void addPoint(
      final PixelBatch batch, final Vec3 eye, final Vec3 position, final Vec3 intensity) {
    towards(batch, position, batch.lx, batch.ly, batch.lz);
    for (int i = 0; i < batch.count; i += LANES) {
      final FloatVector lx = FloatVector.fromArray(F, batch.lx, i);
      final FloatVector ly = FloatVector.fromArray(F, batch.ly, i);
      final FloatVector lz = FloatVector.fromArray(F, batch.lz, i);
      final FloatVector falloff =
          FloatVector.broadcast(F, 1f)
              .div(lx.mul(lx).add(ly.mul(ly)).add(lz.mul(lz)).max(MIN_SQUARED_DISTANCE));
      final FloatVector scale = falloff.lanewise(VectorOperators.SQRT);
      falloff.intoArray(batch.falloff, i);
      lx.mul(scale).intoArray(batch.lx, i);
      ly.mul(scale).intoArray(batch.ly, i);
      lz.mul(scale).intoArray(batch.lz, i);
    }
    addLight(batch, eye, intensity);
  }

  private static void addLight(final PixelBatch p, final Vec3 eye, final Vec3 light) {
    receive(p);
    final SurfaceShader shader = p.shader;
    if (shader.specular() > 0) {
      align(p, eye);
      // Like FastMath.pow, but values that are not normal numbers are masked at the end.
      System.arraycopy(p.highlight, 0, p.exponent, 0, p.count);
      log2(p.exponent, 0, p.count, shader.shininess());
      exp2(p, (shader.shininess() + 8f) * (INVERSE_PI / 8f) * shader.specular());
    } else {
      Arrays.fill(p.highlight, 0, p.count, 0f);
    }
    accumulate(p, p.r, p.albedoR, light.x());
    accumulate(p, p.g, p.albedoG, light.y());
    accumulate(p, p.b, p.albedoB, light.z());
  }

  /** Share of the light arriving on each pixel. */
  private static void receive(final PixelBatch p) {
    for (int i = 0; i < p.count; i += LANES) {
      FloatVector.fromArray(F, p.nx, i)
          .mul(FloatVector.fromArray(F, p.lx, i))
          .add(FloatVector.fromArray(F, p.ny, i).mul(FloatVector.fromArray(F, p.ly, i)))
          .add(FloatVector.fromArray(F, p.nz, i).mul(FloatVector.fromArray(F, p.lz, i)))
          .max(0f)
          .mul(FloatVector.fromArray(F, p.falloff, i))
          .mul(FloatVector.fromArray(F, p.visibility, i))
          .intoArray(p.received, i);
    }
  }

  /** Leaves in {@code highlight} the cosine between the normal and the halfway direction. */
  private static void align(final PixelBatch p, final Vec3 eye) {
    towards(p, eye, p.hx, p.hy, p.hz);
    normalize(p.hx, p.hy, p.hz, p.count);
    add(p.hx, p.lx, p.count);
    add(p.hy, p.ly, p.count);
    add(p.hz, p.lz, p.count);
    normalizedDot(p);
  }

  private static void add(final float[] target, final float[] values, final int count) {
    for (int i = 0; i < count; i += LANES) {
      FloatVector.fromArray(F, target, i)
          .add(FloatVector.fromArray(F, values, i))
          .intoArray(target, i);
    }
  }

  private static void normalizedDot(final PixelBatch p) {
    for (int i = 0; i < p.count; i += LANES) {
      final FloatVector hx = FloatVector.fromArray(F, p.hx, i);
      final FloatVector hy = FloatVector.fromArray(F, p.hy, i);
      final FloatVector hz = FloatVector.fromArray(F, p.hz, i);
      final FloatVector scale =
          FloatVector.broadcast(F, 1f)
              .div(
                  hx.mul(hx)
                      .add(hy.mul(hy))
                      .add(hz.mul(hz))
                      .max(MIN_SQUARED_DISTANCE)
                      .lanewise(VectorOperators.SQRT));
      hx.mul(FloatVector.fromArray(F, p.nx, i))
          .add(hy.mul(FloatVector.fromArray(F, p.ny, i)))
          .add(hz.mul(FloatVector.fromArray(F, p.nz, i)))
          .mul(scale)
          .max(0f)
          .intoArray(p.highlight, i);
    }
  }

  private static void accumulate(
      final PixelBatch p, final float[] target, final float[] albedo, final float light) {
    final float matte = p.shader.diffuse() * INVERSE_PI;
    final float tint = p.shader.tint();
    for (int i = 0; i < p.count; i += LANES) {
      final FloatVector highlight = FloatVector.fromArray(F, p.highlight, i);
      FloatVector.fromArray(F, albedo, i)
          .mul(highlight.mul(tint).add(matte))
          .add(highlight.mul(1f - tint))
          .mul(FloatVector.fromArray(F, p.received, i))
          .mul(light)
          .add(FloatVector.fromArray(F, target, i))
          .intoArray(target, i);
    }
  }

  /** Replaces values with {@code log2(value) * factor}: see {@link FastMath#log2}. */
  private static void log2(
      final float[] values, final int start, final int end, final float factor) {
    for (int i = start; i < end; i += LANES) {
      final IntVector bits = FloatVector.fromArray(F, values, i).reinterpretAsInts();
      final IntVector exponent =
          bits.sub(FastMath.SQRT_HALF_BITS).lanewise(VectorOperators.ASHR, 23);
      final FloatVector mantissa =
          bits.sub(exponent.lanewise(VectorOperators.LSHL, 23)).reinterpretAsFloats();
      final FloatVector s = mantissa.sub(1f).div(mantissa.add(1f));
      final FloatVector s2 = s.mul(s);
      s2.mul(FastMath.LOG2_C7)
          .add(FastMath.LOG2_C5)
          .mul(s2)
          .add(FastMath.LOG2_C3)
          .mul(s2)
          .add(FastMath.LOG2_C1)
          .mul(s)
          .add(exponent.convert(VectorOperators.I2F, 0))
          .mul(factor)
          .intoArray(values, i);
    }
  }

  /**
   * Turns the cosines in {@code highlight} into {@code 2^exponent * factor}, or 0 where the cosine
   * has no logarithm: see {@link FastMath#exp2}.
   */
  private static void exp2(final PixelBatch p, final float factor) {
    for (int i = 0; i < p.count; i += LANES) {
      final FloatVector clamped = FloatVector.fromArray(F, p.exponent, i).max(-126f).min(127f);
      final FloatVector shifted = clamped.add(FastMath.ROUNDING_SHIFT);
      final FloatVector f = clamped.sub(shifted.sub(FastMath.ROUNDING_SHIFT));
      final FloatVector power =
          f.mul(FastMath.EXP2_C6)
              .add(FastMath.EXP2_C5)
              .mul(f)
              .add(FastMath.EXP2_C4)
              .mul(f)
              .add(FastMath.EXP2_C3)
              .mul(f)
              .add(FastMath.EXP2_C2)
              .mul(f)
              .add(FastMath.EXP2_C1)
              .mul(f)
              .add(1f)
              .mul(
                  shifted
                      .reinterpretAsInts()
                      .lanewise(VectorOperators.LSHL, 23)
                      .reinterpretAsFloats());
      final VectorMask<Float> valid =
          FloatVector.fromArray(F, p.highlight, i).compare(VectorOperators.GE, Float.MIN_NORMAL);
      FloatVector.zero(F).blend(power, valid).mul(factor).intoArray(p.highlight, i);
    }
  }
}
