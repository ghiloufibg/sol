package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import java.util.Arrays;

/** Draws the edges of every triangle, without hiding anything. */
public final class WireframeRenderer {

  private static final int BACKGROUND = 0xFF101418;
  private static final int LINE = 0xFFE8D9A0;

  /** Visible volume in clip space: {@code -w <= x, y, z <= w}, as pairs of axis and sign. */
  private static final int CLIP_PLANES = 6;

  private WireframeRenderer() {}

  public static void render(final Scene scene, final Camera camera, final PackedImage target) {
    Arrays.fill(target.pixels(), BACKGROUND);
    final Mat4 viewProjection =
        camera.projection((float) target.width() / target.height()).multiply(camera.view());
    for (final Instance instance : scene.instances()) {
      drawMesh(instance.mesh(), viewProjection.multiply(instance.transform()), target);
    }
  }

  private static void drawMesh(final Mesh mesh, final Mat4 matrix, final PackedImage target) {
    final float[] clip = toClipSpace(mesh, matrix);
    final int[] indices = mesh.indices();
    for (int i = 0; i < indices.length; i += 3) {
      drawEdge(clip, indices[i], indices[i + 1], target);
      drawEdge(clip, indices[i + 1], indices[i + 2], target);
      drawEdge(clip, indices[i + 2], indices[i], target);
    }
  }

  private static float[] toClipSpace(final Mesh mesh, final Mat4 matrix) {
    final float[] m = matrix.toColumns();
    final float[] p = mesh.positions();
    final float[] clip = new float[mesh.vertexCount() * 4];
    for (int v = 0; v < mesh.vertexCount(); v++) {
      for (int row = 0; row < 4; row++) {
        clip[v * 4 + row] =
            m[row] * p[v * 3] + m[4 + row] * p[v * 3 + 1] + m[8 + row] * p[v * 3 + 2] + m[12 + row];
      }
    }
    return clip;
  }

  /**
   * Clips a segment in homogeneous coordinates, before dividing by w: a point behind the camera has
   * no meaningful position on the screen.
   */
  private static void drawEdge(
      final float[] clip, final int a, final int b, final PackedImage target) {
    float start = 0;
    float end = 1;
    for (int plane = 0; plane < CLIP_PLANES; plane++) {
      final float da = distance(clip, a, plane);
      final float db = distance(clip, b, plane);
      if (!(da >= 0 || db >= 0)) {
        return;
      }
      if (da < 0) {
        start = Math.max(start, da / (da - db));
      } else if (db < 0) {
        end = Math.min(end, da / (da - db));
      }
    }
    if (start <= end) {
      drawLine(
          screenX(clip, a, b, start, target),
          screenY(clip, a, b, start, target),
          screenX(clip, a, b, end, target),
          screenY(clip, a, b, end, target),
          target);
    }
  }

  private static float distance(final float[] clip, final int vertex, final int plane) {
    final float coordinate = clip[vertex * 4 + plane / 2];
    final float w = clip[vertex * 4 + 3];
    return plane % 2 == 0 ? w + coordinate : w - coordinate;
  }

  private static float screenX(
      final float[] clip, final int a, final int b, final float t, final PackedImage target) {
    return (divided(clip, a, b, t, 0) * 0.5f + 0.5f) * target.width();
  }

  private static float screenY(
      final float[] clip, final int a, final int b, final float t, final PackedImage target) {
    return (0.5f - divided(clip, a, b, t, 1) * 0.5f) * target.height();
  }

  private static float divided(
      final float[] clip, final int a, final int b, final float t, final int axis) {
    return mix(clip[a * 4 + axis], clip[b * 4 + axis], t)
        / mix(clip[a * 4 + 3], clip[b * 4 + 3], t);
  }

  private static float mix(final float a, final float b, final float t) {
    return a + (b - a) * t;
  }

  private static void drawLine(
      final float x0, final float y0, final float x1, final float y1, final PackedImage target) {
    final int steps = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
    for (int i = 0; i <= steps; i++) {
      final float t = steps == 0 ? 0 : (float) i / steps;
      // Points exactly on the right or bottom border belong to the last pixel.
      final int x = Math.min((int) mix(x0, x1, t), target.width() - 1);
      final int y = Math.min((int) mix(y0, y1, t), target.height() - 1);
      target.set(Math.max(x, 0), Math.max(y, 0), LINE);
    }
  }
}
