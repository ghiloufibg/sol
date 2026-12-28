package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.core.SolAssetException;
import io.github.ghiloufibg.sol.core.SolImageException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** PNG and JPEG files, through the JDK's codecs. */
public final class ImageFiles {

  private ImageFiles() {}

  public static PackedImage read(final Path file) {
    return decode(AssetSource.readFile(file), file.toString());
  }

  public static PackedImage decode(final byte[] content, final String name) {
    final BufferedImage image;
    try {
      image = ImageIO.read(new ByteArrayInputStream(content));
    } catch (final IOException | RuntimeException e) {
      // Some JDK codecs throw unchecked exceptions on corrupt files.
      throw new SolAssetException("Cannot decode image " + name, e);
    }
    if (image == null) {
      throw new SolAssetException("Unknown image format: " + name);
    }
    final int width = image.getWidth();
    final int height = image.getHeight();
    return new PackedImage(width, height, image.getRGB(0, 0, width, height, null, 0, width));
  }

  public static void writePng(final PackedImage image, final Path file) {
    final BufferedImage target =
        new BufferedImage(image.width(), image.height(), BufferedImage.TYPE_INT_RGB);
    target.setRGB(0, 0, image.width(), image.height(), image.pixels(), 0, image.width());
    try {
      createParent(file);
      if (!ImageIO.write(target, "png", file.toFile())) {
        throw new SolImageException("No PNG encoder available");
      }
    } catch (final IOException e) {
      throw new SolImageException("Cannot write " + file, e);
    }
  }

  static void createParent(final Path file) throws IOException {
    final Path parent = file.toAbsolutePath().getParent();
    if (parent != null) {
      Files.createDirectories(parent);
    }
  }
}
