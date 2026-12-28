package io.github.ghiloufibg.sol.bench;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.WorkerPool;
import io.github.ghiloufibg.sol.raster.RasterScene;
import io.github.ghiloufibg.sol.raster.RasterSettings;
import io.github.ghiloufibg.sol.raster.Rasterizer;
import io.github.ghiloufibg.sol.scene.Camera;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;

/** Frames per second at 640 × 480. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Fork(value = 1, jvmArgsAppend = "--add-modules=jdk.incubator.vector")
@Warmup(iterations = 4, time = 2)
@Measurement(iterations = 4, time = 2)
public class RasterizerBenchmark {

  @Param({"spheres", "hall"})
  public String scene;

  @Param({"false", "true"})
  public boolean vectorized;

  /** 0 stands for all the processors. */
  @Param({"1", "0"})
  public int threads;

  private WorkerPool pool;
  private Rasterizer rasterizer;
  private RasterScene prepared;
  private Camera camera;
  private PackedImage image;

  @Setup
  public void prepare() {
    pool = threads == 0 ? WorkerPool.ofAllProcessors() : new WorkerPool(threads);
    rasterizer = new Rasterizer(pool, RasterSettings.DEFAULT.withVectorized(vectorized));
    prepared = RasterScene.prepare(StandardScenes.byName(scene));
    camera = StandardScenes.camera(scene);
    image = new PackedImage(640, 480);
  }

  @TearDown
  public void close() {
    pool.close();
  }

  @Benchmark
  public PackedImage frame() {
    rasterizer.render(prepared, camera, image);
    return image;
  }
}
