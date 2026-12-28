package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Light;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import io.github.ghiloufibg.sol.scene.Texture;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A scene prepared for rasterization: vertices already in world space, in arrays that the pipeline
 * reads directly, and textures with their mipmaps. Reusable for any number of frames.
 */
public final class RasterScene {

  /** Coordinates beyond this would overflow in the pipeline; such vertices are not drawable. */
  private static final float MAX_COORDINATE = 1e12f;

  private final List<Part> parts;
  private final float[] attributes;
  private final int[] indices;
  private final List<Light> lights;
  private final Vec3 background;
  private final Vec3 ambient;
  private final Aabb bounds;

  private RasterScene(final Scene scene) {
    final int vertices = scene.instances().stream().mapToInt(i -> i.mesh().vertexCount()).sum();
    this.attributes = new float[vertices * Attributes.COUNT];
    final int[] allIndices = new int[scene.triangleCount() * 3];
    final Part[] baked = new Part[scene.instances().size()];
    final Map<Texture, MipChain> colorMaps = new HashMap<>();
    final Map<Texture, MipChain> normalMaps = new HashMap<>();
    int vertex = 0;
    int index = 0;
    for (int i = 0; i < baked.length; i++) {
      final Instance instance = scene.instances().get(i);
      bakeVertices(instance, vertex);
      final int end = bakeIndices(instance, vertex, allIndices, index);
      baked[i] =
          new Part(
              instance.name(),
              vertex,
              vertex + instance.mesh().vertexCount(),
              index / 3,
              end / 3,
              SurfaceShader.of(instance.material(), colorMaps, normalMaps),
              instance.doubleSided(),
              instance.bounds());
      vertex += instance.mesh().vertexCount();
      index = end;
    }
    this.parts = List.of(baked);
    this.indices = Arrays.copyOf(allIndices, index);
    this.lights = LampApproximation.lightsOf(scene);
    this.background = scene.background();
    this.ambient = scene.ambient();
    this.bounds = scene.bounds();
  }

  private RasterScene(final RasterScene original, final List<Part> parts) {
    this.parts = parts;
    this.attributes = original.attributes;
    this.indices = original.indices;
    this.lights = original.lights;
    this.background = original.background;
    this.ambient = original.ambient;
    this.bounds = original.bounds;
  }

  /** The same scene without some nodes. This is cheap: everything else is shared. */
  public RasterScene without(final Set<String> nodeNames) {
    return new RasterScene(
        this,
        parts.stream()
            .filter(part -> Arrays.stream(part.name().split("/")).noneMatch(nodeNames::contains))
            .toList());
  }

  public static RasterScene prepare(final Scene scene) {
    return new RasterScene(scene);
  }

  private void bakeVertices(final Instance instance, final int firstVertex) {
    final Mesh mesh = instance.mesh();
    final Mat4 normalMatrix = instance.transform().normalMatrix();
    final float mirror = instance.transform().isMirroring() ? -1 : 1;
    for (int v = 0; v < mesh.vertexCount(); v++) {
      final int offset = (firstVertex + v) * Attributes.COUNT;
      put(offset + Attributes.POSITION, instance.transform().transformPoint(mesh.position(v)));
      put(offset + Attributes.NORMAL, normalMatrix.transformDirection(mesh.normal(v)).normalize());
      attributes[offset + Attributes.UV] = mesh.uvs()[v * 2];
      attributes[offset + Attributes.UV + 1] = mesh.uvs()[v * 2 + 1];
      final Vec3 tangent =
          new Vec3(mesh.tangents()[v * 4], mesh.tangents()[v * 4 + 1], mesh.tangents()[v * 4 + 2]);
      put(
          offset + Attributes.TANGENT,
          instance.transform().transformDirection(tangent).normalize());
      attributes[offset + Attributes.TANGENT + 3] = mesh.tangents()[v * 4 + 3] * mirror;
    }
  }

  /** Copies the drawable triangles, keeping their front faces counter-clockwise. */
  private int bakeIndices(
      final Instance instance, final int firstVertex, final int[] target, final int start) {
    final int[] source = instance.mesh().indices();
    final int second = instance.transform().isMirroring() ? 2 : 1;
    int next = start;
    for (int i = 0; i < source.length; i += 3) {
      final int a = firstVertex + source[i];
      final int b = firstVertex + source[i + second];
      final int c = firstVertex + source[i + 3 - second];
      if (isDrawable(a) && isDrawable(b) && isDrawable(c)) {
        target[next++] = a;
        target[next++] = b;
        target[next++] = c;
      }
    }
    return next;
  }

  /** False for NaN and infinite coordinates too. */
  private boolean isDrawable(final int vertex) {
    final int offset = vertex * Attributes.COUNT + Attributes.POSITION;
    return Math.abs(attributes[offset]) < MAX_COORDINATE
        && Math.abs(attributes[offset + 1]) < MAX_COORDINATE
        && Math.abs(attributes[offset + 2]) < MAX_COORDINATE;
  }

  private void put(final int offset, final Vec3 v) {
    attributes[offset] = v.x();
    attributes[offset + 1] = v.y();
    attributes[offset + 2] = v.z();
  }

  List<Part> parts() {
    return parts;
  }

  float[] attributes() {
    return attributes;
  }

  int[] indices() {
    return indices;
  }

  int vertexCount() {
    return attributes.length / Attributes.COUNT;
  }

  List<Light> lights() {
    return lights;
  }

  Vec3 background() {
    return background;
  }

  Vec3 ambient() {
    return ambient;
  }

  Aabb bounds() {
    return bounds;
  }

  /** The vertices and triangles of one instance, as ranges in the arrays of the scene. */
  record Part(
      String name,
      int firstVertex,
      int endVertex,
      int firstTriangle,
      int endTriangle,
      SurfaceShader shader,
      boolean doubleSided,
      Aabb bounds) {}
}
