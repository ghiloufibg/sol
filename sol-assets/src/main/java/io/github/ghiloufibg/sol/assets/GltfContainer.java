package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.SolAssetException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * The two parts of a glTF asset: its description, and the binary chunk of a {@code .glb} file.
 *
 * @param binary empty when the asset has no binary chunk
 */
record GltfContainer(JsonNode root, byte[] binary) {

  private static final int MAGIC = 0x46546C67;
  private static final int JSON_CHUNK = 0x4E4F534A;
  private static final int BINARY_CHUNK = 0x004E4942;
  private static final int HEADER_LENGTH = 12;
  private static final int CHUNK_HEADER_LENGTH = 8;

  static GltfContainer read(final String name, final byte[] content) {
    final ByteBuffer buffer = ByteBuffer.wrap(content).order(ByteOrder.LITTLE_ENDIAN);
    if (content.length < 4 || buffer.getInt(0) != MAGIC) {
      return new GltfContainer(
          JsonNode.parse(name, new String(content, StandardCharsets.UTF_8)), new byte[0]);
    }
    if (content.length < HEADER_LENGTH + CHUNK_HEADER_LENGTH || buffer.getInt(4) != 2) {
      throw new SolAssetException(name + ": not a glTF 2.0 binary file");
    }
    buffer.position(HEADER_LENGTH);
    final byte[] json = readChunk(name, buffer, JSON_CHUNK);
    final byte[] binary =
        buffer.remaining() >= CHUNK_HEADER_LENGTH
            ? readChunk(name, buffer, BINARY_CHUNK)
            : new byte[0];
    return new GltfContainer(
        JsonNode.parse(name, new String(json, StandardCharsets.UTF_8)), binary);
  }

  private static byte[] readChunk(
      final String name, final ByteBuffer buffer, final int expectedType) {
    final int length = buffer.getInt();
    final int type = buffer.getInt();
    if (type != expectedType || length < 0 || length > buffer.remaining()) {
      throw new SolAssetException(name + ": corrupt or truncated glTF binary file");
    }
    final byte[] chunk = new byte[length];
    buffer.get(chunk);
    return chunk;
  }
}
