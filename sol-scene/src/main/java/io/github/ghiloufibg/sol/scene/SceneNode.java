package io.github.ghiloufibg.sol.scene;

import io.github.ghiloufibg.sol.math.Mat4;
import java.util.List;

/** An element of the scene graph. Transforms are relative to the parent node. */
public sealed interface SceneNode {

  String name();

  record Group(String name, Mat4 transform, List<SceneNode> children) implements SceneNode {

    public Group {
      children = List.copyOf(children);
    }
  }

  /**
   * @param doubleSided whether the back of the triangles is visible too
   */
  record Geometry(String name, Mesh mesh, Material material, boolean doubleSided)
      implements SceneNode {}

  record LightSource(String name, Light light) implements SceneNode {}

  record Viewpoint(String name, Camera camera) implements SceneNode {}
}
