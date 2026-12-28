package io.github.ghiloufibg.sol.trace;

/**
 * How to trace paths.
 *
 * @param seed changes the noise, and nothing else
 * @param energyCompensation gives back the light that the usual model of rough metals loses, by
 *     ignoring what bounces several times inside of their microscopic relief
 */
public record PathSettings(long seed, LightSampling lightSampling, boolean energyCompensation) {

  public static final PathSettings DEFAULT = new PathSettings(0, LightSampling.COMBINED, true);

  public PathSettings withSeed(final long newSeed) {
    return new PathSettings(newSeed, lightSampling, energyCompensation);
  }

  public PathSettings withLightSampling(final LightSampling newLightSampling) {
    return new PathSettings(seed, newLightSampling, energyCompensation);
  }

  public PathSettings withEnergyCompensation(final boolean newEnergyCompensation) {
    return new PathSettings(seed, lightSampling, newEnergyCompensation);
  }
}
