package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.SolAssetException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

/** Where an asset and the files it refers to are read from. */
@FunctionalInterface
public interface AssetSource {

  /**
   * Reads a file by its path relative to the main asset.
   *
   * @throws SolAssetException if the file is missing or unreadable
   */
  byte[] read(String relativePath);

  static AssetSource directory(final Path directory) {
    return relativePath -> readFile(directory.resolve(relativePath));
  }

  /** Reads class path resources next to {@code anchor}. */
  static AssetSource resources(final Class<?> anchor, final String directory) {
    return relativePath -> {
      final String name = directory + "/" + relativePath;
      try (InputStream stream = anchor.getResourceAsStream(name)) {
        if (stream == null) {
          throw new SolAssetException("Resource not found: " + name);
        }
        return stream.readAllBytes();
      } catch (final IOException e) {
        throw new SolAssetException("Cannot read resource " + name, e);
      }
    };
  }

  static byte[] readFile(final Path file) {
    try {
      return Files.readAllBytes(file);
    } catch (final NoSuchFileException e) {
      throw new SolAssetException("File not found: " + file, e);
    } catch (final IOException e) {
      throw new SolAssetException("Cannot read " + file, e);
    }
  }
}
