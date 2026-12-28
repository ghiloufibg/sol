package io.github.ghiloufibg.sol.bench;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.raster.RasterScene;
import io.github.ghiloufibg.sol.raster.RasterSettings;
import io.github.ghiloufibg.sol.raster.Rasterizer;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class StandardScenesTest {

  @Test
  void both_scenes_fill_a_good_part_of_the_picture() {
    try (WorkerPool pool = new WorkerPool(2)) {
      for (final String name : new String[] {"spheres", "hall"}) {
        final PackedImage image = new PackedImage(160, 120);
        new Rasterizer(pool, RasterSettings.DEFAULT)
            .render(
                RasterScene.prepare(StandardScenes.byName(name)),
                StandardScenes.camera(name),
                image);
        assertThat(Arrays.stream(image.pixels()).distinct().count()).isGreaterThan(1000);
      }
    }
  }

  @Test
  void unknown_scenes_are_rejected() {
    assertThatThrownBy(() -> StandardScenes.byName("moon"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
