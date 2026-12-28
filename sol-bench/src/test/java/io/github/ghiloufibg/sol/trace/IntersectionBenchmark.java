package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.bench.StandardScenes;
import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Scene;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** Rays per second on one thread, in a scene of 216,012 triangles. */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Fork(value = 1, jvmArgsAppend = "--add-modules=jdk.incubator.vector")
@Warmup(iterations = 4, time = 2)
@Measurement(iterations = 5, time = 2)
public class IntersectionBenchmark {

  private static final int RAYS = 1 << 14;

  /** Rays of a camera are similar to their neighbours; random ones are like indirect light. */
  @Param({"camera", "random"})
  public String rays;

  private final Hit hit = new Hit();
  private final float[] data = new float[RAYS * 6];
  private Intersector tree;
  private Intersector wide;
  private Intersector loop;
  private int next;

  @Setup
  public void prepare() {
    final Scene scene = StandardScenes.byName("spheres");
    final TraceScene prepared = TraceScene.prepare(scene);
    tree = BvhBuilder.build(prepared.triangles);
    wide = new WideBvh(BvhBuilder.build(prepared.triangles));
    loop = new BruteForce(prepared.triangles);
    if (rays.equals("camera")) {
      cameraRays();
    } else {
      randomRays(new Aabb(new Vec3(-8, 0.1f, -8), new Vec3(8, 1, 8)));
    }
  }

  private void cameraRays() {
    final int size = 128;
    final CameraRays camera = new CameraRays(StandardScenes.camera("spheres"), size, size);
    for (int i = 0; i < RAYS; i++) {
      final float x = i % size + 0.5f;
      final float y = i / size + 0.5f;
      store(
          i,
          camera.origin(),
          new Vec3(camera.directionX(x, y), camera.directionY(x, y), camera.directionZ(x, y)));
    }
  }

  private void randomRays(final Aabb box) {
    final Random random = new Random(1);
    for (int i = 0; i < RAYS; i++) {
      final Vec3 size = box.size();
      final Vec3 offset =
          new Vec3(random.nextFloat(), random.nextFloat(), random.nextFloat()).multiply(size);
      final Vec3 direction =
          new Vec3(
              (float) random.nextGaussian(),
              (float) random.nextGaussian(),
              (float) random.nextGaussian());
      store(i, box.min().add(offset), direction.normalize());
    }
  }

  private void store(final int ray, final Vec3 origin, final Vec3 direction) {
    for (int axis = 0; axis < 3; axis++) {
      data[ray * 6 + axis] = origin.component(axis);
      data[ray * 6 + 3 + axis] = direction.component(axis);
    }
  }

  @Benchmark
  @OperationsPerInvocation(RAYS)
  public int tree() {
    int sum = 0;
    for (int i = 0; i < RAYS; i++) {
      sum += trace(tree, i);
    }
    return sum;
  }

  @Benchmark
  @OperationsPerInvocation(RAYS)
  public int wideTree() {
    int sum = 0;
    for (int i = 0; i < RAYS; i++) {
      sum += trace(wide, i);
    }
    return sum;
  }

  @Benchmark
  public int loop() {
    next = (next + 1) % RAYS;
    return trace(loop, next);
  }

  private int trace(final Intersector intersector, final int ray) {
    final int o = ray * 6;
    intersector.findClosest(
        data[o],
        data[o + 1],
        data[o + 2],
        data[o + 3],
        data[o + 4],
        data[o + 5],
        Float.MAX_VALUE,
        hit);
    return hit.triangle;
  }
}
