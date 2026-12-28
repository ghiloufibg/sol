package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.math.Vec3;
import java.nio.charset.StandardCharsets;

/** Reads the line-based OBJ and MTL formats and reports errors with their line number. */
final class LineReader {

  private final String name;
  private final String[] lines;
  private int next;
  private String[] fields = {};

  LineReader(final String name, final byte[] content) {
    this.name = name;
    // A backslash at the end of a line continues it on the next one.
    this.lines = new String(content, StandardCharsets.UTF_8).split("\\R", -1);
  }

  /** Moves to the next line with content; false at the end of the file. */
  boolean advance() {
    while (next < lines.length) {
      final StringBuilder line = new StringBuilder(lines[next++]);
      while (!line.isEmpty() && line.charAt(line.length() - 1) == '\\' && next < lines.length) {
        line.setLength(line.length() - 1);
        line.append(' ').append(lines[next++]);
      }
      final int comment = line.indexOf("#");
      final String content = (comment < 0 ? line : line.substring(0, comment)).toString().strip();
      if (!content.isEmpty()) {
        fields = content.split("\\s+");
        return true;
      }
    }
    return false;
  }

  String keyword() {
    return fields[0];
  }

  int argumentCount() {
    return fields.length - 1;
  }

  String argument(final int index) {
    if (index >= argumentCount()) {
      throw error("'%s' needs at least %d values".formatted(keyword(), index + 1));
    }
    return fields[index + 1];
  }

  String lastArgument() {
    return argument(Math.max(argumentCount() - 1, 0));
  }

  /** All the arguments, for names that contain spaces. */
  String rest() {
    return String.join(" ", fields).substring(keyword().length()).strip();
  }

  float number(final int index) {
    try {
      return Float.parseFloat(argument(index));
    } catch (final NumberFormatException e) {
      throw error("'%s' is not a number".formatted(argument(index)));
    }
  }

  /** Three numbers; a single one stands for three equal components. */
  Vec3 color() {
    return argumentCount() == 1 ? Vec3.splat(number(0)) : new Vec3(number(0), number(1), number(2));
  }

  int integer(final String text) {
    try {
      return Integer.parseInt(text);
    } catch (final NumberFormatException e) {
      throw error("'%s' is not an integer".formatted(text));
    }
  }

  SolAssetException error(final String problem) {
    return new SolAssetException("%s:%d: %s".formatted(name, next, problem));
  }
}
