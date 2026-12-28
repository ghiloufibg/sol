package io.github.ghiloufibg.sol.trace;

import io.github.ghiloufibg.sol.math.Vec3;

/** Everything known about the place that a ray has reached. Each thread reuses its own. */
final class SurfacePoint {

  /** Normals closer to the horizon than this are replaced by the geometric normal. */
  private static final float GRAZING = 1e-4f;

  SurfaceMaterial material;

  /** Whether the ray arrived on the front side. */
  boolean front;

  float px;
  float py;
  float pz;

  /** Unit normal of the triangle, on the side of the arriving ray. */
  float gx;

  float gy;
  float gz;

  /** Orthonormal frame around the shading normal n. */
  float nx;

  float ny;
  float nz;
  private float sx;
  private float sy;
  private float sz;
  private float tx;
  private float ty;
  private float tz;

  /** Unit direction towards where the ray comes from, in the frame above. */
  float outX;

  float outY;
  float outZ;

  float red;
  float green;
  float blue;

  private final float[] texel = new float[3];

  /**
   * Describes the point of a hit.
   *
   * @param dx direction of the arriving ray, a unit vector
   */
  void set(final TraceScene scene, final Hit hit, final float dx, final float dy, final float dz) {
    material = scene.materials[scene.materialOf[hit.triangle]];
    px = scene.interpolate(scene.positions, hit, 0);
    py = scene.interpolate(scene.positions, hit, 1);
    pz = scene.interpolate(scene.positions, hit, 2);
    setGeometricNormal(scene, hit.triangle, dx, dy, dz);
    setShadingNormal(scene, hit, dx, dy, dz);
    setFrame();
    outX = -(sx * dx + sy * dy + sz * dz);
    outY = -(tx * dx + ty * dy + tz * dz);
    outZ = -(nx * dx + ny * dy + nz * dz);
    setColor(scene, hit);
  }

  private void setGeometricNormal(
      final TraceScene scene, final int triangle, final float dx, final float dy, final float dz) {
    final float[] n = scene.faceNormals;
    final float x = n[triangle * 3];
    final float y = n[triangle * 3 + 1];
    final float z = n[triangle * 3 + 2];
    front = x * dx + y * dy + z * dz < 0;
    final float side = front ? 1 : -1;
    gx = x * side;
    gy = y * side;
    gz = z * side;
  }

  private void setShadingNormal(
      final TraceScene scene, final Hit hit, final float dx, final float dy, final float dz) {
    final float side = front ? 1 : -1;
    float x = scene.interpolate(scene.normals, hit, 0) * side;
    float y = scene.interpolate(scene.normals, hit, 1) * side;
    float z = scene.interpolate(scene.normals, hit, 2) * side;
    if (material.normalMap() != null) {
      material.normalMap().read(scene.u(hit), scene.v(hit), texel);
      final float a = scene.tangent(hit, 0);
      final float b = scene.tangent(hit, 1);
      final float c = scene.tangent(hit, 2);
      final float mx = (texel[0] * 2 - 1) * side;
      final float my = (texel[1] * 2 - 1) * scene.tangent(hit, 3);
      final float mz = texel[2] * 2 - 1;
      final float bendX = a * mx + (y * c - z * b) * my + x * mz;
      final float bendY = b * mx + (z * a - x * c) * my + y * mz;
      final float bendZ = c * mx + (x * b - y * a) * my + z * mz;
      x = bendX;
      y = bendY;
      z = bendZ;
    }
    final float length = (float) Math.sqrt(x * x + y * y + z * z);
    if (length > 0 && -(x * dx + y * dy + z * dz) > GRAZING * length) {
      nx = x / length;
      ny = y / length;
      nz = z / length;
    } else {
      nx = gx;
      ny = gy;
      nz = gz;
    }
  }

  /** See T. Duff et al., "Building an Orthonormal Basis, Revisited". */
  private void setFrame() {
    final float sign = Math.copySign(1f, nz);
    final float a = -1 / (sign + nz);
    final float b = nx * ny * a;
    sx = 1 + sign * nx * nx * a;
    sy = sign * b;
    sz = -sign * nx;
    tx = b;
    ty = sign + ny * ny * a;
    tz = -ny;
  }

  private void setColor(final TraceScene scene, final Hit hit) {
    final Vec3 color = material.color();
    red = color.x();
    green = color.y();
    blue = color.z();
    if (material.colorMap() != null) {
      material.colorMap().read(scene.u(hit), scene.v(hit), texel);
      red *= texel[0];
      green *= texel[1];
      blue *= texel[2];
    }
  }

  /** Expresses a world direction in the frame of the surface. */
  void toLocal(final float x, final float y, final float z, final BsdfSample target) {
    target.x = sx * x + sy * y + sz * z;
    target.y = tx * x + ty * y + tz * z;
    target.z = nx * x + ny * y + nz * z;
  }

  float toWorldX(final float x, final float y, final float z) {
    return sx * x + tx * y + nx * z;
  }

  float toWorldY(final float x, final float y, final float z) {
    return sy * x + ty * y + ny * z;
  }

  float toWorldZ(final float x, final float y, final float z) {
    return sz * x + tz * y + nz * z;
  }
}
