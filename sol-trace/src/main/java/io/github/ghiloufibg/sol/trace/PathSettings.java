package io.github.ghiloufibg.sol.trace;

/**
 * How to trace paths.
 *
 * @param seed changes the noise, and nothing else
 */
public record PathSettings(long seed) {

  public static final PathSettings DEFAULT = new PathSettings(0);
}
