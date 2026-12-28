package io.github.ghiloufibg.sol.scene;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.FastMath;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Quaternion;
import io.github.ghiloufibg.sol.math.Vec3;
import java.util.List;
import org.junit.jupiter.api.Test;

class SceneTest {

  private static final float[] NONE = {};

  @Test
  void nested_transforms_are_combined() {
    final SceneNode box =
        new SceneNode.Geometry("box", Shapes.box(Vec3.ONE), Material.DEFAULT, false);
    final SceneNode lamp =
        new SceneNode.LightSource("lamp", new Light.Point(Vec3.UNIT_X, Vec3.ONE));
    final SceneNode inner =
        new SceneNode.Group("inner", Mat4.translation(Vec3.UNIT_X), List.of(box, lamp));
    final SceneNode outer =
        new SceneNode.Group("outer", Mat4.scaling(Vec3.splat(2)), List.of(inner));
    final Scene scene = new Scene(outer, Vec3.ZERO, Vec3.ZERO);

    assertThat(scene.instances().getFirst().name()).isEqualTo("/outer/inner/box");
    assertThat(scene.bounds()).isEqualTo(new Aabb(new Vec3(1, -1, -1), new Vec3(3, 1, 1)));
    assertThat(scene.lights()).containsExactly(new Light.Point(new Vec3(4, 0, 0), Vec3.ONE));
    assertThat(scene.triangleCount()).isEqualTo(12);
  }

  @Test
  void a_moved_camera_keeps_its_orientation() {
    final SceneNode node =
        new SceneNode.Viewpoint("eye", Camera.lookAt(new Vec3(0, 0, 5), Vec3.ZERO, 1));
    final Mat4 turn = Mat4.rotation(Quaternion.rotation(Vec3.UNIT_Y, FastMath.PI / 2));
    final Camera camera =
        new Scene(new SceneNode.Group("turn", turn, List.of(node)), Vec3.ZERO, Vec3.ZERO)
            .cameras()
            .getFirst();
    assertThat(camera.position().subtract(new Vec3(5, 0, 0)).length()).isLessThan(1e-5f);
    assertThat(camera.forward().subtract(new Vec3(-1, 0, 0)).length()).isLessThan(1e-5f);
  }

  @Test
  void the_view_matrix_puts_the_target_on_the_view_axis() {
    final Vec3 target = new Vec3(1, 2, 3);
    for (final Vec3 eye :
        List.of(new Vec3(4, 5, -6), new Vec3(1, 9, 3), new Vec3(1, -9, 3), new Vec3(1, 2, 9))) {
      final Camera camera = Camera.lookAt(eye, target, 1);
      final Vec3 seen = camera.view().transformPoint(target);
      assertThat(seen.x()).isCloseTo(0, within(1e-5f));
      assertThat(seen.y()).isCloseTo(0, within(1e-5f));
      assertThat(seen.z()).isCloseTo(-target.subtract(eye).length(), within(1e-5f));
    }
  }

  @Test
  void invalid_cameras_are_rejected() {
    assertThatThrownBy(() -> Camera.lookAt(Vec3.ONE, Vec3.ONE, 1))
        .isInstanceOf(SolSceneException.class);
    assertThatThrownBy(() -> Camera.pinhole(Vec3.ZERO, Quaternion.IDENTITY, 4))
        .isInstanceOf(SolSceneException.class);
    assertThatThrownBy(() -> Camera.pinhole(new Vec3(Float.NaN, 0, 0), Quaternion.IDENTITY, 1))
        .isInstanceOf(SolSceneException.class);
  }

  @Test
  void inconsistent_meshes_are_rejected() {
    final float[] triangle = new float[9];
    assertThatThrownBy(() -> new Mesh(triangle, triangle, NONE, NONE, new int[] {0, 1, 3}))
        .isInstanceOf(SolSceneException.class)
        .hasMessageContaining("Vertex 3");
    assertThatThrownBy(() -> new Mesh(triangle, new float[6], NONE, NONE, new int[] {0, 1, 2}))
        .isInstanceOf(SolSceneException.class);
    assertThatThrownBy(() -> new Mesh(triangle, triangle, NONE, NONE, new int[] {0, 1}))
        .isInstanceOf(SolSceneException.class);
  }

  @Test
  void bounds_ignore_non_finite_and_unused_vertices() {
    final float[] positions = {0, 0, 0, 1, 1, 1, Float.NaN, 0, 0, 50, 50, 50};
    final Mesh mesh = new Mesh(positions, new float[12], NONE, NONE, new int[] {0, 1, 2});
    assertThat(mesh.bounds()).isEqualTo(new Aabb(Vec3.ZERO, Vec3.ONE));
  }

  @Test
  void shapes_face_outwards_and_have_consistent_tangents() {
    for (final Mesh mesh :
        List.of(
            Shapes.box(new Vec3(1, 2, 3)),
            Shapes.sphere(2, 16, 8),
            Shapes.faceted(Shapes.sphere(1, 8, 6)))) {
      for (int i = 0; i < mesh.indices().length; i += 3) {
        final Vec3 a = mesh.position(mesh.indices()[i]);
        final Vec3 b = mesh.position(mesh.indices()[i + 1]);
        final Vec3 c = mesh.position(mesh.indices()[i + 2]);
        final Vec3 normal = b.subtract(a).cross(c.subtract(a)).normalize();
        assertThat(normal.dot(a.add(b).add(c))).isPositive();
        assertThat(normal.dot(mesh.normal(mesh.indices()[i]))).isGreaterThan(0.8f);
      }
      for (int v = 0; v < mesh.vertexCount(); v++) {
        final Vec3 t =
            new Vec3(
                mesh.tangents()[v * 4], mesh.tangents()[v * 4 + 1], mesh.tangents()[v * 4 + 2]);
        assertThat(t.length()).isCloseTo(1, within(1e-4f));
        assertThat(t.dot(mesh.normal(v))).isCloseTo(0, within(1e-4f));
        assertThat(mesh.tangents()[v * 4 + 3]).isEqualTo(1);
      }
    }
  }

  @Test
  void wrapping_modes_repeat_clamp_and_mirror() {
    assertThat(Wrap.REPEAT.apply(-1, 4)).isEqualTo(3);
    assertThat(Wrap.CLAMP.apply(-1, 4)).isZero();
    assertThat(Wrap.CLAMP.apply(9, 4)).isEqualTo(3);
    assertThat(Wrap.MIRROR.apply(-1, 4)).isZero();
    assertThat(Wrap.MIRROR.apply(4, 4)).isEqualTo(3);
    assertThat(Wrap.MIRROR.apply(8, 4)).isZero();
  }
}
