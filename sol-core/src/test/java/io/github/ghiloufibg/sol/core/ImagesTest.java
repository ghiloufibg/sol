package io.github.ghiloufibg.sol.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ImagesTest {

  @Test
  void every_srgb_value_survives_a_round_trip() {
    for (int i = 0; i < 256; i++) {
      assertThat(Srgb.encode(Srgb.decode(i))).isEqualTo(i);
    }
  }

  @Test
  void out_of_range_light_is_clamped() {
    assertThat(Srgb.pack(-1f, 5f, Float.NaN)).isEqualTo(0xFF00FF00);
    assertThat(Srgb.encode(Float.POSITIVE_INFINITY)).isEqualTo(255);
  }

  @Test
  void invalid_sizes_are_rejected() {
    assertThatThrownBy(() -> new LinearImage(0, 4)).isInstanceOf(SolImageException.class);
    assertThatThrownBy(() -> new PackedImage(1 << 20, 1 << 20))
        .isInstanceOf(SolImageException.class);
    assertThatThrownBy(() -> new LinearImage(2, 2, new float[11]))
        .isInstanceOf(SolImageException.class)
        .hasMessageContaining("Expected 12 values");
  }

  @Test
  void tone_mapping_keeps_black_and_never_exceeds_white() {
    final LinearImage source = new LinearImage(3, 1, new float[] {0, 0, 0, 1, 1, 1, 90, 90, 90});
    for (final ToneMapping mapping : ToneMapping.values()) {
      final PackedImage target = new PackedImage(3, 1);
      mapping.apply(source, 1f, target);
      assertThat(target.get(0, 0)).isEqualTo(0xFF000000);
      assertThat(target.get(2, 0) & 0xFF).isGreaterThanOrEqualTo(target.get(1, 0) & 0xFF);
    }
  }

  @Test
  void tone_mapping_rejects_mismatched_images() {
    assertThatThrownBy(
            () -> ToneMapping.CLAMP.apply(new LinearImage(2, 2), 1, new PackedImage(2, 3)))
        .isInstanceOf(SolImageException.class);
  }
}
