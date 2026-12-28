package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.SceneNode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Wavefront OBJ models.
 *
 * <p>Polygons are split into triangle fans. Corners without normal get the normal of their face, or
 * a smooth one inside a smoothing group. Triangles are double-sided, because OBJ files do not say
 * which side is visible. Faces before any {@code usemtl} use {@link Material#DEFAULT}, but naming
 * an unknown material is an error.
 */
public final class ObjLoader {

  private static final int ABSENT = -1;
  private static final float[] NONE = {};

  private final AssetSource source;
  private final LineReader reader;
  private final FloatList positions = new FloatList();
  private final FloatList uvs = new FloatList();
  private final FloatList normals = new FloatList();
  private final FloatList smoothNormals = new FloatList();
  private final Map<String, Material> materials = new HashMap<>();
  private final List<SceneNode> nodes = new ArrayList<>();
  private String objectName = "object";
  private Material material = Material.DEFAULT;
  private boolean smooth;
  private Part part = new Part();

  private ObjLoader(final AssetSource source, final String file) {
    this.source = source;
    this.reader = new LineReader(file, source.read(file));
  }

  public static SceneNode load(final AssetSource source, final String file) {
    return new ObjLoader(source, file).read(file);
  }

  private SceneNode read(final String file) {
    while (reader.advance()) {
      switch (reader.keyword()) {
        case "v" -> {
          addVector(positions, 3);
          smoothNormals.add(0, 0, 0);
        }
        case "vt" -> addVector(uvs, 2);
        case "vn" -> addVector(normals, 3);
        case "f" -> addFace();
        case "s" -> smooth = !reader.argument(0).equals("off") && !reader.argument(0).equals("0");
        case "o", "g" -> {
          finishPart();
          objectName = reader.rest().isEmpty() ? "object" : reader.rest();
        }
        case "usemtl" -> {
          finishPart();
          material = materials.get(reader.rest());
          if (material == null) {
            throw reader.error("unknown material '%s'".formatted(reader.rest()));
          }
        }
        case "mtllib" -> materials.putAll(MtlLoader.load(source, reader.rest()));
        default -> {
          // Curves, lines and display attributes are not surfaces.
        }
      }
    }
    finishPart();
    return new SceneNode.Group(file, Mat4.IDENTITY, nodes);
  }

  private void addVector(final FloatList target, final int size) {
    for (int i = 0; i < size; i++) {
      target.add(reader.number(i));
    }
  }

  private void addFace() {
    final int corners = reader.argumentCount();
    if (corners < 3) {
      throw reader.error("a face needs at least 3 vertices, got " + corners);
    }
    final Corner[] face = new Corner[corners];
    for (int i = 0; i < corners; i++) {
      face[i] = parseCorner(reader.argument(i));
    }
    for (int i = 2; i < corners; i++) {
      addTriangle(face[0], face[i - 1], face[i]);
    }
  }

  private void addTriangle(final Corner a, final Corner b, final Corner c) {
    final Vec3 origin = positions.vector(a.position);
    final Vec3 areaNormal =
        positions
            .vector(b.position)
            .subtract(origin)
            .cross(positions.vector(c.position).subtract(origin));
    final Vec3 flat = areaNormal.normalize();
    for (final Corner corner : new Corner[] {a, b, c}) {
      if (corner.normal != ABSENT) {
        part.add(corner, null);
      } else if (smooth) {
        // Larger faces weigh more in the average.
        smoothNormals.accumulate(corner.position, areaNormal);
        part.add(corner, null);
      } else {
        part.add(corner, flat);
      }
    }
  }

  /** Parses {@code v}, {@code v/vt}, {@code v//vn} or {@code v/vt/vn}. */
  private Corner parseCorner(final String text) {
    final String[] references = text.split("/", -1);
    if (references.length > 3) {
      throw reader.error("invalid face vertex '%s'".formatted(text));
    }
    return new Corner(
        resolve(references[0], positions.size() / 3, "position"),
        references.length > 1 && !references[1].isEmpty()
            ? resolve(references[1], uvs.size() / 2, "texture coordinate")
            : ABSENT,
        references.length > 2 ? resolve(references[2], normals.size() / 3, "normal") : ABSENT);
  }

  /** Converts a 1-based index, or one counted backwards from the end when negative. */
  private int resolve(final String text, final int count, final String kind) {
    final int index = reader.integer(text);
    final int resolved = index < 0 ? count + index : index - 1;
    if (resolved < 0 || resolved >= count) {
      throw reader.error("%s %d does not exist (%d defined)".formatted(kind, index, count));
    }
    return resolved;
  }

  private void finishPart() {
    if (part.indices.size() > 0) {
      nodes.add(new SceneNode.Geometry(objectName, part.toMesh(), material, true));
      part = new Part();
    }
  }

  private record Corner(int position, int uv, int normal) {}

  /** The vertices of the mesh being read, each distinct corner being stored once. */
  private final class Part {

    private final Map<Corner, Integer> known = new HashMap<>();
    private final List<Corner> corners = new ArrayList<>();
    private final List<Vec3> flatNormals = new ArrayList<>();
    private final IntList indices = new IntList();

    private void add(final Corner corner, final Vec3 flatNormal) {
      if (flatNormal != null) {
        indices.add(append(corner, flatNormal));
      } else {
        indices.add(known.computeIfAbsent(corner, c -> append(c, null)));
      }
    }

    private int append(final Corner corner, final Vec3 flatNormal) {
      corners.add(corner);
      flatNormals.add(flatNormal);
      return corners.size() - 1;
    }

    private Mesh toMesh() {
      final FloatList meshPositions = new FloatList();
      final FloatList meshNormals = new FloatList();
      final FloatList meshUvs = new FloatList();
      for (int i = 0; i < corners.size(); i++) {
        final Corner corner = corners.get(i);
        meshPositions.add(positions.vector(corner.position));
        meshNormals.add(normalOf(corner, flatNormals.get(i)));
        if (corner.uv == ABSENT) {
          meshUvs.add(0, 0);
        } else {
          // OBJ measures v from the bottom of the image.
          meshUvs.add(uvs.get(corner.uv * 2), 1 - uvs.get(corner.uv * 2 + 1));
        }
      }
      return new Mesh(
          meshPositions.toArray(),
          meshNormals.toArray(),
          meshUvs.toArray(),
          NONE,
          indices.toArray());
    }

    private Vec3 normalOf(final Corner corner, final Vec3 flatNormal) {
      if (flatNormal != null) {
        return flatNormal;
      }
      return corner.normal == ABSENT
          ? smoothNormals.vector(corner.position).normalize()
          : normals.vector(corner.normal).normalize();
    }
  }
}
