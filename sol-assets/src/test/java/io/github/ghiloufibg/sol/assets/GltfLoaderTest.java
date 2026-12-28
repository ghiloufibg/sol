package io.github.ghiloufibg.sol.assets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.Wrap;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GltfLoaderTest {

  /** Four corners of a unit square, then the indices 0 1 2 3 as bytes. */
  private static final byte[] SQUARE =
      ByteBuffer.allocate(52)
          .order(ByteOrder.LITTLE_ENDIAN)
          .putFloat(0)
          .putFloat(0)
          .putFloat(0)
          .putFloat(1)
          .putFloat(0)
          .putFloat(0)
          .putFloat(0)
          .putFloat(1)
          .putFloat(0)
          .putFloat(1)
          .putFloat(1)
          .putFloat(0)
          .put(new byte[] {0, 1, 2, 3})
          .array();

  private static final String DOCUMENT =
      """
      {
        "asset": {"version": "2.0"},
        "scene": 0,
        "scenes": [{"nodes": [0]}],
        "nodes": [{"name": "square", "mesh": 0}],
        "meshes": [{"primitives": [{"attributes": {"POSITION": 0}, "indices": 1, "mode": 5, "material": 0}]}],
        "materials": [{}],
        "accessors": [
          {"bufferView": 0, "componentType": 5126, "count": 4, "type": "VEC3"},
          {"bufferView": 1, "componentType": 5121, "count": 4, "type": "SCALAR"}
        ],
        "bufferViews": [
          {"buffer": 0, "byteLength": 48},
          {"buffer": 0, "byteOffset": 48, "byteLength": 4}
        ],
        "buffers": [{"byteLength": 52, "uri": "data:application/octet-stream;base64,@DATA"}]
      }
      """
          .replace("@DATA", Base64.getEncoder().encodeToString(SQUARE));

  @TempDir private Path directory;

  @Test
  void a_triangle_strip_is_read_with_flat_normals() throws IOException {
    final Mesh mesh = load(DOCUMENT).instances().getFirst().mesh();
    assertThat(mesh.triangleCount()).isEqualTo(2);
    for (int v = 0; v < mesh.vertexCount(); v++) {
      assertThat(mesh.normal(v).subtract(Vec3.UNIT_Z).length()).isZero();
    }
  }

  @Test
  void binary_files_and_external_buffers_give_the_same_mesh() throws IOException {
    final Mesh expected = load(DOCUMENT).instances().getFirst().mesh();
    final String withoutUri = DOCUMENT.replaceFirst(", \"uri\": \"[^\"]*\"", "");
    Files.write(directory.resolve("a.glb"), glb(withoutUri, SQUARE));
    assertThat(
            SceneLoader.load(directory.resolve("a.glb")).instances().getFirst().mesh().positions())
        .isEqualTo(expected.positions());

    Files.write(directory.resolve("my data+1.bin"), SQUARE);
    final String external = DOCUMENT.replaceFirst("data:[^\"]*", "my%20data+1.bin");
    assertThat(load(external).instances().getFirst().mesh().positions())
        .isEqualTo(expected.positions());
  }

  @Test
  void truncated_binary_files_are_reported() throws IOException {
    final byte[] complete = glb(DOCUMENT, SQUARE);
    for (final int length : new int[] {5, 14, 40, complete.length - 10}) {
      Files.write(directory.resolve("cut.glb"), Arrays.copyOf(complete, length));
      assertThatThrownBy(() -> SceneLoader.load(directory.resolve("cut.glb")))
          .isInstanceOf(SolAssetException.class)
          .hasMessageContaining("cut.glb");
    }
  }

  @Test
  void node_transforms_lights_and_cameras_are_read() throws IOException {
    final Scene scene =
        load(
            DOCUMENT
                .replace(
                    "{\"name\": \"square\", \"mesh\": 0}",
                    """
                    {"translation": [0, 2, 0], "scale": [2, 2, 2], "children": [1, 2, 3]},
                    {"name": "square", "mesh": 0},
                    {"rotation": [-0.70710678, 0, 0, 0.70710678],
                     "extensions": {"KHR_lights_punctual": {"light": 0}}},
                    {"camera": 0}
                    """)
                .replace(
                    "\"scene\": 0,",
                    """
                    "scene": 0,
                    "extensionsRequired": ["KHR_lights_punctual"],
                    "extensions": {"KHR_lights_punctual": {"lights": [
                      {"type": "directional", "intensity": 3, "color": [1, 0.5, 0]}]}},
                    "cameras": [{"type": "perspective",
                      "perspective": {"yfov": 0.8, "znear": 0.1}}],
                    """));
    final Instance instance = scene.instances().getFirst();
    assertThat(instance.bounds().max()).isEqualTo(new Vec3(2, 4, 0));
    assertThat(scene.cameras().getFirst().position()).isEqualTo(new Vec3(0, 2, 0));
    final Light.Directional light = (Light.Directional) scene.lights().getFirst();
    assertThat(light.irradiance()).isEqualTo(new Vec3(3, 1.5f, 0));
    assertThat(light.direction().subtract(new Vec3(0, -1, 0)).length()).isLessThan(1e-5f);
  }

  @Test
  void materials_are_mapped_to_physical_ones() throws IOException {
    assertThat(material("{}")).isInstanceOf(Material.Metal.class);
    assertThat(
            material(
                "{\"pbrMetallicRoughness\": {\"metallicFactor\": 0, \"baseColorFactor\": [1, 0, 0, 1]}}"))
        .isInstanceOfSatisfying(
            Material.Diffuse.class, m -> assertThat(m.albedo()).isEqualTo(Vec3.UNIT_X));
    assertThat(
            material(
                "{\"emissiveFactor\": [1, 1, 1], \"extensions\": {\"KHR_materials_emissive_strength\": {\"emissiveStrength\": 7}}}"))
        .isEqualTo(new Material.Emissive(Vec3.splat(7)));
    assertThat(
            material(
                "{\"extensions\": {\"KHR_materials_transmission\": {\"transmissionFactor\": 1}, \"KHR_materials_ior\": {\"ior\": 1.33}}}"))
        .isEqualTo(new Material.Glass(1.33f));
  }

  @Test
  void textures_are_read_with_their_wrapping() throws IOException {
    ImageFiles.writePng(
        new PackedImage(2, 2, new int[] {-1, -1, -1, -1}), directory.resolve("t.png"));
    final String document =
        DOCUMENT.replace(
            "\"materials\": [{}]",
            """
                "materials": [{"pbrMetallicRoughness": {"metallicFactor": 0, "baseColorTexture": {"index": 0}}}],
                "textures": [{"source": 0, "sampler": 0}],
                "samplers": [{"wrapS": 33071, "wrapT": 33648}],
                "images": [{"uri": "t.png"}]
                """);
    final Material.Diffuse material =
        (Material.Diffuse) load(document).instances().getFirst().material();
    assertThat(material.albedoMap().wrapS()).isEqualTo(Wrap.CLAMP);
    assertThat(material.albedoMap().wrapT()).isEqualTo(Wrap.MIRROR);

    Files.writeString(directory.resolve("t.png"), "not an image");
    assertFails(document, "images[0]");
    Files.delete(directory.resolve("t.png"));
    assertFails(document, "t.png");
  }

  @Test
  void sparse_accessors_replace_some_values() throws IOException {
    final String document =
        DOCUMENT.replace(
            "\"count\": 4, \"type\": \"VEC3\"",
            """
            "count": 4, "type": "VEC3", "sparse": {"count": 1,
              "indices": {"bufferView": 1, "byteOffset": 3, "componentType": 5121},
              "values": {"bufferView": 0, "byteOffset": 12}}
            """);
    // The last corner, at (1, 1, 0), is replaced by a copy of the second one.
    final Mesh mesh = load(document).instances().getFirst().mesh();
    for (int v = 0; v < mesh.vertexCount(); v++) {
      assertThat(mesh.position(v)).isNotEqualTo(new Vec3(1, 1, 0));
    }
  }

  @Test
  void invalid_references_and_ranges_are_reported() {
    assertFails(DOCUMENT.replace("\"indices\": 1", "\"indices\": 9"), "accessors 9 does not exist");
    assertFails(DOCUMENT.replace("\"nodes\": [0]", "\"nodes\": [-1]"), "nodes -1 does not exist");
    assertFails(
        DOCUMENT.replace("\"mesh\": 0", "\"mesh\": 0.5"), "nodes[0].mesh: expected an integer");
    assertFails(
        DOCUMENT.replace("\"count\": 4, \"type\": \"VEC3\"", "\"count\": 5, \"type\": \"VEC3\""),
        "needs 60 bytes");
    assertFails(
        DOCUMENT.replace("\"count\": 4, \"type\": \"VEC3\"", "\"count\": -4, \"type\": \"VEC3\""),
        "invalid count");
    assertFails(
        DOCUMENT.replace("\"byteLength\": 48", "\"byteLength\": 99"), "outside of its buffer");
    assertFails(
        DOCUMENT.replace("\"byteLength\": 52", "\"byteLength\": 90"), "expected 90 bytes, got 52");
    assertFails(DOCUMENT.replace("\"VEC3\"", "\"MAT4\""), "unsupported type MAT4");
    assertFails(
        DOCUMENT.replace("\"count\": 4, \"type\": \"VEC3\"", "\"count\": 3, \"type\": \"VEC3\""),
        "vertex 3 does not exist");
    assertFails(DOCUMENT.replace("\"mode\": 5", "\"mode\": 4"), "do not form triangles");
    assertFails(DOCUMENT.replace(";base64,", ";base64,*"), "invalid base64");
    assertFails(DOCUMENT.replace("5126", "1234"), "unknown component type");
    assertFails(DOCUMENT.replace("{\"POSITION\": 0}", "{}"), "no vertex positions");
    assertFails(
        DOCUMENT.replace("\"mesh\": 0", "\"mesh\": 0, \"rotation\": [0, 0, 0, 0]"),
        "invalid rotation");
  }

  @Test
  void cycles_between_nodes_are_reported() {
    assertFails(
        DOCUMENT.replace("\"mesh\": 0", "\"mesh\": 0, \"children\": [0]"), "is its own ancestor");
  }

  @Test
  void unsupported_features_are_refused_clearly() {
    assertFails(
        DOCUMENT.replace(
            "\"scene\": 0,", "\"extensionsRequired\": [\"KHR_draco_mesh_compression\"],"),
        "unsupported required extension KHR_draco_mesh_compression");
    assertFails(DOCUMENT.replace("\"2.0\"", "\"1.0\""), "unsupported glTF version");
    assertFails("{}", "asset: missing");
    assertFails("not json", "a.gltf:1:1");
    assertThatThrownBy(() -> SceneLoader.load(directory.resolve("a.fbx")))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("Unsupported scene format");
  }

  private Material material(final String json) throws IOException {
    return load(DOCUMENT.replace("\"materials\": [{}]", "\"materials\": [" + json + "]"))
        .instances()
        .getFirst()
        .material();
  }

  private void assertFails(final String document, final String message) {
    assertThatThrownBy(() -> load(document))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining(message);
  }

  private Scene load(final String document) throws IOException {
    Files.writeString(directory.resolve("a.gltf"), document);
    return SceneLoader.load(directory.resolve("a.gltf"));
  }

  private static byte[] glb(final String document, final byte[] binary) {
    final byte[] json = document.getBytes(StandardCharsets.UTF_8);
    final int padding = -json.length & 3;
    final int length = 12 + 8 + json.length + padding + 8 + binary.length;
    return ByteBuffer.allocate(length)
        .order(ByteOrder.LITTLE_ENDIAN)
        .putInt(0x46546C67)
        .putInt(2)
        .putInt(length)
        .putInt(json.length + padding)
        .putInt(0x4E4F534A)
        .put(json)
        .put("   ".substring(0, padding).getBytes(StandardCharsets.UTF_8))
        .putInt(binary.length)
        .putInt(0x004E4942)
        .put(binary)
        .array();
  }
}
