package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.core.SolSceneException;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Vec2;
import io.github.ghiloufibg.sol.math.Vec3;

/**
 * Indexed triangles with one position, normal, texture coordinate and tangent per vertex. Front
 * faces are counter-clockwise, and texture coordinates start at the top left corner.
 *
 * <p>The accessors return the backing arrays, which hot loops read directly: they must never be
 * modified.
 */
public final class Mesh {

  private final float[] positions;
  private final float[] normals;
  private final float[] uvs;
  private final float[] tangents;
  private final int[] indices;
  private final Aabb bounds;

  /**
   * @param positions 3 values per vertex
   * @param normals 3 values per vertex
   * @param uvs 2 values per vertex, or empty when the mesh has no texture coordinates
   * @param tangents 4 values per vertex, the last one being the side of the bitangent, or empty to
   *     derive them from the texture coordinates
   * @param indices 3 values per triangle
   */
  public Mesh(
      final float[] positions,
      final float[] normals,
      final float[] uvs,
      final float[] tangents,
      final int[] indices) {
    final int vertices = positions.length / 3;
    requireLength("positions", positions.length, vertices * 3);
    requireLength("normals", normals.length, vertices * 3);
    requireLength("indices", indices.length, indices.length / 3 * 3);
    for (final int index : indices) {
      if (index < 0 || index >= vertices) {
        throw new SolSceneException(
            "Vertex %d does not exist in a mesh of %d vertices".formatted(index, vertices));
      }
    }
    this.positions = positions.clone();
    this.normals = normals.clone();
    this.uvs = uvs.length == 0 ? new float[vertices * 2] : uvs.clone();
    requireLength("texture coordinates", this.uvs.length, vertices * 2);
    this.indices = indices.clone();
    this.tangents =
        tangents.length == 0
            ? Tangents.compute(this.positions, this.normals, this.uvs, this.indices)
            : tangents.clone();
    requireLength("tangents", this.tangents.length, vertices * 4);
    this.bounds = computeBounds();
  }

  private static void requireLength(final String name, final int actual, final int expected) {
    if (actual != expected) {
      throw new SolSceneException(
          "Expected %d values of mesh %s, got %d".formatted(expected, name, actual));
    }
  }

  /** Bounds of the vertices used by triangles, ignoring non-finite ones. */
  private Aabb computeBounds() {
    Aabb box = Aabb.EMPTY;
    for (final int index : indices) {
      final Vec3 p = position(index);
      if (p.isFinite()) {
        box = box.include(p);
      }
    }
    return box;
  }

  public int vertexCount() {
    return positions.length / 3;
  }

  public int triangleCount() {
    return indices.length / 3;
  }

  public Vec3 position(final int vertex) {
    return new Vec3(positions[vertex * 3], positions[vertex * 3 + 1], positions[vertex * 3 + 2]);
  }

  public Vec3 normal(final int vertex) {
    return new Vec3(normals[vertex * 3], normals[vertex * 3 + 1], normals[vertex * 3 + 2]);
  }

  public Vec2 uv(final int vertex) {
    return new Vec2(uvs[vertex * 2], uvs[vertex * 2 + 1]);
  }

  public Aabb bounds() {
    return bounds;
  }

  public float[] positions() {
    return positions;
  }

  public float[] normals() {
    return normals;
  }

  public float[] uvs() {
    return uvs;
  }

  public float[] tangents() {
    return tangents;
  }

  public int[] indices() {
    return indices;
  }
}
