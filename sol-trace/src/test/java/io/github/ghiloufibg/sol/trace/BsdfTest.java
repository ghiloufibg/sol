package io.github.ghiloufibg.sol.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.math.Rng;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import org.junit.jupiter.api.Test;

class BsdfTest {

  private static final float[] COSINES = {0.05f, 0.3f, 0.7f, 1};
  private static final int BINS_Z = 12;
  private static final int BINS_ANGLE = 16;

  private final Bsdf compensated = new Bsdf(true);
  private final Bsdf plain = new Bsdf(false);
  private final BsdfSample sample = new BsdfSample();
  private final Rng rng = new Rng();

  @Test
  void a_matte_density_integrates_to_one() {
    final SurfacePoint point = point(Material.Diffuse.of(Vec3.ONE), 0.5f);
    assertThat(total(densities(point, 64))).isCloseTo(1, within(1e-3));
  }

  @Test
  void a_metal_density_integrates_to_the_share_of_directions_above_the_surface() {
    // The other facets send light into the surface: those directions are refused.
    for (final float roughness : new float[] {0.35f, 0.6f, 1}) {
      for (final float cosine : COSINES) {
        final SurfacePoint point = point(Material.Metal.of(Vec3.ONE, roughness), cosine);
        rng.seed(1, 0, 0);
        final int count = 100_000;
        int accepted = 0;
        for (int i = 0; i < count; i++) {
          accepted += plain.sample(point, rng, sample) ? 1 : 0;
        }
        assertThat(total(densities(point, 96)))
            .as("roughness %s, cosine %s", roughness, cosine)
            .isCloseTo((double) accepted / count, within(6e-3))
            .isLessThan(1.003);
      }
    }
  }

  @Test
  void sampled_directions_follow_their_density() {
    final Material[] materials = {
      Material.Diffuse.of(Vec3.ONE),
      Material.Metal.of(Vec3.ONE, 0.35f),
      Material.Metal.of(Vec3.ONE, 0.6f),
      Material.Metal.of(Vec3.ONE, 1)
    };
    for (final Material material : materials) {
      for (final float cosine : COSINES) {
        assertFollowsDensity(point(material, cosine), material + " at " + cosine);
      }
    }
  }

  /** Pearson's χ² test, over a grid of directions with equal solid angles. */
  private void assertFollowsDensity(final SurfacePoint point, final String description) {
    final int count = 200_000;
    final double[] expected = densities(point, 48);
    final int[] observed = new int[expected.length];
    rng.seed(2, 0, 0);
    for (int i = 0; i < count; i++) {
      if (plain.sample(point, rng, sample)) {
        final double angle = Math.atan2(sample.y, sample.x) / (2 * Math.PI) + 0.5;
        final int column = Math.min((int) (angle * BINS_ANGLE), BINS_ANGLE - 1);
        final int row = Math.min((int) (sample.z * BINS_Z), BINS_Z - 1);
        observed[row * BINS_ANGLE + column]++;
      }
    }
    double chi2 = 0;
    int degrees = 0;
    double rareExpected = 0;
    int rareObserved = 0;
    for (int i = 0; i < expected.length; i++) {
      final double e = expected[i] * count;
      if (e < 10) {
        rareExpected += e;
        rareObserved += observed[i];
      } else {
        chi2 += (observed[i] - e) * (observed[i] - e) / e;
        degrees++;
      }
    }
    if (rareExpected > 10) {
      chi2 += (rareObserved - rareExpected) * (rareObserved - rareExpected) / rareExpected;
      degrees++;
    }
    // χ² has an average of n and a variance of 2n: this is five standard deviations.
    assertThat(chi2).as(description).isLessThan(degrees + 5 * Math.sqrt(2.0 * degrees));
  }

  /** Integrates the density over each cell of the grid of directions. */
  private double[] densities(final SurfacePoint point, final int steps) {
    final double[] result = new double[BINS_Z * BINS_ANGLE];
    final double cell = 2 * Math.PI / (result.length * (double) steps * steps);
    for (int row = 0; row < BINS_Z * steps; row++) {
      final double z = (row + 0.5) / (BINS_Z * steps);
      final double radius = Math.sqrt(1 - z * z);
      for (int column = 0; column < BINS_ANGLE * steps; column++) {
        final double angle = ((column + 0.5) / (BINS_ANGLE * steps) - 0.5) * 2 * Math.PI;
        aim(radius * Math.cos(angle), radius * Math.sin(angle), z);
        if (plain.evaluate(point, sample)) {
          result[row / steps * BINS_ANGLE + column / steps] += sample.density * cell;
        }
      }
    }
    return result;
  }

  private void aim(final double x, final double y, final double z) {
    sample.x = (float) x;
    sample.y = (float) y;
    sample.z = (float) z;
  }

  private static double total(final double[] values) {
    double sum = 0;
    for (final double value : values) {
      sum += value;
    }
    return sum;
  }

  @Test
  void evaluating_a_sampled_direction_gives_its_weight() {
    final Material[] materials = {
      Material.Diffuse.of(new Vec3(0.2f, 0.5f, 0.9f)),
      Material.Metal.of(new Vec3(0.9f, 0.6f, 0.3f), 0.1f),
      Material.Metal.of(new Vec3(0.9f, 0.6f, 0.3f), 0.7f)
    };
    final BsdfSample again = new BsdfSample();
    for (final Material material : materials) {
      final SurfacePoint point = point(material, 0.6f);
      for (int i = 0; i < 1000; i++) {
        if (compensated.sample(point, rng, sample)) {
          again.x = sample.x;
          again.y = sample.y;
          again.z = sample.z;
          assertThat(compensated.evaluate(point, again)).isTrue();
          assertThat(again.density).isEqualTo(sample.density);
          assertThat(again.green / again.density)
              .isCloseTo(sample.green, within(sample.green * 1e-5f));
        }
      }
    }
  }

  @Test
  void white_metal_reflects_everything_at_any_roughness() {
    for (int step = 0; step <= 20; step++) {
      final float roughness = step / 20f;
      for (final float cosine : new float[] {0.02f, 0.05f, 0.1f, 0.3f, 0.6f, 1}) {
        final SurfacePoint point = point(Material.Metal.of(Vec3.ONE, roughness), cosine);
        assertThat(reflected(compensated, point))
            .as("roughness %s, cosine %s", roughness, cosine)
            .isCloseTo(1, within(0.01));
      }
    }
  }

  @Test
  void rough_metal_darkens_without_compensation() {
    final SurfacePoint point = point(Material.Metal.of(Vec3.ONE, 1), 0.3f);
    assertThat(reflected(plain, point)).isBetween(0.3, 0.7);
    final SurfacePoint smooth = point(Material.Metal.of(Vec3.ONE, 0.1f), 0.3f);
    assertThat(reflected(plain, smooth)).isCloseTo(1, within(0.01));
  }

  /** Average share of the light that is reflected when it arrives from everywhere. */
  private double reflected(final Bsdf bsdf, final SurfacePoint point) {
    final int count = 100_000;
    double sum = 0;
    rng.seed(3, 0, 0);
    for (int i = 0; i < count; i++) {
      sum += bsdf.sample(point, rng, sample) ? sample.green : 0;
    }
    return sum / count;
  }

  @Test
  void glass_follows_snell_and_fresnel() {
    final SurfacePoint facing = point(new Material.Glass(1.5f), 1);
    int reflections = 0;
    final int count = 100_000;
    for (int i = 0; i < count; i++) {
      assertThat(compensated.sample(facing, rng, sample)).isTrue();
      reflections += sample.transmitted ? 0 : 1;
    }
    assertThat((double) reflections / count).isCloseTo(0.04, within(2e-3));

    final SurfacePoint tilted = point(new Material.Glass(1.5f), 0.5f);
    do {
      compensated.sample(tilted, rng, sample);
    } while (!sample.transmitted);
    final double sine = Math.hypot(sample.x, sample.y);
    assertThat(sine).isCloseTo(Math.sqrt(0.75) / 1.5, within(1e-6));
    assertThat(sample.z).isNegative();
    assertThat(sample.green * sample.radianceScale).isCloseTo(1, within(1e-6f));
  }

  @Test
  void light_inside_glass_is_reflected_totally_beyond_the_critical_angle() {
    final SurfacePoint inside = point(new Material.Glass(1.5f), 0.7f);
    inside.front = false;
    for (int i = 0; i < 1000; i++) {
      assertThat(compensated.sample(inside, rng, sample)).isTrue();
      assertThat(sample.transmitted).isFalse();
      assertThat(sample.z).isEqualTo(0.7f);
    }
  }

  @Test
  void reflection_at_the_brewster_angle_is_half_of_one_polarization() {
    final float cosine = (float) Math.cos(Math.atan(1.5));
    final float refracted = (float) Math.sqrt(1 - (1 - cosine * cosine) / 2.25);
    assertThat(Bsdf.fresnel(cosine, refracted, 1 / 1.5f)).isCloseTo(0.0740f, within(1e-4f));
  }

  @Test
  void light_sampling_weights_add_up_to_one() {
    for (final float a : new float[] {1e-20f, 0.5f, 3, 1e25f}) {
      for (final float b : new float[] {1e-20f, 0.5f, 3, 1e25f}) {
        assertThat(DirectLight.weight(a, b) + DirectLight.weight(b, a)).isCloseTo(1, within(1e-6f));
      }
    }
  }

  private static SurfacePoint point(final Material material, final float cosine) {
    final SurfacePoint point = new SurfacePoint();
    point.material = SurfaceMaterial.of(material);
    point.front = true;
    final double sine = Math.sqrt(1 - (double) cosine * cosine);
    point.outX = (float) (sine * 0.8);
    point.outY = (float) (sine * 0.6);
    point.outZ = cosine;
    point.red = point.material.color().x();
    point.green = point.material.color().y();
    point.blue = point.material.color().z();
    return point;
  }
}
