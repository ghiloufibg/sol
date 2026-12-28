package io.github.ghiloufibg.sol.assets;

import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** Reads the binary data of a glTF asset: buffers, views of them, and typed accessors. */
final class GltfBuffers {

  private static final int BYTE = 5120;
  private static final int UNSIGNED_BYTE = 5121;
  private static final int SHORT = 5122;
  private static final int UNSIGNED_SHORT = 5123;
  private static final int UNSIGNED_INT = 5125;
  private static final int FLOAT = 5126;

  private final AssetSource source;
  private final GltfContainer container;
  private final Map<Integer, byte[]> buffers = new HashMap<>();

  GltfBuffers(final AssetSource source, final GltfContainer container) {
    this.source = source;
    this.container = container;
  }

  /** Content of a file referred to by a URI, which may hold the data itself. */
  byte[] resolve(final JsonNode uri) {
    final String text = uri.string();
    if (!text.startsWith("data:")) {
      // Paths are percent-encoded, but '+' stands for itself.
      return source.read(URLDecoder.decode(text.replace("+", "%2B"), StandardCharsets.UTF_8));
    }
    final int comma = text.indexOf(',');
    if (comma < 0 || !text.substring(0, comma).endsWith(";base64")) {
      throw uri.error("unsupported data URI");
    }
    try {
      return Base64.getDecoder().decode(text.substring(comma + 1));
    } catch (final IllegalArgumentException e) {
      throw uri.error("invalid base64 data");
    }
  }

  /** The bytes of a buffer view. */
  ByteBuffer view(final JsonNode view) {
    final JsonNode buffer = view.follow(container.root(), "buffer", "buffers");
    final byte[] bytes = buffers.computeIfAbsent(view.get("buffer").integer(), _ -> load(buffer));
    final long offset = view.integer("byteOffset", 0);
    final long length = view.get("byteLength").integer();
    if (offset < 0 || length < 0 || offset + length > bytes.length) {
      throw view.error(
          "range %d..%d is outside of its buffer of %d bytes"
              .formatted(offset, offset + length, bytes.length));
    }
    return ByteBuffer.wrap(bytes, (int) offset, (int) length)
        .slice()
        .order(ByteOrder.LITTLE_ENDIAN);
  }

  private byte[] load(final JsonNode buffer) {
    final byte[] bytes = buffer.find("uri").map(this::resolve).orElse(container.binary());
    final int length = buffer.get("byteLength").integer();
    if (bytes.length < length) {
      throw buffer.error("expected %d bytes, got %d".formatted(length, bytes.length));
    }
    return bytes;
  }

  /** All the components of an accessor, one element after the other. */
  float[] floats(final JsonNode accessor, final int components) {
    final int count = checkedCount(accessor, components);
    final int type = accessor.get("componentType").integer();
    final boolean normalized =
        accessor
            .find("normalized")
            .map(n -> n.value().equals(new JsonValue.JsonBoolean(true)))
            .orElse(false);
    final float[] result = new float[count * components];
    if (accessor.find("bufferView").isPresent()) {
      final Elements elements = elements(accessor, accessor, count, components, type);
      for (int i = 0; i < result.length; i++) {
        result[i] = toFloat(elements.get(i / components, i % components), type, normalized);
      }
    }
    accessor
        .find("sparse")
        .ifPresent(sparse -> substitute(sparse, count, components, type, normalized, result));
    return result;
  }

  int[] integers(final JsonNode accessor) {
    final int count = checkedCount(accessor, 1);
    final int type = accessor.get("componentType").integer();
    final Elements elements = elements(accessor, accessor, count, 1, type);
    final int[] result = new int[count];
    for (int i = 0; i < count; i++) {
      final double value = elements.get(i, 0);
      if (type == FLOAT || value > Integer.MAX_VALUE) {
        throw accessor.error("invalid index " + value);
      }
      result[i] = (int) value;
    }
    return result;
  }

  private static int checkedCount(final JsonNode accessor, final int components) {
    final String type = accessor.get("type").string();
    final int actual =
        switch (type) {
          case "SCALAR" -> 1;
          case "VEC2" -> 2;
          case "VEC3" -> 3;
          case "VEC4" -> 4;
          default -> throw accessor.error("unsupported type " + type);
        };
    if (actual != components) {
      throw accessor.error("expected %d components, got %s".formatted(components, type));
    }
    final int count = accessor.get("count").integer();
    if (count < 0 || count > Integer.MAX_VALUE / 16) {
      throw accessor.error("invalid count " + count);
    }
    return count;
  }

  /** Replaces some elements, as described by a sparse accessor. */
  private void substitute(
      final JsonNode sparse,
      final int elementCount,
      final int components,
      final int type,
      final boolean normalized,
      final float[] target) {
    final int count = sparse.get("count").integer();
    final JsonNode indices = sparse.get("indices");
    final JsonNode values = sparse.get("values");
    final Elements positions =
        elements(indices, indices, count, 1, indices.get("componentType").integer());
    final Elements replacements = elements(values, values, count, components, type);
    for (int i = 0; i < count; i++) {
      final int index = (int) positions.get(i, 0);
      if (index < 0 || index >= elementCount) {
        throw sparse.error("element %d does not exist".formatted(index));
      }
      for (int c = 0; c < components; c++) {
        target[index * components + c] = toFloat(replacements.get(i, c), type, normalized);
      }
    }
  }

  private Elements elements(
      final JsonNode accessor,
      final JsonNode offsets,
      final int count,
      final int components,
      final int type) {
    final JsonNode view = accessor.follow(container.root(), "bufferView", "bufferViews");
    final ByteBuffer bytes = view(view);
    final int size = componentSize(accessor, type);
    final int stride = view.integer("byteStride", size * components);
    final int offset = offsets.integer("byteOffset", 0);
    final long end = count == 0 ? 0 : offset + (long) stride * (count - 1) + size * components;
    if (count < 0 || offset < 0 || stride < 0 || end > bytes.capacity()) {
      throw accessor.error(
          "needs %d bytes but its buffer view has %d".formatted(end, bytes.capacity()));
    }
    return new Elements(bytes, offset, stride, size, type);
  }

  private static int componentSize(final JsonNode accessor, final int type) {
    return switch (type) {
      case BYTE, UNSIGNED_BYTE -> 1;
      case SHORT, UNSIGNED_SHORT -> 2;
      case UNSIGNED_INT, FLOAT -> 4;
      default -> throw accessor.error("unknown component type " + type);
    };
  }

  private static float toFloat(final double value, final int type, final boolean normalized) {
    if (!normalized) {
      return (float) value;
    }
    return (float)
        switch (type) {
          case BYTE -> Math.max(value / 127, -1);
          case UNSIGNED_BYTE -> value / 255;
          case SHORT -> Math.max(value / 32767, -1);
          case UNSIGNED_SHORT -> value / 65535;
          default -> value;
        };
  }

  private record Elements(ByteBuffer bytes, int offset, int stride, int size, int type) {

    double get(final int element, final int component) {
      final int position = offset + element * stride + component * size;
      return switch (type) {
        case BYTE -> bytes.get(position);
        case UNSIGNED_BYTE -> bytes.get(position) & 0xFF;
        case SHORT -> bytes.getShort(position);
        case UNSIGNED_SHORT -> bytes.getShort(position) & 0xFFFF;
        case UNSIGNED_INT -> bytes.getInt(position) & 0xFFFFFFFFL;
        default -> bytes.getFloat(position);
      };
    }
  }
}
