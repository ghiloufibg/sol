package io.github.ghiloufibg.sol.core;

/** A scene is inconsistent. */
public final class SolSceneException extends RuntimeException {

  public SolSceneException(final String message) {
    super(message);
  }

  public SolSceneException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
