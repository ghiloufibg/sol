package io.github.ghiloufibg.sol.raster;

import io.github.ghiloufibg.sol.core.WorkerPool;
import java.util.Arrays;

/**
 * The first half of the pipeline: culls whole objects, transforms the vertices of the others to
 * clip space, then turns their triangles into batches sorted by screen tile.
 */
final class GeometryPass {

  private static final int VERTICES_PER_TASK = 4096;
  private static final int TRIANGLES_PER_TASK = 2048;

  private float[] clip = new float[0];
  private final TaskList vertexTasks = new TaskList();
  private final TaskList triangleTasks = new TaskList();
  private TriangleBatch[] batches = new TriangleBatch[0];

  void run(final RasterScene scene, final View view, final WorkerPool pool) {
    if (clip.length < scene.vertexCount() * 4) {
      clip = new float[scene.vertexCount() * 4];
    }
    listTasks(scene, view);
    final float[] matrix = view.matrix().toColumns();
    pool.forEach(
        vertexTasks.size(),
        (_, i) -> transform(scene.attributes(), matrix, vertexTasks.start(i), vertexTasks.end(i)));
    pool.forEach(
        triangleTasks.size(),
        (_, i) ->
            batches[i].process(
                scene,
                scene.parts().get(triangleTasks.part(i)),
                triangleTasks.start(i),
                triangleTasks.end(i),
                clip,
                view));
  }

  private void listTasks(final RasterScene scene, final View view) {
    vertexTasks.clear();
    triangleTasks.clear();
    for (int i = 0; i < scene.parts().size(); i++) {
      final RasterScene.Part part = scene.parts().get(i);
      if (!view.excludes(part.bounds())) {
        vertexTasks.split(i, part.firstVertex(), part.endVertex(), VERTICES_PER_TASK);
        triangleTasks.split(i, part.firstTriangle(), part.endTriangle(), TRIANGLES_PER_TASK);
      }
    }
    final int known = batches.length;
    if (known < triangleTasks.size()) {
      batches = Arrays.copyOf(batches, triangleTasks.size());
      for (int i = known; i < batches.length; i++) {
        batches[i] = new TriangleBatch();
      }
    }
  }

  private void transform(
      final float[] attributes, final float[] m, final int start, final int end) {
    for (int v = start; v < end; v++) {
      final int source = v * Attributes.COUNT + Attributes.POSITION;
      final float x = attributes[source];
      final float y = attributes[source + 1];
      final float z = attributes[source + 2];
      final int target = v * 4;
      clip[target] = m[0] * x + m[4] * y + m[8] * z + m[12];
      clip[target + 1] = m[1] * x + m[5] * y + m[9] * z + m[13];
      clip[target + 2] = m[2] * x + m[6] * y + m[10] * z + m[14];
      clip[target + 3] = m[3] * x + m[7] * y + m[11] * z + m[15];
    }
  }

  int batchCount() {
    return triangleTasks.size();
  }

  TriangleBatch batch(final int index) {
    return batches[index];
  }

  /** Ranges of work, each within a single part of the scene. */
  private static final class TaskList {

    private int[] values = new int[48];
    private int size;

    void clear() {
      size = 0;
    }

    void split(final int part, final int start, final int end, final int step) {
      for (int i = start; i < end; i += step) {
        if ((size + 1) * 3 > values.length) {
          values = Arrays.copyOf(values, values.length * 2);
        }
        values[size * 3] = part;
        values[size * 3 + 1] = i;
        values[size * 3 + 2] = Math.min(i + step, end);
        size++;
      }
    }

    int size() {
      return size;
    }

    int part(final int task) {
      return values[task * 3];
    }

    int start(final int task) {
      return values[task * 3 + 1];
    }

    int end(final int task) {
      return values[task * 3 + 2];
    }
  }
}
