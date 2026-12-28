package io.github.ghiloufibg.sol.raster;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Mesh;
import io.github.ghiloufibg.sol.scene.Shapes;
import java.util.Arrays;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** Draws the triangles of a mesh one at a time and counts how often each pixel is covered. */
class FillRuleTest {

  private static final int WIDTH = 150;
  private static final int HEIGHT = 100;

  @Test
  void a_jittered_mesh_covers_every_pixel_exactly_once() {
    for (int seed = 0; seed < 8; seed++) {
      assertThat(coverage(jitteredGrid(new Random(seed), 9, 7, 0.45f), Mat4.IDENTITY))
          .containsOnly(1);
    }
  }

  @Test
  void edges_through_pixel_centres_are_drawn_once() {
    // Vertices sit exactly on pixel centres, and the diagonals pass through many others.
    final Mesh mesh =
        Shapes.grid(
            new Vec3(-1 - 9f / WIDTH, -1 - 9f / HEIGHT, 0),
            new Vec3(2 + 20f / WIDTH, 0, 0),
            new Vec3(0, 2 + 20f / HEIGHT, 0),
            (WIDTH + 10) / 5,
            (HEIGHT + 10) / 5);
    assertThat(coverage(mesh, Mat4.IDENTITY)).containsOnly(1);
  }

  @Test
  void triangles_smaller_than_a_pixel_leave_no_gap() {
    assertThat(coverage(jitteredGrid(new Random(3), 90, 60, 0.3f), Mat4.IDENTITY)).containsOnly(1);
  }

  @Test
  void clipped_triangles_still_share_their_edges() {
    final Mat4 projection = Mat4.perspective(1.2f, 1.5f, 0.1f, 100);
    // A wall whose triangles start behind the camera, rolled so that no edge is axis-aligned.
    final Vec3 u = new Vec3(20, 3, -14);
    final Vec3 v = new Vec3(-4, 30, 5);
    final Vec3 corner = new Vec3(0.3f, 0, -2).subtract(u.scale(0.5f)).subtract(v.scale(0.5f));
    assertThat(coverage(Shapes.grid(corner, u, v, 3, 3), projection)).containsOnly(1);
  }

  /** A grid over the whole screen and beyond, with every inner vertex moved randomly. */
  private static Mesh jitteredGrid(
      final Random random, final int columns, final int rows, final float jitter) {
    final Mesh grid =
        Shapes.grid(new Vec3(-1.5f, -1.5f, 0), new Vec3(3, 0, 0), new Vec3(0, 3, 0), columns, rows);
    final float[] positions = grid.positions().clone();
    for (int i = 0; i < grid.vertexCount(); i++) {
      positions[i * 3] += (random.nextFloat() - 0.5f) * jitter * 3 / columns;
      positions[i * 3 + 1] += (random.nextFloat() - 0.5f) * jitter * 3 / rows;
    }
    return new Mesh(positions, grid.normals(), grid.uvs(), new float[0], grid.indices());
  }

  private static int[] coverage(final Mesh mesh, final Mat4 matrix) {
    final int[] scalar = coverage(mesh, matrix, new ScalarKernels());
    assertThat(coverage(mesh, matrix, new VectorKernels())).isEqualTo(scalar);
    return scalar;
  }

  private static int[] coverage(final Mesh mesh, final Mat4 matrix, final RasterKernels kernels) {
    final int[] counts = new int[WIDTH * HEIGHT];
    final boolean perspective = matrix != Mat4.IDENTITY;
    final View view = new View(matrix, perspective, WIDTH, HEIGHT, 0);
    try (WorkerPool pool = new WorkerPool(1)) {
      for (int t = 0; t < mesh.triangleCount(); t++) {
        final int[] indices = Arrays.copyOfRange(mesh.indices(), t * 3, t * 3 + 3);
        final Mesh single =
            new Mesh(mesh.positions(), mesh.normals(), mesh.uvs(), mesh.tangents(), indices);
        final RasterScene scene =
            RasterScene.prepare(
                TestScenes.scene(Vec3.ONE, TestScenes.node(single, Material.DEFAULT, Vec3.ZERO)));
        final GeometryPass geometry = new GeometryPass();
        geometry.run(scene, view, pool);
        countPixels(geometry, view, kernels, counts);
      }
    }
    return counts;
  }

  private static void countPixels(
      final GeometryPass geometry,
      final View view,
      final RasterKernels kernels,
      final int[] counts) {
    final TileBuffers buffers = new TileBuffers(kernels);
    for (int tile = 0; tile < view.tileCount(); tile++) {
      buffers.draw(geometry, view, tile);
      for (int i = 0; i < View.TILE * View.TILE; i++) {
        final int x = tile % view.tilesX() * View.TILE + i % View.TILE;
        final int y = tile / view.tilesX() * View.TILE + i / View.TILE;
        if (x < WIDTH && y < HEIGHT && buffers.slots()[i] != TileBuffers.EMPTY) {
          counts[y * WIDTH + x]++;
        }
      }
    }
  }
}
