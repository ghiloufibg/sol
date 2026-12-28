package io.github.ghiloufibg.sol.viewer;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.SceneNode;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProgressiveTracerTest {

  @Test
  void samples_accumulate_until_the_camera_moves_or_the_size_changes() {
    final Scene sky =
        new Scene(new SceneNode.Group("sky", Mat4.IDENTITY, List.of()), Vec3.ONE, Vec3.ZERO);
    final Camera camera = Camera.lookAt(Vec3.ZERO, Vec3.UNIT_X, 1);
    final Camera moved = Camera.lookAt(Vec3.UNIT_Y, Vec3.UNIT_X, 1);
    final PackedImage image = new PackedImage(8, 4);
    try (WorkerPool pool = new WorkerPool(1)) {
      final ProgressiveTracer tracer = new ProgressiveTracer(pool, sky, 1);
      tracer.render(camera, image);
      tracer.render(camera, image);
      assertThat(tracer.samples()).isEqualTo(2);
      assertThat(image.pixels()).containsOnly(0xFFFFFFFF);
      tracer.render(moved, image);
      assertThat(tracer.samples()).isEqualTo(1);
      tracer.render(moved, image);
      tracer.render(moved, new PackedImage(5, 5));
      assertThat(tracer.samples()).isEqualTo(1);
    }
  }
}
