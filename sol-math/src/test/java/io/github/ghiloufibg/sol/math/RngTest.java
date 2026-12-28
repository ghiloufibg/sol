package io.github.ghiloufibg.sol.math;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class RngTest {

  private static final int COUNT = 200_000;

  private final Rng rng = new Rng();

  @Test
  void the_same_seed_gives_the_same_sequence() {
    rng.seed(1, 2, 3);
    final float first = rng.nextFloat();
    final float second = rng.nextFloat();
    rng.seed(1, 2, 3);
    assertThat(rng.nextFloat()).isEqualTo(first).isNotEqualTo(second);
    assertThat(rng.nextFloat()).isEqualTo(second);
    rng.seed(1, 3, 2);
    assertThat(rng.nextFloat()).isNotEqualTo(first);
  }

  @Test
  void numbers_are_uniform_and_neighbouring_sequences_are_independent() {
    double sum = 0;
    double squares = 0;
    double products = 0;
    for (int i = 0; i < COUNT; i++) {
      rng.seed(0, i, 0);
      final float a = rng.nextFloat();
      rng.seed(0, i, 1);
      final float b = rng.nextFloat();
      assertThat(a >= 0 && a < 1).isTrue();
      sum += a;
      squares += a * a;
      products += a * b;
    }
    assertThat(sum / COUNT).isCloseTo(0.5, within(3e-3));
    assertThat(squares / COUNT).isCloseTo(1.0 / 3, within(3e-3));
    assertThat(products / COUNT).isCloseTo(0.25, within(3e-3));
  }
}
