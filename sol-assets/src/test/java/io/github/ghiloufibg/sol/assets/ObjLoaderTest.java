package io.github.ghiloufibg.sol.assets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.math.Vec2;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.SceneNode;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ObjLoaderTest {

  private static final String SQUARE = "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\n";

  @Test
  void polygons_become_triangles_with_flat_normals() {
    final Mesh mesh = onlyMesh(SQUARE + "f 1 2 3 4\n");
    assertThat(mesh.triangleCount()).isEqualTo(2);
    assertThat(mesh.normal(0)).isEqualTo(Vec3.UNIT_Z);
  }

  @Test
  void every_face_syntax_and_negative_indices_are_read() {
    final Mesh mesh =
        onlyMesh(
            SQUARE
                + "vt 0 0\nvt 1 0.25\nvn 0 1 0\n"
                + "f 1/1/1 2/2/1 3/1/1\nf 1//1 2//1 3//1 \\\n 4//1\nf -4/-1 -3 -2\n");
    assertThat(mesh.triangleCount()).isEqualTo(4);
    assertThat(mesh.normal(0)).isEqualTo(Vec3.UNIT_Y);
    assertThat(mesh.uv(1)).isEqualTo(new Vec2(1, 0.75f));
  }

  @Test
  void smoothing_groups_average_normals() {
    final String roof = "v 0 0 1\nv 0 0 -1\nv 1 -1 0\nv -1 -1 0\ns 1\nf 1 3 2\nf 1 2 4\n";
    final Mesh mesh = onlyMesh(roof);
    assertThat(mesh.vertexCount()).isEqualTo(4);
    assertThat(mesh.normal(0)).isEqualTo(Vec3.UNIT_Y);
  }

  @Test
  void materials_are_mapped_to_physical_ones() {
    final String mtl =
        """
        newmtl matte
        Kd 0.1 0.2 0.3
        newmtl lamp
        Ke 5
        newmtl window
        illum 7
        Ni 1.4
        newmtl steel plate
        Kd 0.9 0.9 0.9
        Pm 1
        Pr 0.2
        """;
    final String obj =
        "mtllib m.mtl\n"
            + SQUARE
            + "usemtl matte\nf 1 2 3\nusemtl lamp\nf 1 2 3\nusemtl window\nf 1 2 3\n"
            + "usemtl steel plate\nf 1 2 3\n";
    final List<Material> materials =
        load(Map.of("a.obj", obj, "m.mtl", mtl)).children().stream()
            .map(node -> ((SceneNode.Geometry) node).material())
            .toList();
    assertThat(materials)
        .containsExactly(
            Material.Diffuse.of(new Vec3(0.1f, 0.2f, 0.3f)),
            new Material.Emissive(Vec3.splat(5)),
            new Material.Glass(1.4f),
            Material.Metal.of(Vec3.splat(0.9f), 0.2f));
  }

  @Test
  void faces_without_material_use_the_default_one() {
    final SceneNode.Geometry node =
        (SceneNode.Geometry) load(Map.of("a.obj", SQUARE + "f 1 2 3")).children().getFirst();
    assertThat(node.material()).isEqualTo(Material.DEFAULT);
  }

  @Test
  void degenerate_and_non_finite_faces_are_kept_for_the_renderers_to_skip() {
    final Mesh mesh = onlyMesh("v 0 0 0\nv 1 0 0\nv NaN 0 0\nf 1 1 2\nf 1 2 3\n");
    assertThat(mesh.triangleCount()).isEqualTo(2);
    assertThat(mesh.normal(0)).isEqualTo(Vec3.ZERO);
  }

  @Test
  void errors_name_the_file_and_the_line() {
    assertFails(SQUARE + "f 1 2 9\n", "a.obj:5: position 9 does not exist (4 defined)");
    assertFails(SQUARE + "f 1 2 0\n", "a.obj:5: position 0 does not exist");
    assertFails(SQUARE + "f 1 2 -5\n", "a.obj:5: position -5 does not exist");
    assertFails(SQUARE + "f 1 2\n", "a.obj:5: a face needs at least 3 vertices");
    assertFails(SQUARE + "f 1/2/3/4 2 3\n", "a.obj:5: invalid face vertex");
    assertFails("v 0 zero 0\n", "a.obj:1: 'zero' is not a number");
    assertFails("v 0 0\n", "a.obj:1: 'v' needs at least 3 values");
    assertFails("# comment\n\nusemtl gold\n", "a.obj:3: unknown material 'gold'");
    assertFails("mtllib absent.mtl\n", "absent.mtl");
  }

  @Test
  void broken_material_files_are_reported() {
    final String obj = "mtllib m.mtl\n";
    assertThatThrownBy(() -> load(Map.of("a.obj", obj, "m.mtl", "Kd 1 1 1\n")))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("m.mtl:1");
    assertThatThrownBy(() -> load(Map.of("a.obj", obj, "m.mtl", "newmtl a\nmap_Kd missing.png\n")))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("missing.png");
  }

  private static void assertFails(final String content, final String message) {
    assertThatThrownBy(() -> load(Map.of("a.obj", content)))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining(message);
  }

  private static Mesh onlyMesh(final String content) {
    final List<SceneNode> nodes = load(Map.of("a.obj", content)).children();
    assertThat(nodes).hasSize(1);
    return ((SceneNode.Geometry) nodes.getFirst()).mesh();
  }

  private static SceneNode.Group load(final Map<String, String> files) {
    final AssetSource source =
        name -> {
          if (!files.containsKey(name)) {
            throw new SolAssetException("File not found: " + name);
          }
          return files.get(name).getBytes(StandardCharsets.UTF_8);
        };
    return (SceneNode.Group) ObjLoader.load(source, "a.obj");
  }
}
