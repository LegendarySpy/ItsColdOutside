package dev.legendaryspy.itscoldoutside;

import dev.legendaryspy.itscoldoutside.mixin.BlockAtlas;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.*;
import net.fabricmc.fabric.api.tag.client.v1.ClientTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.*;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.*;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The Overworld always looks wintry. Ground with a snowy variant (grass, podzol, mycelium) draws
 * that variant, leaves turn white and plants frost, unless a roof, bright block light or a hot biome proves
 * otherwise. Purely visual: the world itself is never changed.
 */
public final class Snowscape {
  // Snow reaches through natural canopies, so trees and the forest floor are both white.
  private static final Heightmap.Types GROUND = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
  private static final BooleanProperty SNOWY = BlockStateProperties.SNOWY;
  private static final int SNOWY_LEAVES = 0xffe8eef2;
  // The cold blue-green of vanilla's snowy biomes, so plants look wintered rather than painted.
  static final int WINTER_GREEN = 0xff8fb0a2;
  // Cool grey that dims flowers, berries and mushrooms without hiding them.
  private static final int MUTED = 0xffa4adba;
  // Slightly cooler than real snow so a dusted grass block never passes for a snow block.
  static final int DUSTING = 0xffdfe9ec;
  private static final TagKey<Block> SNOWY_GROUND =
      TagKey.create(Registries.BLOCK, Identifier.parse("itscoldoutside:snowy_ground"));
  private static final Material SNOW = new Material(Identifier.withDefaultNamespace("block/snow"));
  private static final SimplexNoise patches = new SimplexNoise(new LegacyRandomSource(2412));
  private static final Map<BlockState, BlockStateModel> snowyModels = new ConcurrentHashMap<>();
  private static final Map<Block, Ground> grounds = new ConcurrentHashMap<>();

  /** Vanilla looks, for measuring what the winter looks cost. */
  static final boolean PLAIN = Boolean.getBoolean("itscoldoutside.plainLooks");

  static void register() {
    if (PLAIN) return;
    ModelLoadingPlugin.register(
        loader ->
            loader
                .modifyBlockModelAfterBake()
                .register(
                    (model, ctx) -> {
                      var state = ctx.state();
                      if (state.getBlock() instanceof TorchBlock)
                        return Frost.charred(model, id -> material(ctx.baker(), id));
                      if (state.getBlock() instanceof SnowLayerBlock) return new Layer(model);
                      if (!state.hasProperty(SNOWY)) {
                        var look = look(state, Minecraft.getInstance().getBlockColors());
                        return look == null
                            ? model
                            : Frost.wrap(model, look, id -> material(ctx.baker(), id));
                      }
                      if (state.getValue(SNOWY)) {
                        snowyModels.put(state, model);
                        return new Bare(model);
                      }
                      var baker = ctx.baker();
                      var covered = Frost.covered(model, id -> material(baker, id));
                      var soil = Frost.bottom(model);
                      var bare = soil == null ? null : material(baker, soil);
                      var shore = soil == null ? null : material(baker, Frost.shore(soil));
                      var ground =
                          new Ground(
                              model,
                              covered != null
                                  ? covered
                                  : baker.materials().get(SNOW, () -> "itscoldoutside:snowy_ground"),
                              covered != null,
                              bare,
                              shore == null ? bare : shore);
                      grounds.put(state.getBlock(), ground);
                      return ground;
                    }));
  }

  /** How a block wears winter; grass-like ground with a snowy variant is handled by Ground. */
  enum Look {
    LEAVES,
    PLANT,
    SOIL
  }

  /**
   * Leaves go white; anything that grows (by its vegetation class or its plant or grass map color)
   * frosts; natural ground without a snowy variant, from sand to stone, gets a frosted top. Its tag is
   * read from the installed mods, since models are baked before any world brings its own tags.
   */
  static Look look(BlockState state, BlockColors colors) {
    var block = state.getBlock();
    if (block instanceof LeavesBlock) return Look.LEAVES;
    var color = block.defaultMapColor();
    boolean tinted = !colors.getTintSources(state).isEmpty();
    // Untinted plants count too when they're plant-colored and not a full block: bamboo, cactus.
    if (block instanceof VegetationBlock
        || (color == MapColor.PLANT || color == MapColor.GRASS) && tinted
        || color == MapColor.PLANT && !state.isSolidRender()) return Look.PLANT;
    if (state.isSolidRender()
        && ClientTags.isInLocal(SNOWY_GROUND, block.builtInRegistryHolder().key())) return Look.SOIL;
    return null;
  }

  /**
   * A generated sprite, or null if the atlas didn't get it (an animated leaf, say). Checked first
   * because the baker logs every texture it can't find.
   */
  private static Material.Baked material(ModelBaker baker, Identifier id) {
    var materials = baker.materials();
    return ((BlockAtlas) materials).itscoldoutside$blockAtlas().getSprite(id) == null
        ? null
        : materials.get(new Material(id), () -> "itscoldoutside:frost");
  }

  public static LevelChunk chunk(BlockPos pos) {
    return Minecraft.getInstance()
        .level
        .getChunkSource()
        .getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
  }

  private static BiomeBlend blend(LevelChunk chunk) {
    return ((BiomeBlend.Source) chunk).itscoldoutside$blend(Minecraft.getInstance().level);
  }

  private static boolean overworld() {
    var level = Minecraft.getInstance().level;
    return level != null && level.dimension() == Level.OVERWORLD;
  }

  /** Snowy until proven otherwise: dusted at a snowiness of one half or more. */
  static boolean white(BlockAndTintGetter view, BlockPos pos) {
    return snowiness(view, pos) + jitter(pos) >= .5f;
  }

  /** A small fixed nudge per column so no edge runs in a clean line. */
  private static float jitter(BlockPos pos) {
    return ((Mth.getSeed(pos.getX(), 0, pos.getZ()) >>> 16 & 255) / 255f - .5f) * .2f;
  }

  /** Under a solid block, as nearly all stone is, so there's no need to look any further for snow. */
  static boolean buried(BlockAndTintGetter view, BlockPos pos) {
    return view.getBlockState(pos.above()).isSolidRender();
  }

  /** Snow reaching a block in a winter look: leaves and soil by their own spot, plants by their footing. */
  static float cover(BlockAndTintGetter view, BlockPos pos, BlockState state, Look look) {
    return switch (look) {
      case LEAVES -> snowiness(view, pos);
      case PLANT -> snowiness(view, footing(view, pos, state));
      case SOIL -> buried(view, pos) ? 0 : snowiness(view, pos);
    };
  }

  /**
   * Whether to draw the winter look. Leaves switch early, since their tint carries the gradient from
   * there; plants and soil switch where grass turns white, as their copies hold snow of their own.
   */
  static boolean swaps(Look look, float snow, BlockPos pos) {
    return snow > 0 && snow + jitter(pos) >= (look == Look.LEAVES ? .2f : .5f);
  }

  /** Vertex color for untinted plant quads short of the swap: muted petals, berries and caps. */
  static int shade(Look look, float snow) {
    return switch (look) {
      case LEAVES -> -1;
      case PLANT -> snow <= 0 ? -1 : ARGB.srgbLerp(.5f * ramp(snow), -1, MUTED);
      case SOIL -> -1;
    };
  }

  /**
   * How much snow reaches a block, 0 to 1. Every way of losing it fades out instead of stopping at a
   * line: frost drifts a few blocks under eaves, block light melts a soft ring, and the cover thins
   * in broad patches toward hot biomes.
   */
  static float snowiness(BlockAndTintGetter view, BlockPos pos) {
    if (!overworld() || submerged(view, pos)) return 0;
    var chunk = chunk(pos);
    if (chunk == null || !chunk.hasPrimedHeightmap(GROUND)) return 1;
    int x = pos.getX(), z = pos.getZ();
    float snow = roof(chunk, x, z) > pos.getY() ? eaves(chunk, pos) : 1;
    if (snow <= 0) return 0;
    snow *= 1 - Addons.warmth(Minecraft.getInstance().level, pos);
    if (snow <= 0) return 0;
    int light = view.getBrightness(LightLayer.BLOCK, pos.above());
    snow = Math.min(snow, Math.clamp((11.5f - light) / 4 + .5f, 0, 1));
    if (snow <= 0) return 0;
    var blend = blend(chunk);
    float cover = blend.ground(x, z);
    if (cover > .999f) return snow;
    // Broad patches with a ragged rim, so biome borders never look drawn with a ruler.
    float edge =
        .5f + .4f * patches.get(x * .045, z * .045) + .18f * patches.get(x * .21 + 91, z * .21);
    return Math.min(snow, Math.clamp((cover - edge) / .3f + .5f, 0, 1));
  }

  /** Snow melts into water, so nothing with water on top of it is ever white. */
  private static boolean submerged(BlockAndTintGetter view, BlockPos pos) {
    return wet(view, pos, Direction.UP);
  }

  /** Whether a face of a block touches water, which washes the snow off it. */
  static boolean wet(BlockAndTintGetter view, BlockPos pos, Direction face) {
    return view.getFluidState(pos.relative(face)).is(FluidTags.WATER);
  }

  /** Whether a wet side meets the water's surface, so its top edge stands clear of the water. */
  static boolean shore(BlockAndTintGetter view, BlockPos pos, Direction side) {
    return !view.getFluidState(pos.relative(side).above()).is(FluidTags.WATER);
  }

  /**
   * The highest block in a column that shelters what's below it. Stalks, posts and bars block
   * movement but don't cover anything, so bamboo, fences and the like are passed through, and so are
   * a tree's own branches: logs touching leaves that grew there.
   */
  private static int roof(LevelChunk chunk, int x, int z) {
    int y = chunk.getHeight(GROUND, x, z), floor = chunk.getMinY();
    var at = new BlockPos.MutableBlockPos(x, y, z);
    for (int i = 0; i < 64 && y > floor; i++, y--) {
      var state = chunk.getBlockState(at.setY(y));
      if (!state.isAir()
          && Block.isFaceFull(state.getCollisionShape(chunk, at), Direction.UP)
          && !(state.is(BlockTags.LOGS) && branch(at))) return y;
    }
    return y;
  }

  private static boolean branch(BlockPos log) {
    var level = Minecraft.getInstance().level;
    for (var side : Direction.values()) {
      var state = level.getBlockState(log.relative(side));
      if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT))
        return true;
    }
    return false;
  }

  /**
   * Frost under a roof, from .37 beside open sky down to nothing three blocks in. Anything buried
   * more than a few blocks under its own column (caves, the inside of hills) is skipped at once,
   * since that is most of the dirt and plants a chunk rebuild ever asks about.
   */
  private static float eaves(LevelChunk own, BlockPos pos) {
    if (roof(own, pos.getX(), pos.getZ()) - pos.getY() > 6) return 0;
    var level = Minecraft.getInstance().level;
    for (int d = 1; d <= 3; d++)
      for (int dx = -d; dx <= d; dx++)
        for (int dz = -d; dz <= d; dz++) {
          if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
          int x = pos.getX() + dx, z = pos.getZ() + dz;
          var chunk =
              x >> 4 == own.getPos().x() && z >> 4 == own.getPos().z()
                  ? own
                  : level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
          if (chunk != null && roof(chunk, x, z) <= pos.getY()) return .5f - .13f * d;
        }
    return 0;
  }

  /**
   * Bare ground near snow pales toward it so the edge blends. Snowy leaves fade to near white and
   * plants to a cold winter green, both by how much snow reaches them, so the change is a gradient.
   */
  private static int tint(BlockAndTintGetter view, BlockPos pos, BlockState state, int original) {
    if (!overworld()) return original;
    if (state.hasProperty(SNOWY))
      return ARGB.srgbLerp(.85f * Math.min(1, 2 * snowiness(view, pos)), original, DUSTING);
    if (state.is(BlockTags.LEAVES))
      return ARGB.srgbLerp(.85f * ramp(snowiness(view, pos)), original, SNOWY_LEAVES);
    return ARGB.srgbLerp(
        .8f * ramp(snowiness(view, footing(view, pos, state))), original, WINTER_GREEN);
  }

  /** Partial snow reads clearly: a third of full snow already looks half wintered. */
  private static float ramp(float snow) {
    return Math.min(1, 1.6f * snow);
  }

  /** Plants frost with the ground they stand on; climbing and floating ones with their own spot. */
  private static BlockPos footing(BlockAndTintGetter view, BlockPos pos, BlockState state) {
    boolean upper =
        state.getValueOrElse(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER)
            == DoubleBlockHalf.UPPER;
    var ground = (upper ? pos.below() : pos).below();
    return view.getBlockState(ground).isAir() ? pos : ground;
  }

  /** Wraps the tint of every leaf and plant so it frosts with the snow around it. */
  public static void frostTints(BlockColors colors) {
    if (PLAIN) return;
    for (var block : BuiltInRegistries.BLOCK) {
      var sources = colors.getTintSources(block.defaultBlockState());
      var look = look(block.defaultBlockState(), colors);
      if (sources.isEmpty() || look != Look.LEAVES && look != Look.PLANT) continue;
      colors.register(sources.stream().map(Snowscape::frosted).toList(), block);
    }
  }

  private static BlockTintSource frosted(BlockTintSource base) {
    return new BlockTintSource() {
      public int color(BlockState s) {
        return base.color(s);
      }

      public Set<Property<?>> relevantProperties() {
        return base.relevantProperties();
      }

      public int colorAsTerrainParticle(BlockState s, BlockAndTintGetter l, BlockPos p) {
        int original = base.colorAsTerrainParticle(s, l, p);
        if (l == null || p == null) return original;
        // Dusted ground breaks into snow, so it loses the grass tint entirely.
        if (s.hasProperty(SNOWY) && white(l, p)) return DUSTING;
        // A wintered plant breaks into its winter copy, which already holds its color.
        if (!s.is(BlockTags.LEAVES)
            && swaps(Look.PLANT, snowiness(l, footing(l, p, s)), p)) return -1;
        return tint(l, p, s, original);
      }

      public int colorInWorld(BlockState s, BlockAndTintGetter l, BlockPos p) {
        return tint(l, p, s, base.colorInWorld(s, l, p));
      }
    };
  }

  /**
   * Draws the block's own snowy variant wherever the ground counts as white. Vanilla only uses that
   * variant under a snow layer, so its top is bare and gets a cover of snow here: the block's own
   * covered top, turned per block like the plain top, or failing that the snow texture.
   */
  private static final class Ground extends WrapperBlockStateModel {
    private final Material.Baked snow;
    private final boolean covered;
    private final Material.Baked soil, shore;

    Ground(
        BlockStateModel model,
        Material.Baked snow,
        boolean covered,
        Material.Baked soil,
        Material.Baked shore) {
      super(model);
      this.snow = snow;
      this.covered = covered;
      this.soil = soil;
      this.shore = shore;
    }

    private static BlockStateModel snowy(BlockAndTintGetter level, BlockPos pos, BlockState state) {
      return level != null && white(level, pos) ? snowyModels.get(state.setValue(SNOWY, true)) : null;
    }

    @Override
    public Object createGeometryKey(
        BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
      return null; // Geometry depends on the surroundings, so it can't be shared.
    }

    @Override
    public void emitQuads(
        QuadEmitter emitter,
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        Predicate<Direction> cull) {
      var snowy = snowy(level, pos, state);
      if (snowy == null) {
        super.emitQuads(emitter, level, pos, state, random, cull);
        return;
      }
      cover(snowy, emitter, level, pos, state.setValue(SNOWY, true), random, cull);
    }

    /** Draws the snowy variant with this ground's cover of snow on top and bare soil against water. */
    void cover(
        BlockStateModel snowy,
        QuadEmitter emitter,
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        Predicate<Direction> cull) {
      int turn = covered ? (int) (Mth.getSeed(pos) >>> 8 & 3) : 0;
      int color = covered ? -1 : DUSTING;
      emitter.pushTransform(
          q -> {
            if (q.lightFace() == Direction.UP) {
              q.materialBake(snow, MutableQuadView.BAKE_LOCK_UV | turn);
              q.tintIndex(-1);
              q.color(color, color, color, color);
            } else if (soil != null && q.lightFace() != Direction.DOWN && wet(level, pos, q.lightFace())) {
              q.materialBake(
                  shore(level, pos, q.lightFace()) ? shore : soil, MutableQuadView.BAKE_LOCK_UV);
              q.tintIndex(-1);
            }
            return true;
          });
      snowy.emitQuads(emitter, level, pos, state, random, cull);
      emitter.popTransform();
    }

    @Override
    public Material.Baked particleMaterial(
        BlockAndTintGetter level, BlockPos pos, BlockState state) {
      return snowy(level, pos, state) != null ? snow : super.particleMaterial(level, pos, state);
    }
  }

  /**
   * Ground marked snowy. Its top is normally hidden by the snow on it, so vanilla leaves it the grey
   * of untinted grass; where that snow is missing, it gets the same cover as snowy ground around it.
   */
  private static final class Bare extends WrapperBlockStateModel {
    Bare(BlockStateModel model) {
      super(model);
    }

    @Override
    public void emitQuads(
        QuadEmitter emitter,
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        Predicate<Direction> cull) {
      var ground = grounds.get(state.getBlock());
      if (ground == null || !overworld()) super.emitQuads(emitter, level, pos, state, random, cull);
      else if (level != null && submerged(level, pos))
        ground.emitQuads(emitter, level, pos, state.setValue(SNOWY, false), random, cull);
      else ground.cover(wrapped, emitter, level, pos, state, random, cull);
    }

    @Override
    public Object createGeometryKey(
        BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
      return null; // The cover is turned by position.
    }
  }

  /** A snow layer. Some mods draw one under plants near snow, seagrass included; water has none. */
  private static final class Layer extends WrapperBlockStateModel {
    Layer(BlockStateModel model) {
      super(model);
    }

    private static boolean sunk(BlockAndTintGetter level, BlockPos pos) {
      return level != null && level.getFluidState(pos).is(FluidTags.WATER);
    }

    @Override
    public void emitQuads(
        QuadEmitter emitter,
        BlockAndTintGetter level,
        BlockPos pos,
        BlockState state,
        RandomSource random,
        Predicate<Direction> cull) {
      if (!sunk(level, pos)) super.emitQuads(emitter, level, pos, state, random, cull);
    }

    @Override
    public Object createGeometryKey(
        BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
      return sunk(level, pos) ? null : super.createGeometryKey(level, pos, state, random);
    }
  }
}
