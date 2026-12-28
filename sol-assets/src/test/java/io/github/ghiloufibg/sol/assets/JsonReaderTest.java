package io.github.ghiloufibg.sol.assets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.ghiloufibg.sol.assets.JsonValue.JsonArray;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonBoolean;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonNull;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonNumber;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonObject;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonString;
import io.github.ghiloufibg.sol.core.SolAssetException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class JsonReaderTest {

  @Test
  void every_kind_of_value_is_read() {
    final String text =
        " {\"a\": [1, -2.5e3, 0], \"b\": {\"c\": null}, \"d\": true, \"e\": [], \"f\": {}} ";
    assertThat(parse(text))
        .isEqualTo(
            new JsonObject(
                Map.of(
                    "a",
                    new JsonArray(
                        List.of(new JsonNumber(1), new JsonNumber(-2500), new JsonNumber(0))),
                    "b",
                    new JsonObject(Map.of("c", JsonNull.NULL)),
                    "d",
                    new JsonBoolean(true),
                    "e",
                    new JsonArray(List.of()),
                    "f",
                    new JsonObject(Map.of()))));
  }

  @Test
  void escapes_are_decoded() {
    assertThat(parse("\"\\\"\\\\\\/\\b\\f\\n\\r\\t\\u00e9\\uD83D\\uDE00é\""))
        .isEqualTo(new JsonString("\"\\/\b\f\n\r\té😀é"));
  }

  @Test
  void malformed_documents_are_rejected() {
    for (final String text :
        List.of(
            "",
            "{",
            "[1,",
            "[1,]",
            "[1 2]",
            "{\"a\"}",
            "{\"a\":1,}",
            "{a:1}",
            "{\"a\":1,\"a\":2}",
            "nul",
            "tru",
            "01",
            "1.",
            ".5",
            "+1",
            "1e",
            "NaN",
            "\"abc",
            "\"\\x\"",
            "\"\\u12g4\"",
            "\"\\u12",
            "\"tab\tinside\"",
            "1 2",
            "// comment\n1")) {
      assertThatThrownBy(() -> parse(text)).as(text).isInstanceOf(SolAssetException.class);
    }
  }

  @Test
  void errors_give_the_line_and_the_column() {
    assertThatThrownBy(() -> parse("{\n  \"a\": ?\n}"))
        .hasMessage("test.json:2:8: unexpected character '?'");
  }

  @Test
  void extreme_nesting_is_refused_instead_of_overflowing_the_stack() {
    assertThatThrownBy(() -> parse("[".repeat(100_000)))
        .isInstanceOf(SolAssetException.class)
        .hasMessageContaining("nested levels");
    assertThat(parse("[".repeat(150) + "]".repeat(150))).isInstanceOf(JsonArray.class);
  }

  private static JsonValue parse(final String text) {
    return JsonReader.parse("test.json", text);
  }
}
