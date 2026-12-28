package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.LinearImage;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.core.SolImageException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Portable float maps: raw, lossless linear RGB, with rows stored from bottom to top. */
public final class PfmFiles {

  private PfmFiles() {}

  public static void write(final LinearImage image, final Path file) {
    final byte[] header =
        "PF\n%d %d\n-1.0\n"
            .formatted(image.width(), image.height())
            .getBytes(StandardCharsets.US_ASCII);
    final int rowLength = image.width() * 3;
    final ByteBuffer buffer =
        ByteBuffer.allocate(header.length + image.data().length * Float.BYTES)
            .order(ByteOrder.LITTLE_ENDIAN)
            .put(header);
    for (int y = image.height() - 1; y >= 0; y--) {
      for (int i = 0; i < rowLength; i++) {
        buffer.putFloat(image.data()[y * rowLength + i]);
      }
    }
    try {
      ImageFiles.createParent(file);
      Files.write(file, buffer.array());
    } catch (final IOException e) {
      throw new SolImageException("Cannot write " + file, e);
    }
  }

  public static LinearImage read(final Path file) {
    final ByteBuffer buffer = ByteBuffer.wrap(AssetSource.readFile(file));
    if (!"PF".equals(nextToken(buffer))) {
      throw new SolAssetException(file + " is not a colour PFM file");
    }
    try {
      final int width = Integer.parseInt(nextToken(buffer));
      final int height = Integer.parseInt(nextToken(buffer));
      // The sign of the scale gives the byte order.
      final float scale = Float.parseFloat(nextToken(buffer));
      buffer.order(scale < 0 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
      return readPixels(buffer, new LinearImage(width, height), file);
    } catch (final NumberFormatException | SolImageException e) {
      throw new SolAssetException("Invalid PFM header in " + file, e);
    }
  }

  private static LinearImage readPixels(
      final ByteBuffer buffer, final LinearImage image, final Path file) {
    if (buffer.remaining() != image.data().length * Float.BYTES) {
      throw new SolAssetException(
          "%s holds %d bytes of pixels instead of %d"
              .formatted(file, buffer.remaining(), image.data().length * Float.BYTES));
    }
    final int rowLength = image.width() * 3;
    for (int y = image.height() - 1; y >= 0; y--) {
      for (int i = 0; i < rowLength; i++) {
        image.data()[y * rowLength + i] = buffer.getFloat();
      }
    }
    return image;
  }

  /** Reads a token and the single whitespace character that ends it. */
  private static String nextToken(final ByteBuffer buffer) {
    final StringBuilder token = new StringBuilder();
    while (buffer.hasRemaining()) {
      final char c = (char) buffer.get();
      if (Character.isWhitespace(c)) {
        break;
      }
      token.append(c);
    }
    return token.toString();
  }
}
