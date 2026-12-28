package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.Srgb;
import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Light;
import java.util.Arrays;
import java.util.List;

/**
 * Computes the colour of the pixels of a tile once it is known which triangle is visible in each,
 * so hidden surfaces cost nothing.
 */
final class TileShader {

  private static final int TILE = View.TILE;

  private final RasterKernels kernels;
  private final TileBuffers buffers;
  private final PixelBatch batch = new PixelBatch();
  private final float[] lod = new float[batch.lod.length];

  private Frame frame;

  TileShader(final RasterKernels kernels) {
    this.kernels = kernels;
    this.buffers = new TileBuffers(kernels);
  }

  void draw(final Frame target, final GeometryPass geometry, final int tile) {
    frame = target;
    buffers.draw(geometry, frame.view(), tile);
    final int tileX = tile % frame.view().tilesX() * TILE;
    final int tileY = tile / frame.view().tilesX() * TILE;
    final int width = Math.min(TILE, frame.view().width() - tileX);
    final int height = Math.min(TILE, frame.view().height() - tileY);
    for (int y = 0; y < height; y++) {
      int x = 0;
      while (x < width) {
        x = shadeRun(x, y, width, tileX, tileY);
      }
    }
    flush();
  }

  /** Handles the pixels showing the same triangle as pixel x, and returns the next one. */
  private int shadeRun(
      final int x, final int y, final int width, final int tileX, final int tileY) {
    final int[] slots = buffers.slots();
    final int row = y * TILE;
    final int slot = slots[row + x];
    int end = x + 1;
    while (end < width && slots[row + end] == slot) {
      end++;
    }
    final int target = (tileY + y) * frame.view().width() + tileX + x;
    if (slot == TileBuffers.EMPTY) {
      Arrays.fill(frame.pixels(), target, target + end - x, frame.background());
      return end;
    }
    final TriangleSlots triangles = buffers.triangles();
    final SurfaceShader shader = triangles.shader(slot);
    if (shader != batch.shader || batch.count + end - x > PixelBatch.CAPACITY) {
      flush();
      batch.shader = shader;
    }
    triangles.prepare(frame.scene(), slot, tileX, tileY);
    kernels.interpolate(batch, end - x, triangles.data(), slot, x, y);
    for (int i = 0; i < end - x; i++) {
      batch.target[batch.count + i] = target + i;
    }
    batch.count += end - x;
    return end;
  }

  private void flush() {
    if (batch.count > 0) {
      if (batch.shader.emissive()) {
        Arrays.fill(batch.r, 0, batch.count, batch.shader.color().x());
        Arrays.fill(batch.g, 0, batch.count, batch.shader.color().y());
        Arrays.fill(batch.b, 0, batch.count, batch.shader.color().z());
      } else {
        lookUpTextures();
        light();
      }
      write();
      batch.count = 0;
    }
  }

  private void lookUpTextures() {
    final SurfaceShader shader = batch.shader;
    final Vec3 color = shader.color();
    if (shader.colorMap() == null) {
      Arrays.fill(batch.albedoR, 0, batch.count, color.x());
      Arrays.fill(batch.albedoG, 0, batch.count, color.y());
      Arrays.fill(batch.albedoB, 0, batch.count, color.z());
    } else {
      sample(shader.colorMap(), batch.albedoR, batch.albedoG, batch.albedoB);
      for (int i = 0; i < batch.count; i++) {
        batch.albedoR[i] *= color.x();
        batch.albedoG[i] *= color.y();
        batch.albedoB[i] *= color.z();
      }
    }
    kernels.prepareNormals(batch, false);
    System.arraycopy(batch.nx, 0, batch.gx, 0, batch.count);
    System.arraycopy(batch.ny, 0, batch.gy, 0, batch.count);
    System.arraycopy(batch.nz, 0, batch.gz, 0, batch.count);
    if (shader.normalMap() != null) {
      sample(shader.normalMap(), batch.mx, batch.my, batch.mz);
      kernels.prepareNormals(batch, true);
    }
  }

  private void sample(final MipChain map, final float[] r, final float[] g, final float[] b) {
    final float size = FastMath.log2(Math.max(map.width(), map.height()));
    for (int i = 0; i < batch.count; i++) {
      lod[i] = batch.lod[i] + size;
    }
    map.sample(batch.u, batch.v, lod, batch.count, r, g, b);
  }

  private void light() {
    final Vec3 ambient = frame.scene().ambient();
    for (int i = 0; i < batch.count; i++) {
      batch.r[i] = batch.albedoR[i] * ambient.x();
      batch.g[i] = batch.albedoG[i] * ambient.y();
      batch.b[i] = batch.albedoB[i] * ambient.z();
    }
    final List<Light> lights = frame.scene().lights();
    for (int i = 0; i < lights.size(); i++) {
      switch (lights.get(i)) {
        case final Light.Directional light -> {
          frame.shadows()[i].apply(batch, kernels);
          kernels.addDirectional(
              batch, frame.eye(), light.direction().negate(), light.irradiance());
        }
        case final Light.Point light -> {
          Arrays.fill(batch.visibility, 0, batch.count, 1);
          kernels.addPoint(batch, frame.eye(), light.position(), light.intensity());
        }
      }
    }
  }

  private void write() {
    final float exposure = frame.exposure();
    final int[] pixels = frame.pixels();
    for (int i = 0; i < batch.count; i++) {
      pixels[batch.target[i]] =
          Srgb.pack(batch.r[i] * exposure, batch.g[i] * exposure, batch.b[i] * exposure);
    }
  }
}
