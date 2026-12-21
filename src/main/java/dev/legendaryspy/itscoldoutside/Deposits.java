package dev.legendaryspy.itscoldoutside;

import static net.minecraft.world.level.block.SnowLayerBlock.LAYERS;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

public final class Deposits {
  static final AttachmentType<int[]> OWNED =
      AttachmentRegistry.createPersistent(
          Identifier.parse("itscoldoutside:layers_v1"),
          Codec.INT_STREAM.xmap(java.util.stream.IntStream::toArray, Arrays::stream));
  static final int[] EMPTY = {};
  static final int MAX_DEPTH = 3;
  static int samples, edits;

  static void reset() {
    samples = edits = 0;
  }

  static int key(BlockPos p) {
    return (p.getY() << 12) | ((p.getZ() & 15) << 8) | ((p.getX() & 15) << 4);
  }

  static boolean owns(LevelChunk chunk, BlockPos p, int n) {
    return Arrays.binarySearch(chunk.getAttachedOrElse(OWNED, EMPTY), key(p) | n) >= 0;
  }

  public static void changed(LevelChunk chunk, BlockPos p, BlockState next, BlockState old) {
    if (!(chunk.getLevel() instanceof ServerLevel l) || l.dimension() != Level.OVERWORLD) return;
    Embers.changed(chunk, p, next, old);
    if (Heat.flame(old) != Heat.flame(next))
      Heat.cache.remove(chunk.getSection(l.getSectionIndex(p.getY())));
    if (!old.is(Blocks.SNOW)) return;
    var data = chunk.getAttachedOrElse(OWNED, EMPTY);
    int at = Arrays.binarySearch(data, key(p) | old.getValue(LAYERS));
    if (at < 0) return;
    if (data.length == 1) chunk.removeAttached(OWNED);
    else {
      var copy = Arrays.copyOf(data, data.length - 1);
      System.arraycopy(data, at + 1, copy, at, copy.length - at);
      chunk.setAttached(OWNED, copy);
    }
  }

  static void edit(ServerLevel l, BlockPos p, int n) {
    if (edits >= Settings.edits || !l.getEntities(null, new AABB(p)).isEmpty()) return;
    var next =
        n == 0
            ? Blocks.AIR.defaultBlockState()
            : Blocks.SNOW.defaultBlockState().setValue(LAYERS, n);
    if (!next.canSurvive(l, p) || !l.setBlockAndUpdate(p, next)) return;
    edits++;
    if (n == 0 || l.getBlockState(p) != next) return;
    var chunk = l.getChunkAt(p);
    var data = chunk.getAttachedOrElse(OWNED, EMPTY);
    var copy = Arrays.copyOf(data, data.length + 1);
    copy[data.length] = key(p) | n;
    Arrays.sort(copy);
    chunk.setAttached(OWNED, copy);
  }

  static BlockPos surface(ServerLevel l, BlockPos pos, boolean underTree) {
    var top = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, pos);
    if (l.getBlockState(top.below()).is(Blocks.SNOW)) top = top.below();
    if (!underTree) return top;
    var leaves = l.getBlockState(top.below());
    if (!leaves.is(BlockTags.LEAVES) || leaves.getValueOrElse(LeavesBlock.PERSISTENT, true))
      return top;
    var floor = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
    if (l.getBlockState(floor.below()).is(Blocks.SNOW)) floor = floor.below();
    var base = l.getBlockState(floor.below());
    return base.is(BlockTags.GRASS_BLOCKS)
            || base.is(BlockTags.DIRT)
            || base.is(BlockTags.BASE_STONE_OVERWORLD)
            || base.is(Blocks.SNOW_BLOCK)
        ? floor
        : top;
  }

  /**
   * The thinnest snow beside a column, so snow builds evenly instead of piling on one spot. Walls
   * and drop-offs don't count; open ground beside it counts as no snow.
   */
  static int shallowest(ServerLevel l, BlockPos p) {
    int least = MAX_DEPTH;
    for (var side : Direction.Plane.HORIZONTAL) {
      var near = p.relative(side);
      var state = l.getBlockState(near);
      if (state.is(Blocks.SNOW)) least = Math.min(least, state.getValue(LAYERS));
      else if ((state.isAir() || buries(state)) && l.getBlockState(near.below()).isSolidRender())
        least = 0;
    }
    return least;
  }

  /** Snow settles over grass, ferns and leaf litter instead of around them, as it would. */
  static boolean buries(BlockState state) {
    return state.canBeReplaced() && state.getFluidState().isEmpty() && !state.hasBlockEntity();
  }

  /**
   * Ice creeps out from the shores of still inland water while it snows, up to two blocks from land.
   * Rivers and oceans stay open, and light melts it the vanilla way.
   */
  static boolean shoreIce(ServerLevel l, BlockPos water) {
    var fluid = l.getFluidState(water);
    if (!fluid.is(FluidTags.WATER) || !fluid.isSource() || !l.getBlockState(water).is(Blocks.WATER))
      return false;
    var b = l.getBiome(water);
    if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_OCEAN) || Climate.hot(b)) return true;
    if (Addons.warmth(l, water) > .5f) return true;
    if (l.getBrightness(LightLayer.BLOCK, water.above()) > 11 || l.getRandom().nextInt(4) != 0)
      return true;
    for (int dx = -2; dx <= 2; dx++)
      for (int dz = -2; dz <= 2; dz++) {
        var near = l.getBlockState(water.offset(dx, 0, dz));
        if (near.getFluidState().isEmpty() && !near.is(BlockTags.ICE) && near.isSolid()) {
          if (edits < Settings.edits && l.setBlockAndUpdate(water, Blocks.ICE.defaultBlockState()))
            edits++;
          return true;
        }
      }
    return true;
  }

  static int drift(ServerLevel l, BlockPos p, int cap, double angle) {
    double x = Math.cos(angle), z = Math.sin(angle);
    for (int d = 1; d <= 4; d++) {
      var up = p.offset(-(int) Math.round(x * d), 0, -(int) Math.round(z * d));
      if (!l.isLoaded(up)) return cap;
      if (l.getBlockState(up).isSolidRender() || l.getBlockState(up.above()).isSolidRender())
        return cap;
    }
    long band = Math.round((p.getX() * z - p.getZ() * x) * .65);
    int patch = (int) Math.floorMod(band * 31 + Math.round((p.getX() * x + p.getZ() * z) * .11), 5);
    return Math.max(0, cap - (patch == 0 ? 2 : 1));
  }

  public static void sample(ServerLevel l, BlockPos pos) {
    if (samples >= Settings.samples || edits >= Settings.edits) return;
    samples++;
    // Vanilla's accumulation rule only switches this off; the depths below are this mod's own.
    if (l.getGameRules().get(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT) <= 0) return;
    var p = surface(l, pos, l.getRandom().nextBoolean());
    var state = l.getBlockState(p);
    if (state.isAir() && l.getWeatherData().isRaining() && shoreIce(l, p.below())) return;
    if (!state.isAir() && !state.is(Blocks.SNOW) && !buries(state)) return;
    int n = state.is(Blocks.SNOW) ? state.getValue(LAYERS) : 0;
    if (n > 0 && !owns(l.getChunkAt(p), p, n)) return;
    var b = l.getBiome(p);
    if (b.is(Climate.DUST)) return;
    if (l.getBrightness(LightLayer.BLOCK, p) > 11 || Addons.warmth(l, p) > .5f) {
      if (n > 0) edit(l, p, n - 1);
      return;
    }
    if (!l.getWeatherData().isRaining()) {
      if (n > 2 && l.getRandom().nextInt(8) == 0) edit(l, p, n - 1);
      return;
    }
    int patch = Math.floorMod(net.minecraft.util.Mth.getSeed(p), 4);
    boolean dusting = Climate.hot(l, p);
    int cap;
    if (dusting || b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_BADLANDS))
      cap = patch == 0 ? Settings.dry : 0;
    else if (b.value().coldEnoughToSnow(p, l.getSeaLevel())) cap = Settings.snowy;
    else cap = b.is(BiomeTags.IS_TAIGA) ? Settings.coolForest : Settings.mild;
    boolean blizzard = cap > 0 && !dusting && Winter.phase(l) == Climate.Phase.BLIZZARD;
    if (blizzard) cap = drift(l, p, cap + Settings.blizzard, Winter.clock(l).get(3) / 1000.0);
    cap = Math.min(MAX_DEPTH, cap);
    if (n < cap && n < shallowest(l, p) + 1) edit(l, p, n + 1);
  }

  static void walk(ServerPlayer p, Winter.Stay stay) {
    var old = stay.previous;
    var l = p.level();
    var pos = p.blockPosition();
    if (!Settings.wear || p.isPassenger() || !p.onGround() || p.getAbilities().flying) {
      stay.previous = null;
      return;
    }
    if (pos.equals(old) || old != null && p.getBoundingBox().intersects(new AABB(old))) return;
    stay.previous = pos;
    if (old == null || old.distSqr(pos) > 3 || !l.isLoaded(old)) return;
    var state = l.getBlockState(old);
    if (!state.is(Blocks.SNOW)) return;
    int n = state.getValue(LAYERS);
    if (owns(l.getChunkAt(old), old, n) && l.getRandom().nextInt(40) < (n >= 4 ? 6 : n + 1))
      edit(l, old, n - 1);
  }
}
