package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.math.Vec3;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class IntersectorTest {

  private static final float FAR = Float.MAX_VALUE;

  @Test
  void the_tree_finds_the_same_hits_as_a_plain_loop() {
    final Random random = new Random(1);
    for (final float scale : new float[] {1e-3f, 1, 1e4f}) {
      final float[] positions = new float[3 * 3 * 2000];
      for (int i = 0; i < positions.length; i += 9) {
        for (int axis = 0; axis < 3; axis++) {
          final float center = random.nextFloat() * scale;
          for (int vertex = 0; vertex < 3; vertex++) {
            positions[i + vertex * 3 + axis] = center + (random.nextFloat() - 0.5f) * 0.15f * scale;
          }
        }
      }
      final int hits = compare(Triangles.of(positions, sequence(6000)), random, 20_000, scale);
      assertThat(hits).isGreaterThan(5000);
    }
  }

  @Test
  void ties_are_resolved_the_same_way_on_a_regular_grid() {
    // Rays start on the vertices and follow the axes, edges and planes: everything touches.
    final Random random = new Random(2);
    final int n = 6;
    final float[] positions = new float[n * n * n * 27];
    int o = 0;
    for (int cell = 0; cell < n * n * n; cell++) {
      final int[] corner = {cell % n, cell / n % n, cell / n / n};
      for (int axis = 0; axis < 3; axis++) {
        for (int vertex = 0; vertex < 3; vertex++) {
          positions[o + axis] = corner[axis];
          positions[o + (axis + 1) % 3] = corner[(axis + 1) % 3] + (vertex == 1 ? 1 : 0);
          positions[o + (axis + 2) % 3] = corner[(axis + 2) % 3] + (vertex == 2 ? 1 : 0);
          o += 3;
        }
      }
    }
    final Triangles triangles = Triangles.of(positions, sequence(positions.length / 3));
    final Bvh tree = BvhBuilder.build(triangles);
    final Intersector loop = new BruteForce(triangles);
    final float[] halves = {0, 0.5f, 1};
    for (int i = 0; i < 50_000; i++) {
      final float[] ray = new float[6];
      for (int axis = 0; axis < 3; axis++) {
        ray[axis] = random.nextInt(-1, n + 1) + halves[random.nextInt(3)];
        ray[axis + 3] = random.nextInt(3) - 1;
      }
      assertSameHit(tree, loop, ray);
    }
  }

  @Test
  void identical_triangles_give_the_lowest_index() {
    final float[] positions = {0, 0, 0, 1, 0, 0, 0, 1, 0};
    final int[] indices = IntStream.range(0, 3 * 100).map(i -> i % 3).toArray();
    final Triangles triangles = Triangles.of(positions, indices);
    final Hit hit = new Hit();
    assertThat(find(BvhBuilder.build(triangles), hit, 0.2f, 0.2f, 1, 0, 0, -1)).isTrue();
    assertThat(hit.triangle).isZero();
    assertThat(hit.distance).isEqualTo(1);
    assertThat(hit.u).isCloseTo(0.2f, within(1e-6f));
  }

  @Test
  void nothing_is_hit_in_an_empty_scene() {
    final Intersector empty = BvhBuilder.build(Triangles.of(new float[0], new int[0]));
    final Hit hit = new Hit();
    assertThat(find(empty, hit, 0, 0, 0, 0, 0, 1)).isFalse();
    assertThat(empty.isBlocked(0, 0, 0, 0, 0, 1, FAR, hit)).isFalse();
  }

  @Test
  void unusable_triangles_are_ignored() {
    final float nan = Float.NaN;
    final float infinity = Float.POSITIVE_INFINITY;
    final float[] positions = {
      0, 0, 0, 1, 0, 0, 0, 1, 0, // usable
      0, 0, 0, 1, 1, 1, 2, 2, 2, // no area
      5, 5, 5, 5, 5, 5, 5, 5, 5, // a point
      nan, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 0, infinity, 0, 0, 0, 1, 0,
    };
    final Triangles triangles = Triangles.of(positions, sequence(15));
    final Random random = new Random(3);
    compare(triangles, random, 5000, 1);
    final Hit hit = new Hit();
    assertThat(find(BvhBuilder.build(triangles), hit, 0.1f, 0.1f, 1, 0, 0, -1)).isTrue();
    assertThat(hit.triangle).isZero();
    assertThat(find(BvhBuilder.build(triangles), hit, 5, 5, 6, 0, 0, -1)).isFalse();
  }

  @Test
  void a_badly_balanced_scene_does_not_overflow_the_stack() {
    // Each triangle is twice as far as the previous one, which pushes splits to one side.
    final int count = 120;
    final float[] positions = new float[count * 9];
    for (int i = 0; i < count; i++) {
      final float x = (float) Math.scalb(1.0, i - 60);
      final float[] triangle = {x, -1, -1, x, 1, -1, x, 0, 1};
      System.arraycopy(triangle, 0, positions, i * 9, 9);
    }
    final Triangles triangles = Triangles.of(positions, sequence(count * 3));
    final Bvh tree = BvhBuilder.build(triangles);
    final Intersector loop = new BruteForce(triangles);
    for (int i = 0; i < count; i++) {
      final float x = (float) Math.scalb(1.5, i - 60);
      assertSameHit(tree, loop, new float[] {x, 0, 0, 1, 0, 0});
      assertSameHit(tree, loop, new float[] {x, 0, 0, -1, 0, 0});
    }
  }

  @Test
  void rays_leaving_a_surface_do_not_hit_it_again() {
    final Random random = new Random(4);
    final Hit hit = new Hit();
    for (int i = 0; i < 20_000; i++) {
      final float size = (float) Math.pow(10, random.nextDouble(-2, 3));
      final Vec3 center = vector(random).scale(size * random.nextInt(1, 30));
      final Vec3 a = center.add(vector(random).scale(size));
      final Vec3 b = center.add(vector(random).scale(size));
      final Vec3 c = center.add(vector(random).scale(size));
      final Vec3 normal = b.subtract(a).cross(c.subtract(a)).normalize();
      final float u = random.nextFloat() * 0.5f;
      final float v = random.nextFloat() * 0.5f;
      final Vec3 point = a.scale(1 - u - v).add(b.scale(u)).add(c.scale(v));
      Vec3 direction = vector(random).normalize();
      final float side = Math.signum(direction.dot(normal));
      if (Math.abs(direction.dot(normal)) < 1e-3f) {
        direction = normal.scale(side == 0 ? 1 : side);
      }
      final Vec3 n = normal.scale(Math.signum(direction.dot(normal)));
      final float[] positions = {a.x(), a.y(), a.z(), b.x(), b.y(), b.z(), c.x(), c.y(), c.z()};
      final Intersector surface = new BruteForce(Triangles.of(positions, sequence(3)));
      assertThat(
              find(
                  surface,
                  hit,
                  RayOffset.move(point.x(), n.x()),
                  RayOffset.move(point.y(), n.y()),
                  RayOffset.move(point.z(), n.z()),
                  direction.x(),
                  direction.y(),
                  direction.z()))
          .isFalse();
    }
  }

  private static Vec3 vector(final Random random) {
    return new Vec3(
        random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1);
  }

  private static int[] sequence(final int count) {
    return IntStream.range(0, count).toArray();
  }

  private static int compare(
      final Triangles triangles, final Random random, final int rays, final float scale) {
    final Bvh tree = BvhBuilder.build(triangles);
    final Intersector loop = new BruteForce(triangles);
    int hits = 0;
    for (int i = 0; i < rays; i++) {
      final Vec3 origin = vector(random).scale(2 * scale);
      final Vec3 direction = vector(random).scale(scale).subtract(origin);
      hits +=
          assertSameHit(
                  tree,
                  loop,
                  new float[] {
                    origin.x(), origin.y(), origin.z(), direction.x(), direction.y(), direction.z()
                  })
              ? 1
              : 0;
    }
    return hits;
  }

  private static boolean assertSameHit(final Bvh tree, final Intersector loop, final float[] ray) {
    assertSameHit((Intersector) new WideBvh(tree), loop, ray);
    return assertSameHit((Intersector) tree, loop, ray);
  }

  private static boolean assertSameHit(
      final Intersector tree, final Intersector loop, final float[] ray) {
    final Hit expected = new Hit();
    final Hit actual = new Hit();
    final boolean found = find(loop, expected, ray[0], ray[1], ray[2], ray[3], ray[4], ray[5]);
    find(tree, actual, ray[0], ray[1], ray[2], ray[3], ray[4], ray[5]);
    assertThat(actual.triangle).as("hit of ray %s", ray).isEqualTo(expected.triangle);
    assertThat(actual.distance).isEqualTo(expected.distance);
    if (found) {
      assertThat(actual.u).isEqualTo(expected.u);
      assertThat(actual.v).isEqualTo(expected.v);
      final float t = expected.distance;
      final Hit hit = new Hit();
      assertThat(tree.isBlocked(ray[0], ray[1], ray[2], ray[3], ray[4], ray[5], t, hit)).isFalse();
      assertThat(
              tree.isBlocked(ray[0], ray[1], ray[2], ray[3], ray[4], ray[5], Math.nextUp(t), hit))
          .isTrue();
    }
    return found;
  }

  private static boolean find(
      final Intersector intersector,
      final Hit hit,
      final float ox,
      final float oy,
      final float oz,
      final float dx,
      final float dy,
      final float dz) {
    return intersector.findClosest(ox, oy, oz, dx, dy, dz, FAR, hit);
  }
}
