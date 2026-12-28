package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Texture;
import io.github.ghiloufibg.sol.scene.Wrap;
import java.util.HashMap;
import java.util.Map;

/**
 * Material files of OBJ models, with the common physically based extensions.
 *
 * <p>An emission ({@code Ke}) makes a light, illumination models 4, 6 and 7 make glass, a metallic
 * value ({@code Pm}) of at least one half makes a metal, and everything else is diffuse.
 */
final class MtlLoader {

  private final AssetSource source;
  private final Map<String, Texture> textures = new HashMap<>();
  private final Map<String, Material> materials = new HashMap<>();

  private MtlLoader(final AssetSource source) {
    this.source = source;
  }

  static Map<String, Material> load(final AssetSource source, final String file) {
    final MtlLoader loader = new MtlLoader(source);
    loader.read(new LineReader(file, source.read(file)));
    return Map.copyOf(loader.materials);
  }

  private void read(final LineReader reader) {
    Definition current = null;
    while (reader.advance()) {
      if (reader.keyword().equals("newmtl")) {
        store(current);
        current = new Definition(reader.rest());
      } else if (current == null) {
        throw reader.error("'%s' appears before any 'newmtl'".formatted(reader.keyword()));
      } else {
        current.set(reader);
      }
    }
    store(current);
  }

  private void store(final Definition definition) {
    if (definition != null) {
      materials.put(definition.name, definition.toMaterial());
    }
  }

  private Texture texture(final String file) {
    return textures.computeIfAbsent(
        file,
        name ->
            new Texture(
                name, ImageFiles.decode(source.read(name), name), Wrap.REPEAT, Wrap.REPEAT));
  }

  private final class Definition {

    private final String name;
    private Vec3 diffuse = Vec3.splat(0.7f);
    private Vec3 emission = Vec3.ZERO;
    private Texture diffuseMap = Texture.WHITE;
    private Texture normalMap = Texture.FLAT;
    private float specular;
    private float shininess = 1;
    private float refraction = 1.5f;
    private float metallic;
    private float roughness = 0.5f;
    private int illumination = 2;

    private Definition(final String name) {
      this.name = name;
    }

    private void set(final LineReader reader) {
      switch (reader.keyword()) {
        case "Kd" -> diffuse = reader.color();
        case "Ks" -> specular = reader.color().maxComponent();
        case "Ke" -> emission = reader.color();
        case "Ns" -> shininess = Math.max(reader.number(0), 1);
        case "Ni" -> refraction = reader.number(0);
        case "Pm" -> metallic = reader.number(0);
        case "Pr" -> roughness = reader.number(0);
        case "illum" -> illumination = reader.integer(reader.argument(0));
        case "map_Kd" -> diffuseMap = texture(reader.lastArgument());
        case "norm" -> normalMap = texture(reader.lastArgument());
        default -> {
          // Other statements describe effects that neither renderer has.
        }
      }
    }

    private Material toMaterial() {
      if (emission.maxComponent() > 0) {
        return new Material.Emissive(emission);
      }
      if (illumination == 4 || illumination == 6 || illumination == 7) {
        return new Material.Glass(refraction);
      }
      return metallic >= 0.5f
          ? new Material.Metal(diffuse, diffuseMap, normalMap, roughness)
          : new Material.Diffuse(diffuse, diffuseMap, normalMap, specular, shininess);
    }
  }
}
