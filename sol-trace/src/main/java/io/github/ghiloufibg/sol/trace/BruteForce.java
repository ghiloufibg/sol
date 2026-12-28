package io.github.ghiloufibg.sol.trace;

/** Tests every triangle: slow, and the reference for {@link Bvh}. */
final class BruteForce implements Intersector {

  private final Triangles triangles;

  BruteForce(final Triangles triangles) {
    this.triangles = triangles;
  }

  @Override
  public boolean findClosest(
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz,
      final float limit,
      final Hit hit) {
    hit.reset(limit);
    for (int i = 0; i < triangles.count(); i++) {
      triangles.intersect(i, ox, oy, oz, dx, dy, dz, hit);
    }
    return hit.isFound();
  }

  @Override
  public boolean isBlocked(
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz,
      final float limit,
      final Hit scratch) {
    return findClosest(ox, oy, oz, dx, dy, dz, Math.nextDown(limit), scratch);
  }
}
