package io.github.ghiloufibg.sol.assets;

import java.util.List;
import java.util.Map;

/** A JSON document or a part of it. */
sealed interface JsonValue {

  record JsonObject(Map<String, JsonValue> members) implements JsonValue {}

  record JsonArray(List<JsonValue> elements) implements JsonValue {}

  record JsonString(String value) implements JsonValue {}

  record JsonNumber(double value) implements JsonValue {}

  record JsonBoolean(boolean value) implements JsonValue {}

  enum JsonNull implements JsonValue {
    NULL
  }
}
