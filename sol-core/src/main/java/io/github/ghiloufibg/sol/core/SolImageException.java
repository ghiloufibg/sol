package io.github.ghiloufibg.sol.core;

/** An image has invalid dimensions or content. */
public final class SolImageException extends RuntimeException {

  public SolImageException(final String message) {
    super(message);
  }

  public SolImageException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
