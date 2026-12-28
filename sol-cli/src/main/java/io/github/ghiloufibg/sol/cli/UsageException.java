package io.github.ghiloufibg.sol.cli;

/** The command line is invalid. */
final class UsageException extends RuntimeException {

  UsageException(final String message) {
    super(message);
  }
}
