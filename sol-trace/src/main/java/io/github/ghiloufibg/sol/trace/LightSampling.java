package io.github.ghiloufibg.sol.trace;

/** How to find the light of emissive surfaces. All give the same image, with different noise. */
public enum LightSampling {
  /** Wait for paths to run into lights: good for large lights and sharp reflections. */
  SURFACES,
  /** Aim at the lights from every surface: good for small lights and matte surfaces. */
  LIGHTS,
  /** Do both, and trust each one where it is the most likely to find the light. */
  COMBINED
}
