package io.github.ghiloufibg.sol.core;

/** A renderer was misconfigured or failed. */
public final class SolRenderException extends RuntimeException {

  public SolRenderException(final String message) {
    super(message);
  }

  public SolRenderException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
