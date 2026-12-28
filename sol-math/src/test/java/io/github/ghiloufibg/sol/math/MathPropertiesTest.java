package io.github.ghiloufibg.sol.math;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.Random;
import org.junit.jupiter.api.Test;

class MathPropertiesTest {

  private static final int ROUNDS = 2_000;

  private final Random random = new Random(42);

  @Test
  void a_matrix_times_its_inverse_is_the_identity() {
    for (int i = 0; i < ROUNDS; i++) {
      final Mat4 matrix = randomTransform();
      final Mat4 product = matrix.multiply(matrix.inverse());
      for (int row = 0; row < 4; row++) {
        for (int column = 0; column < 4; column++) {
          assertThat(product.get(row, column)).isCloseTo(row == column ? 1 : 0, within(2e-4f));
        }
      }
    }
  }

  @Test
  void singular_and_non_finite_matrices_have_no_inverse() {
    assertThatThrownBy(() -> Mat4.scaling(new Vec3(1, 0, 1)).inverse())
        .isInstanceOf(ArithmeticException.class);
    assertThatThrownBy(() -> Mat4.scaling(new Vec3(1, Float.NaN, 1)).inverse())
        .isInstanceOf(ArithmeticException.class);
    assertThatThrownBy(() -> Mat4.scaling(new Vec3(1, Float.POSITIVE_INFINITY, 1)).inverse())
        .isInstanceOf(ArithmeticException.class);
  }

  @Test
  void tiny_but_regular_matrices_can_be_inverted() {
    final Mat4 inverse = Mat4.scaling(Vec3.splat(1e-6f)).inverse();
    assertThat(inverse.get(0, 0)).isCloseTo(1e6f, within(1f));
  }

  @Test
  void rotations_preserve_length_and_angles() {
    for (int i = 0; i < ROUNDS; i++) {
      final Quaternion rotation = randomRotation();
      final Vec3 a = randomVector(10);
      final Vec3 b = randomVector(10);
      assertThat(rotation.rotate(a).length()).isCloseTo(a.length(), within(1e-4f));
      assertThat(rotation.rotate(a).dot(rotation.rotate(b))).isCloseTo(a.dot(b), within(1e-3f));
    }
  }

  @Test
  void rotations_follow_the_right_hand_rule() {
    final Quaternion quarter = Quaternion.rotation(Vec3.UNIT_Y, FastMath.PI / 2);
    assertClose(quarter.rotate(Vec3.UNIT_Z), Vec3.UNIT_X, 1e-6f);
    assertClose(quarter.conjugate().rotate(Vec3.UNIT_X), Vec3.UNIT_Z, 1e-6f);
  }

  @Test
  void quaternion_and_matrix_products_agree() {
    for (int i = 0; i < ROUNDS; i++) {
      final Quaternion a = randomRotation();
      final Quaternion b = randomRotation();
      final Vec3 v = randomVector(1);
      final Vec3 expected = Mat4.rotation(a).multiply(Mat4.rotation(b)).transformDirection(v);
      assertClose(a.multiply(b).rotate(v), expected, 1e-5f);
    }
  }

  @Test
  void a_rotation_can_be_recovered_from_its_matrix() {
    for (int i = 0; i < ROUNDS; i++) {
      final Quaternion rotation = randomRotation();
      final Mat4 matrix = Mat4.rotation(rotation).multiply(Mat4.scaling(Vec3.splat(3)));
      final Vec3 v = randomVector(1);
      assertClose(Quaternion.fromMatrix(matrix).rotate(v), rotation.rotate(v), 1e-5f);
    }
  }

  @Test
  void a_rotation_without_axis_is_rejected() {
    assertThatThrownBy(() -> Quaternion.rotation(Vec3.ZERO, 1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new Quaternion(0, 0, 0, 0).normalize())
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void normal_matrix_keeps_normals_perpendicular_and_outward() {
    for (int i = 0; i < ROUNDS; i++) {
      final Mat4 matrix = randomTransform();
      final Vec3 tangent = randomVector(1).normalize();
      final Vec3 normal = tangent.cross(randomVector(1)).normalize();
      final Vec3 newNormal = matrix.normalMatrix().transformDirection(normal).normalize();
      final Vec3 newTangent = matrix.transformDirection(tangent).normalize();
      assertThat(newNormal.dot(newTangent)).isCloseTo(0, within(1e-4f));
      assertThat(newNormal.dot(matrix.transformDirection(normal))).isPositive();
    }
  }

  @Test
  void perspective_maps_near_and_far_planes_to_the_clip_range() {
    final Mat4 projection = Mat4.perspective(1, 1.5f, 0.5f, 100);
    assertThat(projection.project(new Vec3(0, 0, -0.5f)).z()).isCloseTo(-1, within(1e-5f));
    assertThat(projection.project(new Vec3(0, 0, -100)).z()).isCloseTo(1, within(1e-5f));
    assertThatThrownBy(() -> Mat4.perspective(1, 1, 0, 10))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void degenerate_vectors_normalize_to_zero() {
    assertThat(Vec3.ZERO.normalize()).isEqualTo(Vec3.ZERO);
    assertThat(new Vec3(Float.NaN, 1, 0).normalize()).isEqualTo(Vec3.ZERO);
    assertThat(new Vec3(1e30f, 0, 0).normalize()).isEqualTo(Vec3.UNIT_X);
    assertThat(new Vec3(1e-30f, 0, 0).normalize()).isEqualTo(Vec3.UNIT_X);
  }

  @Test
  void a_ray_aimed_at_a_box_hits_it_and_the_opposite_ray_misses() {
    for (int i = 0; i < ROUNDS; i++) {
      final Aabb box = Aabb.EMPTY.include(randomVector(1)).include(randomVector(1));
      final Vec3 origin = randomVector(1).normalize().scale(5);
      final Vec3 direction = box.center().subtract(origin);
      assertThat(box.intersects(new Ray(origin, direction), 100)).isTrue();
      assertThat(box.intersects(new Ray(origin, direction.negate()), 100)).isFalse();
      assertThat(box.intersects(new Ray(origin, direction), 0.1f)).isFalse();
    }
  }

  @Test
  void axis_parallel_rays_handle_flat_boxes() {
    final Aabb flat = new Aabb(new Vec3(-1, 0, -1), new Vec3(1, 0, 1));
    assertThat(flat.intersects(new Ray(new Vec3(0, 1, 0), new Vec3(0, -1, 0)), 10)).isTrue();
    assertThat(flat.intersects(new Ray(new Vec3(-2, 0, 0), Vec3.UNIT_X), 10)).isTrue();
    assertThat(flat.intersects(new Ray(new Vec3(-2, 1, 0), Vec3.UNIT_X), 10)).isFalse();
  }

  @Test
  void the_empty_box_is_neutral() {
    final Aabb box = new Aabb(Vec3.ZERO, Vec3.ONE);
    assertThat(Aabb.EMPTY.isEmpty()).isTrue();
    assertThat(Aabb.EMPTY.surfaceArea()).isZero();
    assertThat(Aabb.EMPTY.union(box)).isEqualTo(box);
    assertThat(Aabb.EMPTY.transform(Mat4.IDENTITY)).isEqualTo(Aabb.EMPTY);
    assertThat(box.surfaceArea()).isEqualTo(6);
  }

  @Test
  void a_transformed_box_contains_its_transformed_points() {
    for (int i = 0; i < ROUNDS; i++) {
      final Mat4 matrix = randomTransform();
      final Vec3 inside = new Vec3(random.nextFloat(), random.nextFloat(), random.nextFloat());
      final Aabb box = new Aabb(Vec3.splat(-0.01f), Vec3.splat(1.01f)).transform(matrix);
      assertThat(box.contains(matrix.transformPoint(inside))).isTrue();
    }
  }

  @Test
  void fast_functions_stay_close_to_the_exact_ones() {
    for (int i = 0; i < 100_000; i++) {
      final float angle = (random.nextFloat() - 0.5f) * 100;
      assertThat(FastMath.sin(angle)).isCloseTo((float) Math.sin(angle), within(1e-6f));
      assertThat(FastMath.cos(angle)).isCloseTo((float) Math.cos(angle), within(1e-6f));
      final float base = random.nextFloat() * 2 + 1e-3f;
      final float exponent = random.nextFloat() * 64;
      final double expected = Math.pow(base, exponent);
      assertThat((double) FastMath.pow(base, exponent))
          .isCloseTo(expected, within(expected * 5e-5 + 1e-30));
    }
    assertThat(FastMath.pow(0, 5)).isZero();
    assertThat(FastMath.log2(8)).isEqualTo(3);
    assertThat(FastMath.exp2(-4)).isEqualTo(0.0625f);
  }

  private Mat4 randomTransform() {
    final Vec3 scale =
        new Vec3(
            0.2f + random.nextFloat() * 3,
            0.2f + random.nextFloat() * 3,
            random.nextBoolean() ? -1 : 1);
    return Mat4.transform(randomVector(5), randomRotation(), scale);
  }

  private Quaternion randomRotation() {
    return Quaternion.rotation(randomVector(1), random.nextFloat() * 10 - 5);
  }

  private Vec3 randomVector(final float extent) {
    return new Vec3(
        (random.nextFloat() * 2 - 1) * extent,
        (random.nextFloat() * 2 - 1) * extent,
        (random.nextFloat() * 2 - 1) * extent);
  }

  private static void assertClose(final Vec3 actual, final Vec3 expected, final float tolerance) {
    assertThat(actual.subtract(expected).length()).isLessThan(tolerance);
  }
}
