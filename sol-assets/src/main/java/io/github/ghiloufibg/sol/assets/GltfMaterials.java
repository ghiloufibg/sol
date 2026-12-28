package io.github.ghiloufibg.sol.assets;

import io.github.ghiloufibg.sol.core.PackedImage;
import io.github.ghiloufibg.sol.math.Vec3;
import io.github.ghiloufibg.sol.scene.Material;
import io.github.ghiloufibg.sol.scene.Texture;
import io.github.ghiloufibg.sol.scene.Wrap;
import java.lang.System.Logger.Level;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates metallic-roughness materials into the simpler materials of Sól:
 *
 * <ul>
 *   <li>transmission of at least one half: glass;
 *   <li>an emission without texture: a light source;
 *   <li>metallic value of at least one half: metal;
 *   <li>everything else: diffuse, with the 4% highlight of common materials.
 * </ul>
 *
 * <p>Metallic and roughness textures are replaced by their average, since a surface has a single
 * kind of material. Emissive textures, occlusion and transparency by alpha are ignored.
 */
final class GltfMaterials {

  private static final System.Logger LOGGER = System.getLogger(GltfMaterials.class.getName());
  private static final float DIELECTRIC_SPECULAR = 0.04f;
  private static final int CLAMP_TO_EDGE = 33071;
  private static final int MIRRORED_REPEAT = 33648;

  private final JsonNode root;
  private final GltfBuffers buffers;
  private final Map<Integer, PackedImage> images = new HashMap<>();
  private final Map<Integer, Texture> textures = new HashMap<>();
  private final Map<Integer, Material> materials = new HashMap<>();

  GltfMaterials(final JsonNode root, final GltfBuffers buffers) {
    this.root = root;
    this.buffers = buffers;
  }

  Material get(final JsonNode primitive) {
    if (primitive.find("material").isEmpty()) {
      return Material.DEFAULT;
    }
    final JsonNode material = primitive.follow(root, "material", "materials");
    return materials.computeIfAbsent(primitive.get("material").integer(), _ -> convert(material));
  }

  boolean isDoubleSided(final JsonNode primitive) {
    return primitive.find("material").isPresent()
        && primitive
            .follow(root, "material", "materials")
            .find("doubleSided")
            .map(n -> n.value().equals(new JsonValue.JsonBoolean(true)))
            .orElse(false);
  }

  private Material convert(final JsonNode material) {
    final float transmission =
        material
            .extension("KHR_materials_transmission")
            .map(e -> e.number("transmissionFactor", 0))
            .orElse(0f);
    if (transmission >= 0.5f) {
      return new Material.Glass(
          material.extension("KHR_materials_ior").map(e -> e.number("ior", 1.5f)).orElse(1.5f));
    }
    final Vec3 emission = material.vector("emissiveFactor", Vec3.ZERO);
    if (material.find("emissiveTexture").isPresent()) {
      LOGGER.log(Level.WARNING, "{0}: emissive texture ignored", material.path());
    } else if (emission.maxComponent() > 0) {
      final float strength =
          material
              .extension("KHR_materials_emissive_strength")
              .map(e -> e.number("emissiveStrength", 1))
              .orElse(1f);
      return new Material.Emissive(emission.scale(strength));
    }
    final Texture normalMap =
        material.find("normalTexture").map(this::texture).orElse(Texture.FLAT);
    return material
        .find("pbrMetallicRoughness")
        .map(pbr -> convertSurface(pbr, normalMap))
        .orElseGet(() -> surface(Vec3.ONE, Texture.WHITE, normalMap, 1, 1));
  }

  private Material convertSurface(final JsonNode pbr, final Texture normalMap) {
    final float[] factor =
        pbr.find("baseColorFactor").map(n -> n.floats(3)).orElse(new float[] {1, 1, 1});
    float metallic = pbr.number("metallicFactor", 1);
    float roughness = pbr.number("roughnessFactor", 1);
    if (pbr.find("metallicRoughnessTexture").isPresent()) {
      final PackedImage image = texture(pbr.get("metallicRoughnessTexture")).image();
      metallic *= average(image, 0);
      roughness *= average(image, 8);
    }
    return surface(
        new Vec3(factor[0], factor[1], factor[2]),
        pbr.find("baseColorTexture").map(this::texture).orElse(Texture.WHITE),
        normalMap,
        metallic,
        roughness);
  }

  private static Material surface(
      final Vec3 color,
      final Texture colorMap,
      final Texture normalMap,
      final float metallic,
      final float roughness) {
    if (metallic >= 0.5f) {
      return new Material.Metal(color, colorMap, normalMap, roughness);
    }
    final float alpha = Math.max(roughness * roughness, 0.03f);
    return new Material.Diffuse(
        color, colorMap, normalMap, DIELECTRIC_SPECULAR, Math.max(2 / (alpha * alpha) - 2, 1));
  }

  private static float average(final PackedImage image, final int shift) {
    long sum = 0;
    for (final int pixel : image.pixels()) {
      sum += pixel >> shift & 0xFF;
    }
    return (float) (sum / (255.0 * image.pixels().length));
  }

  private Texture texture(final JsonNode reference) {
    if (reference.integer("texCoord", 0) != 0) {
      LOGGER.log(Level.WARNING, "{0}: first texture coordinates used", reference.path());
    }
    final JsonNode texture = reference.follow(root, "index", "textures");
    return textures.computeIfAbsent(reference.get("index").integer(), _ -> load(texture));
  }

  private Texture load(final JsonNode texture) {
    final JsonNode image = texture.follow(root, "source", "images");
    final PackedImage pixels =
        images.computeIfAbsent(texture.get("source").integer(), _ -> decode(image));
    final boolean sampled = texture.find("sampler").isPresent();
    return new Texture(
        image.string("name", image.path()),
        pixels,
        sampled ? wrap(texture.follow(root, "sampler", "samplers"), "wrapS") : Wrap.REPEAT,
        sampled ? wrap(texture.follow(root, "sampler", "samplers"), "wrapT") : Wrap.REPEAT);
  }

  private PackedImage decode(final JsonNode image) {
    final byte[] content;
    if (image.find("uri").isPresent()) {
      content = buffers.resolve(image.get("uri"));
    } else {
      final ByteBuffer view = buffers.view(image.follow(root, "bufferView", "bufferViews"));
      content = new byte[view.remaining()];
      view.get(content);
    }
    return ImageFiles.decode(content, root.document() + ": " + image.path());
  }

  private static Wrap wrap(final JsonNode sampler, final String member) {
    return switch (sampler.integer(member, 0)) {
      case CLAMP_TO_EDGE -> Wrap.CLAMP;
      case MIRRORED_REPEAT -> Wrap.MIRROR;
      default -> Wrap.REPEAT;
    };
  }

  /** Names the extensions that the conversion above understands. */
  static List<String> supportedExtensions() {
    return List.of(
        "KHR_materials_transmission", "KHR_materials_ior", "KHR_materials_emissive_strength");
  }
}
