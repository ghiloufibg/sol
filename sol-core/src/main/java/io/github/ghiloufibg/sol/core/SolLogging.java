package io.github.ghiloufibg.sol.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/** Configures the JDK backend of {@link System.Logger} once per application. */
public final class SolLogging {

  private static final String CONFIGURATION =
      """
      handlers=java.util.logging.ConsoleHandler
      .level=WARNING
      java.util.logging.ConsoleHandler.level=ALL
      java.util.logging.ConsoleHandler.formatter=java.util.logging.SimpleFormatter
      java.util.logging.SimpleFormatter.format=%1$tT %4$-7s %5$s%6$s%n
      """;

  // LogManager keeps only weak references: this one makes the level stick.
  private static final Logger ROOT = Logger.getLogger("io.github.ghiloufibg.sol");

  private SolLogging() {}

  public static void configure(final boolean verbose) {
    try {
      LogManager.getLogManager()
          .readConfiguration(
              new ByteArrayInputStream(CONFIGURATION.getBytes(StandardCharsets.ISO_8859_1)));
    } catch (final IOException e) {
      throw new UncheckedIOException("Cannot configure logging", e);
    }
    ROOT.setLevel(verbose ? Level.FINE : Level.INFO);
  }
}
