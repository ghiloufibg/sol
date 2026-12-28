package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Aabb;
import io.github.ghiloufibg.sol.math.Mat4;
import io.github.ghiloufibg.sol.math.Quaternion;
import io.github.ghiloufibg.sol.math.Vec3;
import java.util.ArrayList;
import java.util.List;

/**
 * An immutable scene: the graph, and the same content flattened in world space, which is what the
 * renderers read.
 */
public final class Scene {

  private final SceneNode root;
  private final Vec3 background;
  private final Vec3 ambient;
  private final List<Instance> instances;
  private final List<Light> lights;
  private final List<Camera> cameras;
  private final Aabb bounds;

  /**
   * @param background radiance seen where there is no surface; it lights the path-traced scene
   * @param ambient radiance standing for indirect light in the rasterizer
   */
  public Scene(final SceneNode root, final Vec3 background, final Vec3 ambient) {
    this.root = root;
    this.background = background;
    this.ambient = ambient;
    final Flattener flattener = new Flattener();
    flattener.visit(root, "", Mat4.IDENTITY);
    this.instances = List.copyOf(flattener.instances);
    this.lights = List.copyOf(flattener.lights);
    this.cameras = List.copyOf(flattener.cameras);
    this.bounds = instances.stream().map(Instance::bounds).reduce(Aabb.EMPTY, Aabb::union);
  }

  public SceneNode root() {
    return root;
  }

  public Vec3 background() {
    return background;
  }

  public Vec3 ambient() {
    return ambient;
  }

  public List<Instance> instances() {
    return instances;
  }

  public List<Light> lights() {
    return lights;
  }

  public List<Camera> cameras() {
    return cameras;
  }

  public Aabb bounds() {
    return bounds;
  }

  public int triangleCount() {
    return instances.stream().mapToInt(i -> i.mesh().triangleCount()).sum();
  }

  /** The same scene with more nodes. */
  public Scene with(final List<SceneNode> nodes) {
    final List<SceneNode> children = new ArrayList<>(nodes);
    children.addFirst(root);
    return new Scene(new SceneNode.Group("extended", Mat4.IDENTITY, children), background, ambient);
  }

  public Scene withEnvironment(final Vec3 newBackground, final Vec3 newAmbient) {
    return new Scene(root, newBackground, newAmbient);
  }

  private static final class Flattener {

    private final List<Instance> instances = new ArrayList<>();
    private final List<Light> lights = new ArrayList<>();
    private final List<Camera> cameras = new ArrayList<>();

    /** Names are paths, so that nodes can be found by the name of any ancestor. */
    void visit(final SceneNode node, final String parentPath, final Mat4 world) {
      final String path = parentPath + "/" + node.name();
      switch (node) {
        case final SceneNode.Group group -> {
          final Mat4 transform = world.multiply(group.transform());
          group.children().forEach(child -> visit(child, path, transform));
        }
        case final SceneNode.Geometry geometry ->
            instances.add(
                new Instance(
                    path,
                    geometry.mesh(),
                    geometry.material(),
                    geometry.doubleSided(),
                    world,
                    geometry.mesh().bounds().transform(world)));
        case final SceneNode.LightSource source -> lights.add(place(source.light(), world));
        case final SceneNode.Viewpoint viewpoint -> cameras.add(place(viewpoint.camera(), world));
      }
    }

    private static Light place(final Light light, final Mat4 world) {
      return switch (light) {
        case final Light.Directional d ->
            new Light.Directional(
                world.transformDirection(d.direction()).normalize(), d.irradiance());
        case final Light.Point p ->
            new Light.Point(world.transformPoint(p.position()), p.intensity());
      };
    }

    private static Camera place(final Camera camera, final Mat4 world) {
      return camera.withPose(
          world.transformPoint(camera.position()),
          Quaternion.fromMatrix(world).multiply(camera.orientation()));
    }
  }
}
