package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Instance;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Scene;

/** A scene prepared for ray tracing: all its triangles in world space, and a tree over them. */
public final class TraceScene {

  final float[] positions;
  final float[] normals;
  final int[] indices;
  final Triangles triangles;
  final Intersector intersector;

  private TraceScene(final Scene scene) {
    final int vertices =
        scene.instances().stream().mapToInt(instance -> instance.mesh().vertexCount()).sum();
    this.positions = new float[vertices * 3];
    this.normals = new float[vertices * 3];
    this.indices = new int[scene.triangleCount() * 3];
    int vertex = 0;
    int index = 0;
    for (final Instance instance : scene.instances()) {
      copyVertices(instance, vertex);
      copyIndices(instance, vertex, index);
      vertex += instance.mesh().vertexCount();
      index += instance.mesh().indices().length;
    }
    this.triangles = Triangles.of(positions, indices);
    this.intersector = BvhBuilder.build(triangles);
  }

  public static TraceScene prepare(final Scene scene) {
    return new TraceScene(scene);
  }

  public int triangleCount() {
    return triangles.count();
  }

  private void copyVertices(final Instance instance, final int first) {
    final Mesh mesh = instance.mesh();
    final Mat4 transform = instance.transform();
    final Mat4 normalTransform = transform.normalMatrix();
    for (int i = 0; i < mesh.vertexCount(); i++) {
      store(positions, first + i, transform.transformPoint(mesh.position(i)));
      store(normals, first + i, normalTransform.transformDirection(mesh.normal(i)).normalize());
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

  /** Interpolates a vertex attribute of three values at a hit. */
  float interpolate(final float[] attribute, final Hit hit, final int axis) {
    final int o = hit.triangle * 3;
    return attribute[indices[o] * 3 + axis] * (1 - hit.u - hit.v)
        + attribute[indices[o + 1] * 3 + axis] * hit.u
        + attribute[indices[o + 2] * 3 + axis] * hit.v;
  }
}
