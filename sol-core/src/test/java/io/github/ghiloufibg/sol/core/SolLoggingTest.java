package io.github.ghiloufibg.sol.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.System.Logger.Level;
import org.junit.jupiter.api.Test;

class SolLoggingTest {

  private static final System.Logger LOGGER = System.getLogger("io.github.ghiloufibg.sol.test");

  @Test
  void verbose_mode_enables_debug_messages() {
    SolLogging.configure(true);
    assertThat(LOGGER.isLoggable(Level.DEBUG)).isTrue();

    SolLogging.configure(false);
    assertThat(LOGGER.isLoggable(Level.DEBUG)).isFalse();
    assertThat(LOGGER.isLoggable(Level.INFO)).isTrue();
  }
}
