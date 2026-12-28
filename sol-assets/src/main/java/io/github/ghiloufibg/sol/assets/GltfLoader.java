package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Quaternion;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Camera;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.SceneNode;
import io.github.ghiloufibg.sol.scene.Shapes;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * glTF 2.0 assets, as {@code .gltf} or {@code .glb} files: geometry, node hierarchy, materials,
 * cameras and lights. Animations, skins and morph targets are ignored; an asset that requires an
 * unknown extension is refused.
 */
public final class GltfLoader {

  private static final System.Logger LOGGER = System.getLogger(GltfLoader.class.getName());
  private static final String LIGHTS = "KHR_lights_punctual";
  private static final int TRIANGLES = 4;
  private static final int TRIANGLE_STRIP = 5;
  private static final int TRIANGLE_FAN = 6;
  private static final float[] NONE = {};
  private static final float DEFAULT_FAR = 10_000;

  private final JsonNode root;
  private final GltfBuffers buffers;
  private final GltfMaterials materials;
  private final Map<Integer, List<SceneNode>> meshes = new HashMap<>();
  private final Set<Integer> ancestors = new HashSet<>();

  private GltfLoader(final AssetSource source, final GltfContainer container) {
    this.root = container.root();
    this.buffers = new GltfBuffers(source, container);
    this.materials = new GltfMaterials(root, buffers);
  }

  public static SceneNode load(final AssetSource source, final String file) {
    final GltfContainer container = GltfContainer.read(file, source.read(file));
    return new GltfLoader(source, container).readScene(file);
  }

  private SceneNode readScene(final String file) {
    checkCompatibility();
    final List<JsonNode> scenes = root.list("scenes");
    final List<SceneNode> children = new ArrayList<>();
    if (!scenes.isEmpty()) {
      final JsonNode scene =
          root.find("scene").map(n -> n.elementOf(scenes, "scenes")).orElse(scenes.getFirst());
      for (final JsonNode reference : scene.list("nodes")) {
        children.add(readNode(reference));
      }
    }
    return new SceneNode.Group(file, Mat4.IDENTITY, children);
  }

  private void checkCompatibility() {
    final JsonNode version = root.get("asset").get("version");
    if (!version.string().startsWith("2.")) {
      throw version.error("unsupported glTF version " + version.string());
    }
    final Set<String> supported = new HashSet<>(GltfMaterials.supportedExtensions());
    supported.add(LIGHTS);
    supported.add("KHR_mesh_quantization");
    for (final JsonNode extension : root.list("extensionsRequired")) {
      if (!supported.contains(extension.string())) {
        throw extension.error("unsupported required extension " + extension.string());
      }
    }
  }

  private SceneNode readNode(final JsonNode reference) {
    final JsonNode node = reference.elementOf(root.list("nodes"), "nodes");
    final int index = reference.integer();
    if (!ancestors.add(index)) {
      throw node.error("is its own ancestor");
    }
    final List<SceneNode> children = new ArrayList<>();
    if (node.find("mesh").isPresent()) {
      final JsonNode mesh = node.follow(root, "mesh", "meshes");
      final int meshIndex = node.get("mesh").integer();
      if (!meshes.containsKey(meshIndex)) {
        meshes.put(meshIndex, readMesh(mesh));
      }
      children.addAll(meshes.get(meshIndex));
    }
    if (node.find("camera").isPresent()) {
      readCamera(node.follow(root, "camera", "cameras")).ifPresent(children::add);
    }
    node.extension(LIGHTS).ifPresent(light -> children.add(readLight(light)));
    for (final JsonNode child : node.list("children")) {
      children.add(readNode(child));
    }
    ancestors.remove(index);
    return new SceneNode.Group(node.string("name", "node" + index), transform(node), children);
  }

  private static Mat4 transform(final JsonNode node) {
    if (node.find("matrix").isPresent()) {
      return Mat4.ofColumns(node.get("matrix").floats(16));
    }
    final Quaternion rotation =
        node.find("rotation")
            .map(n -> n.floats(4))
            .map(q -> new Quaternion(q[0], q[1], q[2], q[3]))
            .orElse(Quaternion.IDENTITY);
    try {
      return Mat4.transform(
          node.vector("translation", Vec3.ZERO), rotation, node.vector("scale", Vec3.ONE));
    } catch (final IllegalArgumentException e) {
      throw node.error("invalid rotation " + rotation);
    }
  }

  private List<SceneNode> readMesh(final JsonNode mesh) {
    final List<SceneNode> parts = new ArrayList<>();
    for (final JsonNode primitive : mesh.get("primitives").elements()) {
      final int mode = primitive.integer("mode", TRIANGLES);
      if (mode < TRIANGLES || mode > TRIANGLE_FAN) {
        LOGGER.log(Level.WARNING, "{0}: points and lines are ignored", primitive.path());
        continue;
      }
      parts.add(
          new SceneNode.Geometry(
              mesh.string("name", "mesh"),
              readPrimitive(primitive, mode),
              materials.get(primitive),
              materials.isDoubleSided(primitive)));
    }
    return parts;
  }

  private Mesh readPrimitive(final JsonNode primitive, final int mode) {
    final JsonNode attributes = primitive.get("attributes");
    final float[] positions = read(attributes, "POSITION", 3);
    if (positions.length == 0) {
      throw attributes.error("no vertex positions");
    }
    final int vertices = positions.length / 3;
    final int[] indices = readIndices(primitive, vertices, mode);
    final float[] normals = read(attributes, "NORMAL", 3);
    final float[] uvs = read(attributes, "TEXCOORD_0", 2);
    final float[] tangents = read(attributes, "TANGENT", 4);
    checkLength(attributes, "NORMAL", normals, vertices * 3);
    checkLength(attributes, "TEXCOORD_0", uvs, vertices * 2);
    checkLength(attributes, "TANGENT", tangents, vertices * 4);
    return normals.length > 0
        ? new Mesh(positions, normals, uvs, tangents, indices)
        // Required by the specification when normals are absent; tangents must then be ignored.
        : Shapes.faceted(new Mesh(positions, new float[positions.length], uvs, NONE, indices));
  }

  private static void checkLength(
      final JsonNode attributes, final String name, final float[] values, final int expected) {
    if (values.length != 0 && values.length != expected) {
      throw attributes.error("%s does not have one element per vertex".formatted(name));
    }
  }

  private float[] read(final JsonNode attributes, final String name, final int components) {
    return attributes.find(name).isEmpty()
        ? NONE
        : buffers.floats(attributes.follow(root, name, "accessors"), components);
  }

  private int[] readIndices(final JsonNode primitive, final int vertices, final int mode) {
    final int[] source;
    if (primitive.find("indices").isPresent()) {
      source = buffers.integers(primitive.follow(root, "indices", "accessors"));
    } else {
      source = new int[vertices];
      for (int i = 0; i < vertices; i++) {
        source[i] = i;
      }
    }
    for (final int index : source) {
      if (index >= vertices) {
        throw primitive.error("vertex %d does not exist (%d defined)".formatted(index, vertices));
      }
    }
    if (mode == TRIANGLES) {
      if (source.length % 3 != 0) {
        throw primitive.error(source.length + " indices do not form triangles");
      }
      return source;
    }
    return expand(source, mode);
  }

  private static int[] expand(final int[] source, final int mode) {
    final int[] result = new int[Math.max(source.length - 2, 0) * 3];
    for (int i = 0; i < result.length / 3; i++) {
      // Every other triangle of a strip is wound the other way round.
      final int odd = mode == TRIANGLE_STRIP ? i % 2 : 0;
      result[i * 3] = source[mode == TRIANGLE_FAN ? 0 : i];
      result[i * 3 + 1] = source[i + 1 + odd];
      result[i * 3 + 2] = source[i + 2 - odd];
    }
    return result;
  }

  private static Optional<SceneNode> readCamera(final JsonNode camera) {
    if (camera.find("perspective").isEmpty()) {
      LOGGER.log(Level.WARNING, "{0}: orthographic cameras are ignored", camera.path());
      return Optional.empty();
    }
    final JsonNode perspective = camera.get("perspective");
    final Camera view =
        Camera.pinhole(Vec3.ZERO, Quaternion.IDENTITY, (float) perspective.get("yfov").number())
            .withClipping(
                (float) perspective.get("znear").number(), perspective.number("zfar", DEFAULT_FAR));
    return Optional.of(new SceneNode.Viewpoint(camera.string("name", "camera"), view));
  }

  /**
   * Lights shine along −Z. The photometric units of glTF are used as if they were radiometric,
   * which only changes the exposure. Spot lights lose their cone.
   */
  private SceneNode readLight(final JsonNode reference) {
    final JsonNode lights =
        root.extension(LIGHTS).orElseThrow(() -> reference.error("no lights are defined"));
    final JsonNode light = reference.follow(lights, "light", "lights");
    final Vec3 color = light.vector("color", Vec3.ONE).scale(light.number("intensity", 1));
    final String type = light.get("type").string();
    final Light converted =
        switch (type) {
          case "directional" -> new Light.Directional(new Vec3(0, 0, -1), color);
          case "point", "spot" -> new Light.Point(Vec3.ZERO, color);
          default -> throw light.error("unknown light type " + type);
        };
    return new SceneNode.LightSource(light.string("name", type), converted);
  }
}
