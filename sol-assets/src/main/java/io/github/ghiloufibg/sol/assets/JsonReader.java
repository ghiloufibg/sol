package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.assets.JsonValue.JsonArray;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonBoolean;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonNull;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonNumber;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonObject;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonString;
import io.github.ghiloufibg.sol.core.SolAssetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** A strict JSON parser (RFC 8259), without extensions such as comments or trailing commas. */
final class JsonReader {

  /** Protects against stack overflows on hostile files. */
  private static final int MAX_DEPTH = 200;

  private static final Pattern NUMBER =
      Pattern.compile("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?");

  private final String name;
  private final String text;
  private int position;
  private int depth;

  private JsonReader(final String name, final String text) {
    this.name = name;
    this.text = text;
  }

  /**
   * @param name shown in error messages
   */
  static JsonValue parse(final String name, final String text) {
    final JsonReader reader = new JsonReader(name, text);
    final JsonValue value = reader.readValue();
    reader.skipWhitespace();
    if (reader.position < text.length()) {
      throw reader.error("unexpected content after the document");
    }
    return value;
  }

  private JsonValue readValue() {
    skipWhitespace();
    return switch (peek()) {
      case '{' -> nested(this::readObject);
      case '[' -> nested(this::readArray);
      case '"' -> new JsonString(readString());
      case 't' -> literal("true", new JsonBoolean(true));
      case 'f' -> literal("false", new JsonBoolean(false));
      case 'n' -> literal("null", JsonNull.NULL);
      default -> readNumber();
    };
  }

  private JsonValue nested(final Supplier<JsonValue> content) {
    if (++depth > MAX_DEPTH) {
      throw error("more than %d nested levels".formatted(MAX_DEPTH));
    }
    position++;
    final JsonValue value = content.get();
    depth--;
    return value;
  }

  private JsonObject readObject() {
    final Map<String, JsonValue> members = new LinkedHashMap<>();
    if (skipIf('}')) {
      return new JsonObject(Map.of());
    }
    do {
      skipWhitespace();
      final String key = readString();
      expect(':');
      if (members.put(key, readValue()) != null) {
        throw error("duplicate member \"%s\"".formatted(key));
      }
    } while (skipIf(','));
    expect('}');
    return new JsonObject(Collections.unmodifiableMap(members));
  }

  private JsonArray readArray() {
    if (skipIf(']')) {
      return new JsonArray(List.of());
    }
    final List<JsonValue> elements = new ArrayList<>();
    do {
      elements.add(readValue());
    } while (skipIf(','));
    expect(']');
    return new JsonArray(Collections.unmodifiableList(elements));
  }

  private String readString() {
    if (peek() != '"') {
      throw error("expected a string");
    }
    position++;
    final StringBuilder value = new StringBuilder();
    while (true) {
      final char c = peek();
      if (c < 0x20) {
        throw error("unescaped control character in a string");
      }
      position++;
      if (c == '"') {
        return value.toString();
      }
      value.append(c == '\\' ? readEscape() : c);
    }
  }

  private char readEscape() {
    final char c = peek();
    position++;
    return switch (c) {
      case '"', '\\', '/' -> c;
      case 'b' -> '\b';
      case 'f' -> '\f';
      case 'n' -> '\n';
      case 'r' -> '\r';
      case 't' -> '\t';
      // Characters outside the basic plane come as two escapes, which form a Java string as is.
      case 'u' -> readUnicode();
      default -> throw error("invalid escape sequence");
    };
  }

  private char readUnicode() {
    int code = 0;
    for (int i = 0; i < 4; i++) {
      final int digit = Character.digit(peek(), 16);
      if (digit < 0) {
        throw error("invalid unicode escape");
      }
      code = code << 4 | digit;
      position++;
    }
    return (char) code;
  }

  private JsonNumber readNumber() {
    final int start = position;
    while (position < text.length() && "+-.eE0123456789".indexOf(text.charAt(position)) >= 0) {
      position++;
    }
    final String number = text.substring(start, position);
    if (!NUMBER.matcher(number).matches()) {
      position = start;
      throw error("unexpected character '%c'".formatted(peek()));
    }
    return new JsonNumber(Double.parseDouble(number));
  }

  private JsonValue literal(final String word, final JsonValue value) {
    if (!text.startsWith(word, position)) {
      throw error("unexpected character '%c'".formatted(peek()));
    }
    position += word.length();
    return value;
  }

  private void skipWhitespace() {
    while (position < text.length() && " \t\r\n".indexOf(text.charAt(position)) >= 0) {
      position++;
    }
  }

  private boolean skipIf(final char expected) {
    skipWhitespace();
    if (peek() != expected) {
      return false;
    }
    position++;
    return true;
  }

  private void expect(final char expected) {
    if (!skipIf(expected)) {
      throw error("expected '%c' but found '%c'".formatted(expected, peek()));
    }
  }

  private char peek() {
    if (position >= text.length()) {
      throw error("unexpected end of file");
    }
    return text.charAt(position);
  }

  private SolAssetException error(final String problem) {
    final String before = text.substring(0, Math.min(position, text.length()));
    final long line = before.chars().filter(c -> c == '\n').count() + 1;
    final int column = before.length() - before.lastIndexOf('\n');
    return new SolAssetException("%s:%d:%d: %s".formatted(name, line, column, problem));
  }
}
