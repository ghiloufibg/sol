package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.assets.JsonValue.JsonArray;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonNumber;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonObject;
import io.github.ghiloufibg.sol.assets.JsonValue.JsonString;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.math.Vec3;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * Typed access to a JSON value which remembers its path, so that errors name the faulty member, as
 * in {@code model.gltf: meshes[2].primitives: missing}.
 */
record JsonNode(String document, String path, JsonValue value) {

  static JsonNode parse(final String document, final String text) {
    return new JsonNode(document, "", JsonReader.parse(document, text));
  }

  Optional<JsonNode> find(final String member) {
    if (!(value instanceof final JsonObject object)) {
      throw error("expected an object");
    }
    return Optional.ofNullable(object.members().get(member))
        .map(v -> new JsonNode(document, path.isEmpty() ? member : path + "." + member, v));
  }

  JsonNode get(final String member) {
    return find(member)
        .orElseThrow(
            () ->
                new JsonNode(document, path.isEmpty() ? member : path + "." + member, value)
                    .error("missing"));
  }

  /** The elements of an array member; empty when it is absent. */
  List<JsonNode> list(final String member) {
    return find(member).map(JsonNode::elements).orElse(List.of());
  }

  List<JsonNode> elements() {
    if (!(value instanceof final JsonArray array)) {
      throw error("expected an array");
    }
    return IntStream.range(0, array.elements().size())
        .mapToObj(i -> new JsonNode(document, path + "[" + i + "]", array.elements().get(i)))
        .toList();
  }

  /** The element of a top-level array designated by an index member of this object. */
  JsonNode follow(final JsonNode root, final String member, final String array) {
    final JsonNode reference = get(member);
    return reference.elementOf(root.list(array), array);
  }

  /** Uses this value as an index into a list. */
  JsonNode elementOf(final List<JsonNode> elements, final String array) {
    final int index = integer();
    if (index < 0 || index >= elements.size()) {
      throw error("%s %d does not exist (%d defined)".formatted(array, index, elements.size()));
    }
    return elements.get(index);
  }

  double number() {
    if (!(value instanceof final JsonNumber number)) {
      throw error("expected a number");
    }
    return number.value();
  }

  int integer() {
    final double number = number();
    if (number != Math.rint(number) || Math.abs(number) > Integer.MAX_VALUE) {
      throw error("expected an integer");
    }
    return (int) number;
  }

  String string() {
    if (!(value instanceof final JsonString string)) {
      throw error("expected a string");
    }
    return string.value();
  }

  float[] floats(final int count) {
    final List<JsonNode> elements = elements();
    if (elements.size() < count) {
      throw error("expected %d numbers, got %d".formatted(count, elements.size()));
    }
    final float[] result = new float[count];
    for (int i = 0; i < count; i++) {
      result[i] = (float) elements.get(i).number();
    }
    return result;
  }

  float number(final String member, final float fallback) {
    return find(member).map(n -> (float) n.number()).orElse(fallback);
  }

  int integer(final String member, final int fallback) {
    return find(member).map(JsonNode::integer).orElse(fallback);
  }

  String string(final String member, final String fallback) {
    return find(member).map(JsonNode::string).orElse(fallback);
  }

  Vec3 vector(final String member, final Vec3 fallback) {
    return find(member).map(n -> n.floats(3)).map(v -> new Vec3(v[0], v[1], v[2])).orElse(fallback);
  }

  Optional<JsonNode> extension(final String extension) {
    return find("extensions").flatMap(e -> e.find(extension));
  }

  SolAssetException error(final String problem) {
    return new SolAssetException(
        "%s: %s: %s".formatted(document, path.isEmpty() ? "document" : path, problem));
  }
}
