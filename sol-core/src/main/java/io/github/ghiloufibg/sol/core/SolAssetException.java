package io.github.ghiloufibg.sol.core;

/** An asset file is missing, malformed or uses an unsupported feature. */
public final class SolAssetException extends RuntimeException {

  public SolAssetException(final String message) {
    super(message);
  }

  public SolAssetException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
