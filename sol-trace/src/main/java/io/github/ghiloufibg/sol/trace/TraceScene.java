package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** A scene prepared for ray tracing: all its triangles in world space, and a tree over them. */
public final class TraceScene {

  final float[] positions;
  final float[] normals;
  final int[] indices;

  /** Unit normal of each triangle, on its front side. */
  final float[] faceNormals;

  final SurfaceMaterial[] materials;
  final int[] materialOf;
  final Vec3 background;
  final Lights lights;
  private final float[] uvs;
  private final float[] tangents;
  final Triangles triangles;
  final Intersector intersector;

  private TraceScene(final Scene scene) {
    final int vertices =
        scene.instances().stream().mapToInt(instance -> instance.mesh().vertexCount()).sum();
    this.positions = new float[vertices * 3];
    this.normals = new float[vertices * 3];
    this.uvs = new float[vertices * 2];
    this.tangents = new float[vertices * 4];
    this.background = scene.background();
    this.indices = new int[scene.triangleCount() * 3];
    this.materialOf = new int[scene.triangleCount()];
    final Map<Material, Integer> materialIndices = new LinkedHashMap<>();
    int vertex = 0;
    int index = 0;
    for (final Instance instance : scene.instances()) {
      copyVertices(instance, vertex);
      copyIndices(instance, vertex, index);
      final int material =
          materialIndices.computeIfAbsent(instance.material(), _ -> materialIndices.size());
      final int first = index / 3;
      Arrays.fill(materialOf, first, first + instance.mesh().triangleCount(), material);
      vertex += instance.mesh().vertexCount();
      index += instance.mesh().indices().length;
    }
    this.materials =
        materialIndices.keySet().stream().map(SurfaceMaterial::of).toArray(SurfaceMaterial[]::new);
    this.faceNormals = computeFaceNormals();
    this.lights = new Lights(this, scene.lights());
    this.triangles = Triangles.of(positions, indices);
    final Bvh tree = BvhBuilder.build(triangles);
    this.intersector = WideBvh.isSupported() ? new WideBvh(tree) : tree;
  }

  public static TraceScene prepare(final Scene scene) {
    return new TraceScene(scene);
  }

  public int triangleCount() {
    return indices.length / 3;
  }

  private void copyVertices(final Instance instance, final int first) {
    final Mesh mesh = instance.mesh();
    final Mat4 transform = instance.transform();
    System.arraycopy(mesh.uvs(), 0, uvs, first * 2, mesh.uvs().length);
    final float mirror = transform.isMirroring() ? -1 : 1;
    final Mat4 normalTransform = transform.normalMatrix();
    for (int i = 0; i < mesh.vertexCount(); i++) {
      store(positions, first + i, transform.transformPoint(mesh.position(i)));
      store(normals, first + i, normalTransform.transformDirection(mesh.normal(i)).normalize());
      final float[] t = mesh.tangents();
      final Vec3 tangent = new Vec3(t[i * 4], t[i * 4 + 1], t[i * 4 + 2]);
      storeTangent(
          first + i, transform.transformDirection(tangent).normalize(), t[i * 4 + 3] * mirror);
    }
  }

  private static void store(final float[] target, final int vertex, final Vec3 value) {
    target[vertex * 3] = value.x();
    target[vertex * 3 + 1] = value.y();
    target[vertex * 3 + 2] = value.z();
  }

  /** A mirrored object turns inside out unless the order of its vertices is reversed. */
  private void copyIndices(final Instance instance, final int firstVertex, final int first) {
    final int[] source = instance.mesh().indices();
    final boolean mirrored = instance.transform().isMirroring();
    for (int i = 0; i < source.length; i += 3) {
      indices[first + i] = firstVertex + source[i];
      indices[first + i + 1] = firstVertex + source[mirrored ? i + 2 : i + 1];
      indices[first + i + 2] = firstVertex + source[mirrored ? i + 1 : i + 2];
    }
  }

  private void storeTangent(final int vertex, final Vec3 tangent, final float side) {
    tangents[vertex * 4] = tangent.x();
    tangents[vertex * 4 + 1] = tangent.y();
    tangents[vertex * 4 + 2] = tangent.z();
    tangents[vertex * 4 + 3] = side;
  }

  private float[] computeFaceNormals() {
    final float[] result = new float[indices.length];
    for (int t = 0; t < indices.length / 3; t++) {
      final Vec3 a = position(indices[t * 3]);
      final Vec3 b = position(indices[t * 3 + 1]);
      final Vec3 c = position(indices[t * 3 + 2]);
      store(result, t, b.subtract(a).cross(c.subtract(a)).normalize());
    }
    return result;
  }

  Vec3 position(final int vertex) {
    return new Vec3(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2]);
  }

  /** A coordinate of a point of a triangle, given the weights of its first two vertices. */
  float pointOf(final int triangle, final float a, final float b, final int axis) {
    final int o = triangle * 3;
    return positions[indices[o] * 3 + axis] * a
        + positions[indices[o + 1] * 3 + axis] * b
        + positions[indices[o + 2] * 3 + axis] * (1 - a - b);
  }

  float u(final Hit hit) {
    return interpolate(uvs, 2, 0, hit);
  }

  float v(final Hit hit) {
    return interpolate(uvs, 2, 1, hit);
  }

  float tangent(final Hit hit, final int component) {
    return interpolate(tangents, 4, component, hit);
  }

  /** Interpolates a vertex attribute of three values at a hit. */
  float interpolate(final float[] attribute, final Hit hit, final int axis) {
    return interpolate(attribute, 3, axis, hit);
  }

  private float interpolate(
      final float[] attribute, final int stride, final int component, final Hit hit) {
    final int o = hit.triangle * 3;
    return attribute[indices[o] * stride + component] * (1 - hit.u - hit.v)
        + attribute[indices[o + 1] * stride + component] * hit.u
        + attribute[indices[o + 2] * stride + component] * hit.v;
  }
}
