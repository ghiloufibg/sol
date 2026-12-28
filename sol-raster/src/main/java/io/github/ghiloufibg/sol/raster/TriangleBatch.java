package io.github.ghiloufibg.sol.raster;

import java.util.Arrays;

/**
 * Clips and projects a run of triangles, and sorts them into screen tiles. Each batch is filled by
 * one thread; tiles then read the batches in order, so the result does not depend on scheduling.
 */
final class TriangleBatch {

  static final int SUBPIXEL_BITS = 8;
  private static final int SUBPIXELS = 1 << SUBPIXEL_BITS;

  /** Screen coordinates stay within this many pixels, so that edge functions fit in integers. */
  private static final float GUARD_PIXELS = 16_000;

  private static final int NEAR = 16;
  private static final int END = -1;
  private static final int CLIP_STRIDE = 4 + Attributes.COUNT;
  private static final int CLIP_PLANES = 5;
  private static final int MAX_CORNERS = 3 + CLIP_PLANES;

  private RasterScene.Part part;
  private View view;
  private float guard;

  private int count;
  private int[] screen = new int[0];
  private float[] depths = new float[0];
  private float[] inverseW = new float[0];
  private int[] vertices = new int[0];
  private boolean[] backFacing = new boolean[0];

  private float[] clippedAttributes = new float[0];
  private int clippedCount;

  private int[] firstEntry = new int[0];
  private int[] lastEntry = new int[0];
  private int[] entryTriangle = new int[256];
  private int[] entryNext = new int[256];
  private int entryCount;

  private float[] polygon = new float[MAX_CORNERS * CLIP_STRIDE];
  private float[] clipped = new float[MAX_CORNERS * CLIP_STRIDE];

  void process(
      final RasterScene scene,
      final RasterScene.Part source,
      final int firstTriangle,
      final int endTriangle,
      final float[] clip,
      final View target) {
    reset(source, target);
    final int[] indices = scene.indices();
    for (int t = firstTriangle; t < endTriangle; t++) {
      final int a = indices[t * 3];
      final int b = indices[t * 3 + 1];
      final int c = indices[t * 3 + 2];
      final int outsideA = outcode(clip, a);
      final int outsideB = outcode(clip, b);
      final int outsideC = outcode(clip, c);
      if ((outsideA & outsideB & outsideC) != 0) {
        continue;
      }
      final int outsideAny = outsideA | outsideB | outsideC;
      if ((outsideAny & NEAR) != 0
          || outsideAny != 0
              && (beyondGuard(clip, a) || beyondGuard(clip, b) || beyondGuard(clip, c))) {
        clipAndAdd(clip, scene.attributes(), a, b, c);
      } else {
        add(clip, a * 4, a, clip, b * 4, b, clip, c * 4, c);
      }
    }
  }

  private void reset(final RasterScene.Part source, final View target) {
    part = source;
    view = target;
    guard = 2 * GUARD_PIXELS / Math.max(view.width(), view.height()) - 1;
    count = 0;
    clippedCount = 0;
    entryCount = 0;
    if (firstEntry.length < view.tileCount()) {
      firstEntry = new int[view.tileCount()];
      lastEntry = new int[view.tileCount()];
    }
    Arrays.fill(firstEntry, END);
  }

  private static int outcode(final float[] clip, final int vertex) {
    final int i = vertex * 4;
    return View.outcode(clip[i], clip[i + 1], clip[i + 2], clip[i + 3]);
  }

  private boolean beyondGuard(final float[] clip, final int vertex) {
    final float limit = guard * clip[vertex * 4 + 3];
    return Math.abs(clip[vertex * 4]) > limit || Math.abs(clip[vertex * 4 + 1]) > limit;
  }

  /**
   * Sutherland–Hodgman clipping in homogeneous coordinates, before dividing by w. The near plane
   * must come first: after it, w is positive and the other planes are meaningful. The side planes
   * are far outside the screen, so most triangles crossing its border need no clipping.
   */
  private void clipAndAdd(
      final float[] clip, final float[] attributes, final int a, final int b, final int c) {
    loadCorner(0, clip, attributes, a);
    loadCorner(1, clip, attributes, b);
    loadCorner(2, clip, attributes, c);
    int corners = 3;
    for (int plane = 0; plane < CLIP_PLANES && corners > 0; plane++) {
      corners = clipAgainst(plane, corners);
      final float[] swap = polygon;
      polygon = clipped;
      clipped = swap;
    }
    if (corners < 3) {
      return;
    }
    final int first = storeClippedVertices(corners);
    for (int i = 2; i < corners; i++) {
      // Vertices made by clipping are numbered with negative values.
      add(
          polygon,
          0,
          ~first,
          polygon,
          (i - 1) * CLIP_STRIDE,
          ~(first + i - 1),
          polygon,
          i * CLIP_STRIDE,
          ~(first + i));
    }
  }

  private void loadCorner(
      final int corner, final float[] clip, final float[] attributes, final int vertex) {
    final int offset = corner * CLIP_STRIDE;
    System.arraycopy(clip, vertex * 4, polygon, offset, 4);
    System.arraycopy(attributes, vertex * Attributes.COUNT, polygon, offset + 4, Attributes.COUNT);
  }

  private int clipAgainst(final int plane, final int corners) {
    int kept = 0;
    for (int i = 0; i < corners; i++) {
      final int current = i * CLIP_STRIDE;
      final int next = (i + 1) % corners * CLIP_STRIDE;
      final float dc = distance(plane, current);
      final float dn = distance(plane, next);
      if (dc >= 0) {
        System.arraycopy(polygon, current, clipped, kept++ * CLIP_STRIDE, CLIP_STRIDE);
      }
      if (dc >= 0 != dn >= 0) {
        // Always computed from the inside to the outside, so that two triangles sharing this edge
        // in opposite directions get exactly the same new vertex.
        final int inside = dc >= 0 ? current : next;
        final int outside = dc >= 0 ? next : current;
        final float t = Math.max(dc, dn) / Math.abs(dc - dn);
        final int target = kept++ * CLIP_STRIDE;
        for (int k = 0; k < CLIP_STRIDE; k++) {
          clipped[target + k] =
              polygon[inside + k] + t * (polygon[outside + k] - polygon[inside + k]);
        }
      }
    }
    return kept;
  }

  private float distance(final int plane, final int corner) {
    final float w = polygon[corner + 3];
    return switch (plane) {
      case 0 -> polygon[corner + 2] + w;
      case 1 -> guard * w + polygon[corner];
      case 2 -> guard * w - polygon[corner];
      case 3 -> guard * w + polygon[corner + 1];
      default -> guard * w - polygon[corner + 1];
    };
  }

  private int storeClippedVertices(final int corners) {
    final int first = clippedCount;
    clippedCount += corners;
    if (clippedAttributes.length < clippedCount * Attributes.COUNT) {
      clippedAttributes = Arrays.copyOf(clippedAttributes, clippedCount * Attributes.COUNT * 2);
    }
    for (int i = 0; i < corners; i++) {
      System.arraycopy(
          polygon,
          i * CLIP_STRIDE + 4,
          clippedAttributes,
          (first + i) * Attributes.COUNT,
          Attributes.COUNT);
    }
    return first;
  }

  private void add(
      final float[] clipA,
      final int a,
      final int vertexA,
      final float[] clipB,
      final int b,
      final int vertexB,
      final float[] clipC,
      final int c,
      final int vertexC) {
    final float ia = 1 / clipA[a + 3];
    final float ib = 1 / clipB[b + 3];
    final float ic = 1 / clipC[c + 3];
    final int xa = snapX(clipA[a] * ia);
    final int ya = snapY(clipA[a + 1] * ia);
    final int xb = snapX(clipB[b] * ib);
    final int yb = snapY(clipB[b + 1] * ib);
    final int xc = snapX(clipC[c] * ic);
    final int yc = snapY(clipC[c + 1] * ic);
    // Twice the area. The y axis points down on the screen, so front faces come out negative.
    final long area = (long) (xb - xa) * (yc - ya) - (long) (yb - ya) * (xc - xa);
    final boolean back = area > 0;
    if (area == 0 || back && !part.doubleSided()) {
      return;
    }
    final int minX = firstPixel(Math.min(xa, Math.min(xb, xc)));
    final int minY = firstPixel(Math.min(ya, Math.min(yb, yc)));
    final int maxX = Math.min(lastPixel(Math.max(xa, Math.max(xb, xc))), view.width() - 1);
    final int maxY = Math.min(lastPixel(Math.max(ya, Math.max(yb, yc))), view.height() - 1);
    if (minX > maxX || minY > maxY) {
      return;
    }
    ensureCapacity();
    final float da = depth(clipA[a + 2], ia);
    final float db = depth(clipB[b + 2], ib);
    final float dc = depth(clipC[c + 2], ic);
    // Stored so that the area is always positive.
    store(0, xa, ya, da, ia, vertexA);
    store(back ? 1 : 2, xb, yb, db, ib, vertexB);
    store(back ? 2 : 1, xc, yc, dc, ic, vertexC);
    backFacing[count] = back;
    bin(count, minX / View.TILE, minY / View.TILE, maxX / View.TILE, maxY / View.TILE);
    count++;
  }

  private int snapX(final float x) {
    return (int) Math.floor((x * 0.5 + 0.5) * view.width() * SUBPIXELS + 0.5);
  }

  private int snapY(final float y) {
    return (int) Math.floor((0.5 - y * 0.5) * view.height() * SUBPIXELS + 0.5);
  }

  /** First pixel whose centre is at or after a coordinate, within the screen. */
  private static int firstPixel(final int coordinate) {
    return Math.max(coordinate + SUBPIXELS / 2 - 1 >> SUBPIXEL_BITS, 0);
  }

  /** Last pixel whose centre is at or before a coordinate. */
  private static int lastPixel(final int coordinate) {
    return coordinate - SUBPIXELS / 2 >> SUBPIXEL_BITS;
  }

  private float depth(final float z, final float inverse) {
    return view.perspective() ? inverse : (1 - z * inverse) * 0.5f;
  }

  private void store(
      final int corner, final int x, final int y, final float depth, final float iw, final int v) {
    screen[count * 6 + corner * 2] = x;
    screen[count * 6 + corner * 2 + 1] = y;
    depths[count * 3 + corner] = depth;
    inverseW[count * 3 + corner] = iw;
    vertices[count * 3 + corner] = v;
  }

  private void ensureCapacity() {
    if (count == backFacing.length) {
      final int capacity = Math.max(count * 2, 256);
      screen = Arrays.copyOf(screen, capacity * 6);
      depths = Arrays.copyOf(depths, capacity * 3);
      inverseW = Arrays.copyOf(inverseW, capacity * 3);
      vertices = Arrays.copyOf(vertices, capacity * 3);
      backFacing = Arrays.copyOf(backFacing, capacity);
    }
  }

  private void bin(final int triangle, final int x0, final int y0, final int x1, final int y1) {
    for (int y = y0; y <= y1; y++) {
      for (int x = x0; x <= x1; x++) {
        final int tile = y * view.tilesX() + x;
        if (entryCount == entryTriangle.length) {
          entryTriangle = Arrays.copyOf(entryTriangle, entryCount * 2);
          entryNext = Arrays.copyOf(entryNext, entryCount * 2);
        }
        entryTriangle[entryCount] = triangle;
        entryNext[entryCount] = END;
        if (firstEntry[tile] == END) {
          firstEntry[tile] = entryCount;
        } else {
          entryNext[lastEntry[tile]] = entryCount;
        }
        lastEntry[tile] = entryCount++;
      }
    }
  }

  RasterScene.Part part() {
    return part;
  }

  /** First entry of a tile, or a negative value. */
  int firstEntry(final int tile) {
    return firstEntry[tile];
  }

  int nextEntry(final int entry) {
    return entryNext[entry];
  }

  int triangleOf(final int entry) {
    return entryTriangle[entry];
  }

  /** Fixed-point x and y of three corners, 6 values per triangle. */
  int[] screen() {
    return screen;
  }

  float[] depths() {
    return depths;
  }

  float[] inverseW() {
    return inverseW;
  }

  boolean isBackFacing(final int triangle) {
    return backFacing[triangle];
  }

  void copyAttributes(
      final RasterScene scene,
      final int triangle,
      final int corner,
      final float[] target,
      final int offset) {
    final int vertex = vertices[triangle * 3 + corner];
    final float[] source = vertex < 0 ? clippedAttributes : scene.attributes();
    final int index = vertex < 0 ? ~vertex : vertex;
    System.arraycopy(source, index * Attributes.COUNT, target, offset, Attributes.COUNT);
  }
}
