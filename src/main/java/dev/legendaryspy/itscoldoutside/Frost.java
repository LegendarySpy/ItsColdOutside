package dev.legendaryspy.itscoldoutside;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Winter looks for leaves, plants and soil. A multiply tint can only darken, so a green texture can
 * never be tinted white. Instead every block texture gets a winter copy at load, and models swap to
 * those copies where snow reaches them: leaves get a whitened copy their tint colors back in, plants
 * a copy in final winter colors with snow resting on their tops, and ground a cover of snow.
 * Leaves holding real snow also get clumps hanging over their sides. Everything is generated from
 * the active resource packs, so it follows any pack, mod or future block.
 */
public final class Frost {
  public static final Identifier TYPE = Identifier.parse("itscoldoutside:frosted");
  /** Clump sprites come in four depths of snow, each in several random shapes. */
  static final int DEPTHS = 4, SHAPES = 8;
  private static final Identifier SNOW = Identifier.withDefaultNamespace("block/snow");
  private static final Identifier SNOWY_SIDE = Identifier.withDefaultNamespace("block/grass_block_snow");
  private static final Identifier DIRT = Identifier.withDefaultNamespace("block/dirt");
  private static final Direction[] SIDES = {
    Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
  };

  /** itscoldoutside:block/frosted/minecraft/oak_leaves for minecraft:block/oak_leaves. */
  static Identifier frosted(Identifier texture) {
    return generated("frosted", texture);
  }

  /**
   * The winter copy for the top piece of a stack, like the last block of sugar cane, where stems
   * that would run on into the block above end in snow instead.
   */
  static Identifier capped(Identifier texture) {
    return generated("capped", texture);
  }

  /** The side of soil at the waterline: a thin lip of snow on what stands clear of the water. */
  static Identifier shore(Identifier texture) {
    return generated("shore", texture);
  }

  /** Ground under snow: the top of grass, podzol and soil. */
  static Identifier covered(Identifier texture) {
    return generated("covered", texture);
  }

  /** The top face of a plant at the top of its stack, like a cactus, under a cover of snow. */
  static Identifier roof(Identifier texture) {
    return generated("roof", texture);
  }

  private static Identifier generated(String kind, Identifier texture) {
    var path = texture.getPath();
    return Identifier.fromNamespaceAndPath(
        "itscoldoutside",
        "block/"
            + kind
            + "/"
            + texture.getNamespace()
            + "/"
            + (path.startsWith("block/") ? path.substring(6) : path));
  }

  static Identifier clumps(int depth, int shape) {
    return Identifier.fromNamespaceAndPath("itscoldoutside", "block/snow_clumps_" + depth + "_" + shape);
  }

  public record Source() implements SpriteSource {
    public static final MapCodec<Source> CODEC = MapCodec.unit(new Source());

    public void run(ResourceManager resources, Output output) {
      var snow = Flakes.read(resources);
      var fringe = Fringe.read(resources);
      var lip = fringe == null ? null : fringe.thin();
      var soils = named(Snowscape.Look.SOIL, "");
      var grounds = named(null, "_top");
      grounds.addAll(named(null, ""));
      grounds.addAll(soils);
      grounds.addAll(named(Snowscape.Look.SOIL, "_top"));
      var leaves = named(Snowscape.Look.LEAVES, "");
      var files = resources.listResources("textures/block", f -> f.getPath().endsWith(".png"));
      for (var file : files.entrySet()) {
        var texture = TEXTURE_ID_CONVERTER.fileToId(file.getKey());
        var resource = file.getValue();
        int seed = texture.hashCode();
        if (torch(texture))
          generate(output, burnt(texture), resource, image -> image.mappedCopy(Frost::charred));
        // Leaves keep their own look; their tint still decides how white they turn.
        if (leaves.contains(texture)) {
          generate(output, frosted(texture), resource, image -> image.mappedCopy(Frost::whiten));
          continue;
        }
        if (grounds.contains(texture)) {
          generate(output, covered(texture), resource, image -> opaque(image) ? covered(image, snow) : null);
          if (fringe != null && soils.contains(texture)) {
            generate(output, capped(texture), resource, image -> opaque(image) ? fringe.on(image) : null);
            generate(output, shore(texture), resource, image -> opaque(image) ? lip.on(image) : null);
          }
          continue;
        }
        generate(output, frosted(texture), resource, image -> winter(image, snow, seed, false));
        generate(
            output,
            capped(texture),
            resource,
            image -> stacks(image) ? winter(image, snow, seed, true) : null);
        if (texture.getPath().endsWith("_top"))
          generate(
              output,
              roof(texture),
              resource,
              image -> opaque(image) || stacks(image) ? null : covered(image, snow));
      }
      for (int d = 0; d < DEPTHS; d++)
        for (int v = 0; v < SHAPES; v++) {
          var id = clumps(d, v);
          int depth = d, shape = v;
          output.add(id, loader -> sprite(id, clumps(snow, depth, shape)));
        }
    }

    public MapCodec<Source> codec() {
      return CODEC;
    }
  }

  /**
   * Textures named after blocks of a winter look, or with {@code look} null after ground with a
   * snowy variant, plus {@code suffix}. Found by that naming convention since models aren't loaded
   * yet; a block named otherwise gets the look of a plant, or for ground plain snow.
   */
  private static Set<Identifier> named(Snowscape.Look look, String suffix) {
    var colors = Minecraft.getInstance().getBlockColors();
    var named = new HashSet<Identifier>();
    for (var block : BuiltInRegistries.BLOCK) {
      var state = block.defaultBlockState();
      if (look == null
          ? state.hasProperty(BlockStateProperties.SNOWY)
          : Snowscape.look(state, colors) == look)
        named.add(BuiltInRegistries.BLOCK.getKey(block).withPath(p -> "block/" + p + suffix));
    }
    return named;
  }

  /** Adds a sprite painted from a pack texture, or none if {@code paint} returns null. */
  private static void generate(
      SpriteSource.Output output,
      Identifier id,
      Resource file,
      Function<NativeImage, NativeImage> paint) {
    output.add(
        id,
        loader -> {
          try (var in = file.open();
              var image = NativeImage.read(in)) {
            // Animated textures keep their plain look rather than show a stretched strip.
            if (image.getWidth() != image.getHeight()) return null;
            var painted = paint.apply(image);
            return painted == null ? null : sprite(id, painted);
          } catch (Exception e) {
            return null;
          }
        });
  }

  private static SpriteContents sprite(Identifier id, NativeImage image) {
    return new SpriteContents(id, new FrameSize(image.getWidth(), image.getHeight()), image);
  }

  /** The pack's snow texture, read once and sampled wherever snow is painted. */
  private record Flakes(int size, int[] argb) {
    static Flakes read(ResourceManager resources) {
      try (var in = resources.open(SpriteSource.TEXTURE_ID_CONVERTER.idToFile(SNOW));
          var image = NativeImage.read(in)) {
        return new Flakes(image.getWidth(), image.getPixels());
      } catch (Exception e) {
        return new Flakes(1, new int[] {0xfff7fefe});
      }
    }

    int at(int x, int y) {
      return argb[y % size * size + x % size] | 0xff000000;
    }
  }

  /**
   * Leaves frost: green pixels lift toward white and keep only a trace of their color, while other
   * hues stay close to themselves. Grey textures meant for tinting simply lift and the tint decides
   * their color.
   */
  private static int whiten(int pixel) {
    int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
    float lum = (r + g + b) / 3f;
    float green = Math.clamp((g - Math.max(r, b)) / 30f, 0, 1);
    float lift = Mth.lerp(green, .8f, .42f), keep = Mth.lerp(green, .7f, .3f);
    float v = 255 * (1 - (1 - lum / 255) * lift);
    return pixel & 0xff000000
        | channel(v, r - lum, keep) << 16
        | channel(v, g - lum, keep) << 8
        | channel(v, b - lum, keep);
  }

  private static int channel(float base, float chroma, float keep) {
    return Math.clamp(Math.round(base + chroma * keep), 0, 255);
  }

  private static boolean opaque(NativeImage image) {
    for (int p : image.getPixels()) if (p >>> 24 != 255) return false;
    return true;
  }

  /** Whether a texture is a cutout with stems running off its top and bottom, to stack on itself. */
  private static boolean stacks(NativeImage image) {
    if (opaque(image)) return false;
    var solid = texels(image);
    int last = solid.length - 1;
    for (int x = 0; x <= last; x++) if (solid[0][x] && solid[last][x]) return true;
    return false;
  }

  /** Which texels of a 16-texel grid are drawn, at any pack resolution. */
  private static boolean[][] texels(NativeImage image) {
    int size = image.getWidth(), grid = size % 16 == 0 ? 16 : size, scale = size / grid;
    var solid = new boolean[grid][grid];
    for (int y = 0; y < grid; y++)
      for (int x = 0; x < grid; x++)
        solid[y][x] = image.getPixel(x * scale + scale / 2, y * scale + scale / 2) >>> 24 != 0;
    return solid;
  }

  /** A fixed random number in [0, 1) per texel and purpose, so every load paints the same. */
  private static float roll(int seed, int x, int y, int salt) {
    return (HashCommon.murmurHash3(seed + 31 * (x + 31 * (y + 31 * salt))) >>> 8) / (float) (1 << 24);
  }

  /**
   * A plant in winter, in its final colors since its tint is dropped. Grey textures made for a biome
   * tint take the cold green of snowy biomes, as do the greens of colored textures, while berries,
   * petals and caps keep their color, only a little dimmed. Snow then settles on whatever faces open
   * sky: a flake on each tip, a thicker layer with a shaded underside on flatter tops, most of all on
   * grasses and ferns. A plant standing on the ground sits in a shallow drift. With {@code top},
   * stems running off the top edge are capped too, and some of their snow runs down.
   */
  private static NativeImage winter(NativeImage image, Flakes snow, int seed, boolean top) {
    boolean grey = grey(image);
    var out = image.mappedCopy(grey ? Frost::tinted : Frost::cold);
    var solid = texels(image);
    int grid = solid.length, scale = image.getWidth() / grid;
    // Snow falls straight down, so each column holds it only on its highest texel.
    var surface = new int[grid];
    for (int x = 0; x < grid; x++) {
      surface[x] = grid;
      if (solid[0][x] && solid[grid - 1][x] && !top) continue; // Runs on into the block above.
      for (int y = 0; y < grid; y++)
        if (solid[y][x]) {
          surface[x] = y;
          break;
        }
    }
    var mask = new byte[grid][grid]; // 1 for snow, 2 for its shaded underside, 3 for a drift.
    boolean stack = false;
    for (int x = 0; x < grid; x++) stack |= solid[0][x] && solid[grid - 1][x];
    for (int x = 0; x < grid && !stack; x++) {
      if (!solid[grid - 1][x]) continue;
      int height = 1 + (roll(seed, x, 0, 5) < .5f ? 1 : 0) + (roll(seed, x, 0, 6) < .2f ? 1 : 0);
      for (int y = grid - height; y < grid; y++) if (solid[y][x]) mask[y][x] = 3;
    }
    for (int x = 0; x < grid; x++) {
      int y = surface[x];
      if (y == grid) continue;
      int left = x > 0 ? surface[x - 1] : grid, right = x < grid - 1 ? surface[x + 1] : grid;
      boolean flat = Math.abs(y - left) <= 1 || Math.abs(y - right) <= 1;
      // A stem's cut top is always capped; elsewhere some tips stay bare.
      boolean stem = top && y == 0;
      if (!stem && roll(seed, x, y, 0) < (flat ? .12f : .3f) * (grey ? .35f : 1)) continue;
      // Petals, berries and caps hold only a thin line, so their color still shows.
      int below = image.getPixel(x * scale + scale / 2, y * scale + scale / 2);
      boolean bright = chroma(below) >= 48 && (below >> 8 & 255) <= Math.max(below >> 16 & 255, below & 255);
      int depth = 1 + (flat && !bright && roll(seed, x, y, 1) < (grey ? .65f : .45f) ? 1 : 0);
      if (stem && roll(seed, x, y, 2) < .35f) depth += 1 + (int) (roll(seed, x, y, 3) * 2);
      for (int i = 0; i < depth && y + i < grid && solid[y + i][x]; i++) mask[y + i][x] = 1;
    }
    for (int y = 1; y < grid; y++)
      for (int x = 0; x < grid; x++)
        if (mask[y][x] == 1 && mask[y - 1][x] != 0 && (y == grid - 1 || mask[y + 1][x] == 0))
          mask[y][x] = 2;
    for (int y = 0; y < out.getHeight(); y++)
      for (int x = 0; x < out.getWidth(); x++) {
        int m = mask[y / scale][x / scale], p = out.getPixel(x, y);
        if (m == 0 || p >>> 24 == 0) continue;
        int flake =
            m == 3
                ? ARGB.multiply(snow.at(x, y), Snowscape.DUSTING)
                : m == 2 ? shade(snow.at(x, y), .8f) : snow.at(x, y);
        out.setPixel(x, y, p & 0xff000000 | flake & 0xffffff);
      }
    return out;
  }

  private static int chroma(int p) {
    int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
    return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
  }

  /** What the winter tint would make of a grey texture. */
  private static int tinted(int pixel) {
    return ARGB.multiply(pixel, Snowscape.WINTER_GREEN);
  }

  /**
   * Greens keep their own hue, so bamboo stays bamboo and cactus cactus, but frost over: less color,
   * a cooler cast and a lift toward white. Other hues lose a little color and warmth.
   */
  private static int cold(int pixel) {
    int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
    float lum = (r + g + b) / 3f, green = Math.clamp((g - Math.max(r, b)) / 30f, 0, 1);
    return pixel & 0xff000000
        | cold(lum, r, .9f, .93f, green) << 16
        | cold(lum, g, .92f, .97f, green) << 8
        | cold(lum, b, .97f, 1.05f, green);
  }

  private static int cold(float lum, int c, float dim, float cool, float green) {
    float kept = (lum + (c - lum) * .9f) * dim, frost = (lum + (c - lum) * .5f) * cool;
    return Math.clamp(Math.round(Mth.lerp(green, kept, frost + (255 - frost) * .2f)), 0, 255);
  }

  /**
   * Ground under snow, seen from above: the pack's snow, a shade cooler than a real snow block, with
   * a faint ghost of the ground beneath it. Its color tells grass from dirt from podzol, and its
   * pattern, darkest where the ground is darkest, tells dirt from coarse dirt, without ever breaking
   * through as bare patches. Grey textures made for a biome tint show the winter green.
   */
  private static NativeImage covered(NativeImage image, Flakes snow) {
    var under = image.mappedCopy(grey(image) ? Frost::tinted : p -> p);
    var lums = under.getPixels();
    for (int i = 0; i < lums.length; i++) lums[i] = lum(lums[i]);
    var sorted = lums.clone();
    Arrays.sort(sorted);
    int size = under.getWidth();
    for (int y = 0; y < size; y++)
      for (int x = 0; x < size; x++) {
        // How many pixels are darker, by binary search for the first of equal brightness.
        int at = Arrays.binarySearch(sorted, lums[y * size + x]);
        while (at > 0 && sorted[at - 1] == sorted[at]) at--;
        float light = at / (float) sorted.length;
        int cover = ARGB.multiply(snow.at(x, y), Snowscape.DUSTING);
        int p = under.getPixel(x, y);
        under.setPixel(x, y, p & 0xff000000 | ARGB.srgbLerp(.1f + .08f * (1 - light), cover, p) & 0xffffff);
      }
    return under;
  }

  private static int lum(int p) {
    return (p >> 16 & 255) + (p >> 8 & 255) + (p & 255);
  }

  private static boolean grey(NativeImage image) {
    for (int p : image.getPixels()) if (p >>> 24 != 0 && chroma(p) >= 16) return false;
    return true;
  }

  /**
   * The side of soil under snow: vanilla draws snowy grass with a fringe of snow along the top of
   * its dirt side, so the same fringe, found where the pack's snowy side differs from its dirt, goes
   * on top of any soil's own side.
   */
  private record Fringe(int size, int[] argb, boolean[][] mask) {
    static Fringe read(ResourceManager resources) {
      try (var a = resources.open(SpriteSource.TEXTURE_ID_CONVERTER.idToFile(SNOWY_SIDE));
          var b = resources.open(SpriteSource.TEXTURE_ID_CONVERTER.idToFile(DIRT));
          var side = NativeImage.read(a);
          var dirt = NativeImage.read(b)) {
        var mask = new boolean[16][16];
        int s = side.getWidth() / 16, d = dirt.getWidth() / 16;
        for (int y = 0; y < 16; y++)
          for (int x = 0; x < 16; x++) {
            int p = side.getPixel(x * s, y * s);
            mask[y][x] = p != dirt.getPixel(x * d, y * d) && lum(p) >= 3 * 0x90;
          }
        return new Fringe(side.getWidth(), side.getPixels(), mask);
      } catch (Exception e) {
        return null;
      }
    }

    /** Only the two pixels above a waterline: one all along, and a second where the fringe hangs low. */
    Fringe thin() {
      var hang = new int[16];
      int total = 0;
      for (int x = 0; x < 16; x++) {
        while (hang[x] < 16 && mask[hang[x]][x]) hang[x]++;
        total += hang[x];
      }
      var lip = new boolean[16][16];
      for (int x = 0; x < 16; x++) {
        lip[0][x] = true;
        lip[1][x] = hang[x] * 16 >= total;
      }
      return new Fringe(size, argb, lip);
    }

    NativeImage on(NativeImage image) {
      int size = image.getWidth();
      var out = image.mappedCopy(p -> p);
      for (int y = 0; y < size; y++)
        for (int x = 0; x < size; x++)
          if (mask[y * 16 / size][x * 16 / size])
            out.setPixel(x, y, argb[y * this.size / size * this.size + x * this.size / size]);
      return out;
    }
  }

  /**
   * Snow sitting on a leaf block, seen from the side: a lumpy rim along the top, rounded clumps
   * sagging below it and loose flecks caught lower in the leaves, with shaded undersides. Deeper
   * snow gives a thicker rim and longer, heavier clumps. Drawn on a 16-pixel grid so it matches
   * Minecraft's texel size at any pack resolution.
   */
  private static NativeImage clumps(Flakes snow, int depth, int shape) {
    var r = new Random(0x5eed + depth * 104729L + shape * 7919L);
    var mask = new boolean[16][16];
    // Rim wanders between a floor and ceiling that rise with depth, and meets neighbors at 1 + depth.
    int low = 1 + depth / 2, high = 2 + depth, edge = Math.min(high, 1 + depth), rim = edge;
    for (int x = 0; x < 16; x++) {
      if (x == 15) rim = edge;
      else if (x > 0) rim = Math.clamp(rim + r.nextInt(3) - 1, low, high);
      for (int y = 0; y < rim; y++) mask[y][x] = true;
    }
    // Clumps sag from the rim, slightly wider than tall; some trail a drip below.
    for (int i = 2 + depth + r.nextInt(3); i > 0; i--) {
      float cx = 1 + r.nextFloat() * 14, cy = low + 1 + r.nextFloat() * (2 + depth);
      float rad = .9f + depth * .25f + r.nextFloat() * 1.1f;
      for (int y = 0; y < 16; y++)
        for (int x = 0; x < 16; x++) {
          float dx = x + .5f - cx, dy = (y + .5f - cy) * 1.25f;
          if (dx * dx + dy * dy < rad * rad) mask[y][x] = true;
        }
      if (r.nextInt(3) == 0)
        for (int y = (int) (cy + rad), end = Math.min(15, y + 1 + r.nextInt(2)); y <= end; y++)
          mask[y][(int) cx] = true;
    }
    // Loose flecks lower down, some with a second pixel under them.
    for (int i = 2 + r.nextInt(3 + depth); i > 0; i--) {
      int x = r.nextInt(16), y = high + 2 + r.nextInt(6);
      if (y > 14) continue;
      mask[y][x] = true;
      if (r.nextBoolean()) mask[y + 1][x] = true;
    }
    int size = Math.max(16, snow.size()), scale = size / 16;
    var out = new NativeImage(size, size, true);
    for (int y = 0; y < size; y++)
      for (int x = 0; x < size; x++) {
        int px = x / scale, py = y / scale;
        if (!mask[py][px]) {
          out.setPixel(x, y, 0);
          continue;
        }
        int flake = snow.at(x, y);
        // The underside of each lump sits in shadow.
        boolean underside = py == 15 || !mask[py + 1][px];
        out.setPixel(x, y, underside && py > 0 ? shade(flake, .7f) : flake);
      }
    return out;
  }

  private static int shade(int pixel, float f) {
    int r = Math.round((pixel >> 16 & 255) * f), g = Math.round((pixel >> 8 & 255) * f);
    int b = Math.round((pixel & 255) * Math.min(1, f + .06f));
    return pixel & 0xff000000 | r << 16 | g << 8 | b;
  }

  /**
   * Wraps a model in its winter look, or returns it unchanged if there is nothing to change. {@code
   * lookup} resolves a texture to its baked sprite, or null when the atlas doesn't have it.
   */
  static BlockStateModel wrap(
      BlockStateModel model, Snowscape.Look look, Function<Identifier, Material.Baked> lookup) {
    var sprites = new LinkedHashMap<Identifier, TextureAtlasSprite>();
    for (var face : FACES) sprites.putAll(sprites(model, face));
    var from = new ArrayList<TextureAtlasSprite>();
    var to = new ArrayList<TextureAtlasSprite>();
    var capped = new ArrayList<TextureAtlasSprite>();
    var roofs = new ArrayList<TextureAtlasSprite>();
    var shores = new ArrayList<TextureAtlasSprite>();
    for (var sprite : sprites.entrySet()) {
      var key = sprite.getKey();
      var frost = lookup.apply(look == Snowscape.Look.SOIL ? covered(key) : frosted(key));
      if (frost == null) continue;
      var cap = look != Snowscape.Look.LEAVES ? lookup.apply(capped(key)) : null;
      var roof = look == Snowscape.Look.PLANT ? lookup.apply(roof(key)) : null;
      var shore = look == Snowscape.Look.SOIL ? lookup.apply(shore(key)) : null;
      from.add(sprite.getValue());
      to.add(frost.sprite());
      capped.add(cap == null ? null : cap.sprite());
      roofs.add(roof == null ? null : roof.sprite());
      shores.add(shore == null ? null : shore.sprite());
    }
    // Plants can still be muted without a winter copy; leaves and soil need theirs.
    if (from.isEmpty() && look != Snowscape.Look.PLANT) return model;
    var particle = lookup.apply(frosted(model.particleMaterial().sprite().contents().name()));
    var clumps = new Material.Baked[0];
    if (look == Snowscape.Look.LEAVES) {
      clumps = new Material.Baked[DEPTHS * SHAPES];
      for (int i = 0; i < clumps.length; i++)
        if ((clumps[i] = lookup.apply(clumps(i / SHAPES, i % SHAPES))) == null) {
          clumps = new Material.Baked[0];
          break;
        }
    }
    return new Model(
        model,
        look,
        from.toArray(TextureAtlasSprite[]::new),
        to.toArray(TextureAtlasSprite[]::new),
        capped.stream().anyMatch(Objects::nonNull) ? capped.toArray(TextureAtlasSprite[]::new) : null,
        roofs.stream().anyMatch(Objects::nonNull) ? roofs.toArray(TextureAtlasSprite[]::new) : null,
        shores.toArray(TextureAtlasSprite[]::new),
        particle,
        clumps);
  }

  /**
   * The covered top for ground with a snowy variant, from the top texture of its plain model, or
   * null if it has none.
   */
  static Material.Baked covered(BlockStateModel model, Function<Identifier, Material.Baked> lookup) {
    for (var top : sprites(model, Direction.UP).keySet()) return lookup.apply(covered(top));
    return null;
  }

  /** The texture a model draws underneath, or null if it has none: bare dirt, for snowy ground. */
  static Identifier bottom(BlockStateModel model) {
    for (var bottom : sprites(model, Direction.DOWN).keySet()) return bottom;
    return null;
  }

  /** Every texture a model draws on one face, across its random variants. */
  private static Map<Identifier, TextureAtlasSprite> sprites(BlockStateModel model, Direction face) {
    var sprites = new LinkedHashMap<Identifier, TextureAtlasSprite>();
    var parts = new ArrayList<BlockStateModelPart>();
    var random = RandomSource.create(0);
    for (int i = 0; i < 8; i++) model.collectParts(random, parts);
    for (var part : parts)
      for (var quad : part.getQuads(face)) {
        var sprite = quad.materialInfo().sprite();
        sprites.putIfAbsent(sprite.contents().name(), sprite);
      }
    return sprites;
  }

  private static final Direction[] FACES = {
    null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
  };

  /** itscoldoutside:block/burnt/minecraft/torch for minecraft:block/torch. */
  static Identifier burnt(Identifier texture) {
    return generated("burnt", texture);
  }

  /** Torches, not redstone ones, have a flame tip to char. */
  private static boolean torch(Identifier texture) {
    var path = texture.getPath();
    return path.endsWith("torch") && !path.contains("redstone");
  }

  /** Chars a torch's flame: anything that isn't the brown of the stick turns to a dark wick. */
  private static int charred(int pixel) {
    int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
    if (pixel >>> 24 == 0 || r >= g && g >= b && r < 200) return pixel;
    float v = 22 + .12f * (r + g + b) / 3;
    return pixel & 0xff000000 | (int) v << 16 | (int) (v * .94f) << 8 | (int) (v * .9f);
  }

  /** A torch's model, drawn with a charred tip while the blizzard has it burnt out. */
  static BlockStateModel charred(BlockStateModel model, Function<Identifier, Material.Baked> lookup) {
    var from = new ArrayList<TextureAtlasSprite>();
    var to = new ArrayList<TextureAtlasSprite>();
    for (var face : FACES)
      for (var sprite : sprites(model, face).entrySet()) {
        var burnt = lookup.apply(burnt(sprite.getKey()));
        if (burnt != null && !from.contains(sprite.getValue())) {
          from.add(sprite.getValue());
          to.add(burnt.sprite());
        }
      }
    if (from.isEmpty()) return model;
    var a = from.toArray(TextureAtlasSprite[]::new);
    var b = to.toArray(TextureAtlasSprite[]::new);
    return new WrapperBlockStateModel(model) {
      @Override
      public Object createGeometryKey(
          BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        return null;
      }

      @Override
      public void emitQuads(
          QuadEmitter emitter,
          BlockAndTintGetter level,
          BlockPos pos,
          BlockState state,
          RandomSource random,
          Predicate<Direction> cull) {
        boolean out = level != null && Embers.burnt(Snowscape.chunk(pos), pos);
        // Vanilla shades every side of a torch as if lit from above, so it glows even unlit.
        if (out) emitter.pushTransform(q -> {
          remap(q, a, b, false);
          q.shadeDirectionOverride(null);
          q.emissive(false);
          return true;
        });
        super.emitQuads(emitter, level, pos, state, random, cull);
        if (out) emitter.popTransform();
      }
    };
  }

  /** Moves a quad from whichever sprite in from it uses onto the matching sprite in onto. */
  private static boolean remap(
    MutableQuadView q, TextureAtlasSprite[] from, TextureAtlasSprite[] onto, boolean mirror) {
    float u = (q.u(0) + q.u(1) + q.u(2) + q.u(3)) / 4, v = (q.v(0) + q.v(1) + q.v(2) + q.v(3)) / 4;
    for (int k = 0; k < from.length; k++) {
      var a = from[k];
      if (u < a.getU0() || u > a.getU1() || v < a.getV0() || v > a.getV1()) continue;
      var b = onto[k];
      if (b == null) return false;
      float su = (b.getU1() - b.getU0()) / (a.getU1() - a.getU0());
      float sv = (b.getV1() - b.getV0()) / (a.getV1() - a.getV0());
      float low = Math.min(Math.min(q.u(0), q.u(1)), Math.min(q.u(2), q.u(3)));
      float high = Math.max(Math.max(q.u(0), q.u(1)), Math.max(q.u(2), q.u(3)));
      boolean flip = mirror && high - low > (a.getU1() - a.getU0()) * .99f;
      for (int i = 0; i < 4; i++) {
        float du = (q.u(i) - a.getU0()) * su;
        q.uv(i, flip ? b.getU1() - du : b.getU0() + du, b.getV0() + (q.v(i) - a.getV0()) * sv);
      }
      return true;
    }
    return false;
  }

  /**
   * Draws a block in its winter look by swapping its textures for their winter copies. Leaves keep
   * their tint, which brings back a cold color; plants drop it, since their copies already carry
   * their winter colors; soil swaps its top for snow and its sides for a fringe of it. Below the swap, a plant's tint and a muted vertex
   * color carry the gradient instead.
   */
  private static final class Model extends WrapperBlockStateModel {
    private final Snowscape.Look look;
    // Capped copies and roofs, null where a texture has none. Sides at the top of a stack use tops,
    // falling back to the plain copy; top faces there use ups, a roof or else the capped copy.
    private final TextureAtlasSprite[] from, to, capped, tops, ups, shores;
    private final Material.Baked particle;
    private final Material.Baked[] clumps;

    Model(
        BlockStateModel model,
        Snowscape.Look look,
        TextureAtlasSprite[] from,
        TextureAtlasSprite[] to,
        TextureAtlasSprite[] capped,
        TextureAtlasSprite[] roofs,
        TextureAtlasSprite[] shores,
        Material.Baked particle,
        Material.Baked[] clumps) {
      super(model);
      this.look = look;
      this.from = from;
      this.to = to;
      this.capped = capped;
      this.shores = shores;
      tops = capped == null ? null : capped.clone();
      if (tops != null) for (int k = 0; k < tops.length; k++) if (tops[k] == null) tops[k] = to[k];
      ups = roofs == null ? capped : roofs.clone();
      if (roofs != null && capped != null)
        for (int k = 0; k < ups.length; k++) if (ups[k] == null) ups[k] = capped[k];
      this.particle = particle;
      this.clumps = clumps;
    }

    @Override
    public Object createGeometryKey(
        BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
      // Geometry depends on the surroundings, so it can't be shared, except deep in the ground.
      return look == Snowscape.Look.SOIL && level != null && Snowscape.buried(level, pos)
          ? super.createGeometryKey(level, pos, state, random)
          : null;
    }

    @Override
    public void emitQuads(
        QuadEmitter emitter,
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        Predicate<Direction> cull) {
      float snow = level == null ? 0 : Snowscape.cover(level, pos, state, look);
      boolean swap = from.length > 0 && Snowscape.swaps(look, snow, pos);
      int muted = Snowscape.shade(look, snow);
      if (!swap && muted == -1) {
        super.emitQuads(emitter, level, pos, state, random, cull);
        return;
      }
      // The top of a stack, like the last block of sugar cane or bamboo, wears a cap of snow.
      boolean top =
          swap
              && look == Snowscape.Look.PLANT
              && ups != null
              && !level.getBlockState(pos.above()).is(state.getBlock());
      // Half the plants show their copy mirrored, so their snow never lines up in rows. By column,
      // so stacked pieces agree.
      boolean mirror = (Mth.getSeed(pos.getX(), 0, pos.getZ()) & 64) != 0;
      emitter.pushTransform(
          q -> {
            switch (look) {
              case LEAVES -> remap(q, to, false);
              case SOIL -> {
                if (q.lightFace() == Direction.UP) remap(q, to, false);
                else if (capped != null && q.lightFace() != Direction.DOWN) {
                  if (!Snowscape.wet(level, pos, q.lightFace())) remap(q, capped, false);
                  else if (Snowscape.shore(level, pos, q.lightFace())) remap(q, shores, false);
                }
              }
              case PLANT -> {
                // Flat plants like lily pads stay tinted: snow along a texture's top edge would
                // lie on just one side of them.
                boolean flat = q.lightFace().getAxis() == Direction.Axis.Y;
                if (swap && !flat && remap(q, top && tops != null ? tops : to, mirror))
                  q.tintIndex(-1);
                else if (top && q.lightFace() == Direction.UP && remap(q, ups, false))
                  q.tintIndex(-1);
                else if (q.tintIndex() == -1) q.color(muted, muted, muted, muted);
              }
            }
            return true;
          });
      super.emitQuads(emitter, level, pos, state, random, cull);
      emitter.popTransform();
      if (look == Snowscape.Look.LEAVES && clumps.length > 0) clumps(emitter, level, pos, cull);
    }

    /** Snow lying on top of leaves hangs over their open sides, heavier the deeper it is. */
    private void clumps(
        QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, Predicate<Direction> cull) {
      var above = level.getBlockState(pos.above());
      if (!above.is(BlockTags.SNOW)) return;
      int layers = above.getValueOrElse(SnowLayerBlock.LAYERS, 8);
      int depth = Math.min(DEPTHS - 1, (layers - 1) / 2);
      long seed = Mth.getSeed(pos);
      for (var side : SIDES) {
        if (cull.test(side)
            || level.getBlockState(pos.relative(side)).is(BlockTags.LEAVES)
            || Snowscape.wet(level, pos, side)) continue;
        int roll = (int) (seed >>> (side.ordinal() * 5) & 31);
        var clump = clumps[depth * SHAPES + roll % SHAPES];
        // A hair outside the leaf face so the two never flicker against each other.
        emitter.square(side, 0, 0, 1, 1, -.001f);
        // Mirrored half the time, doubling the shapes.
        emitter.materialBake(
            clump, MutableQuadView.BAKE_LOCK_UV | (roll >= 16 ? MutableQuadView.BAKE_FLIP_U : 0));
        emitter.color(-1, -1, -1, -1);
        emitter.tintIndex(-1);
        emitter.emit();
      }
    }

    /**
     * Moves a quad's UVs from its sprite to its winter copy, found by where the quad samples, and
     * tells whether it had one. Only quads showing the full width of their sprite can be mirrored.
     */
    private boolean remap(MutableQuadView q, TextureAtlasSprite[] onto, boolean mirror) {
      return Frost.remap(q, from, onto, mirror);
    }

    @Override
    public Material.Baked particleMaterial(
        BlockAndTintGetter level, BlockPos pos, BlockState state) {
      return particle != null
              && look != Snowscape.Look.SOIL
              && level != null
              && Snowscape.swaps(look, Snowscape.cover(level, pos, state, look), pos)
          ? particle
          : super.particleMaterial(level, pos, state);
    }
  }
}
