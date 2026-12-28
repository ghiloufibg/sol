package io.github.ghiloufibg.sol.trace;

/** A direction chosen by a material for the rest of the path. Each thread reuses its own. */
final class BsdfSample {

  /** Unit direction in the frame of the {@link SurfacePoint}. */
  float x;

  float y;
  float z;

  /** Share of the light coming from that direction that is kept, divided by its density. */
  float red;

  float green;
  float blue;
}
