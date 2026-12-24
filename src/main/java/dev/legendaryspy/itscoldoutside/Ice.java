package dev.legendaryspy.itscoldoutside;

import com.mojang.serialization.Codec;
import java.util.ArrayDeque;
import java.util.HashSet;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Ice creeps out from the shores of still ponds and lakes while it snows, up to two blocks from
 * land. Streams, rivers, the sea, wells and watered crops stay open, and light melts it the vanilla
 * way.
 */
final class Ice {
  /** Fewer connected blocks of water than this are a well or a trough, not a pond. */
  private static final int POND = 12;

  /** Slower than this, a lake drifting toward its outlet still counts as still. */
  private static final double STILL = .14;

  /** Set on a chunk once ice that versions up to 1.0.2 misplaced is gone, so ice placed later stays. */
  static final AttachmentType<Boolean> THAWED =
      AttachmentRegistry.createPersistent(Identifier.parse("itscoldoutside:thawed"), Codec.BOOL);

  private static long lastThaw;

  static void register() {}

  /** Lets the top block of a column freeze. Returns whether it was water or ice. */
  static boolean tend(ServerLevel l, BlockPos p) {
    var state = l.getBlockState(p);
    if (state.is(Blocks.ICE)) return true;
    if (!state.is(Blocks.WATER) || !state.getFluidState().isSource()) return false;
    if (l.getWeatherData().isRaining() && l.getRandom().nextInt(4) == 0 && freezes(l, p))
      Deposits.place(l, p, Blocks.ICE.defaultBlockState());
    return true;
  }

  private static boolean freezes(ServerLevel l, BlockPos p) {
    var b = l.getBiome(p);
    return !b.is(BiomeTags.IS_RIVER)
        && !b.is(BiomeTags.IS_OCEAN)
        && !Climate.hot(b)
        && Addons.warmth(l, p) <= .5f
        && l.getBrightness(LightLayer.BLOCK, p.above()) <= 11
        && shore(l, p)
        && current(l, p) < STILL
        && !waters(l, p)
        && pond(l, p)
        && !bySea(l, p);
  }

  private static boolean shore(ServerLevel l, BlockPos p) {
    for (int dx = -2; dx <= 2; dx++)
      for (int dz = -2; dz <= 2; dz++) {
        var near = l.getBlockState(p.offset(dx, 0, dz));
        if (near.getFluidState().isEmpty() && !near.is(BlockTags.ICE) && near.isSolid()) return true;
      }
    return false;
  }

  /** How strongly the water at a block flows. Other mods' currents count. */
  private static double current(ServerLevel l, BlockPos p) {
    return l.getFluidState(p).getFlow(l, p).length();
  }

  /** Whether water here keeps farmland wet. */
  private static boolean waters(ServerLevel l, BlockPos p) {
    for (var near : BlockPos.betweenClosed(p.offset(-4, 0, -4), p.offset(4, 1, 4)))
      if (l.getBlockState(near).getBlock() instanceof FarmlandBlock) return true;
    return false;
  }

  /** Rivers and seas run on past the edge of their biome, into beaches and banks. */
  private static boolean bySea(ServerLevel l, BlockPos p) {
    if (p.getY() != l.getSeaLevel() - 1) return false;
    for (int dx = -16; dx <= 16; dx += 4)
      for (int dz = -16; dz <= 16; dz += 4) {
        var b = l.getBiome(p.offset(dx, 0, dz));
        if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_OCEAN)) return true;
      }
    return false;
  }

  private static boolean pond(ServerLevel l, BlockPos p) {
    var seen = new HashSet<BlockPos>();
    var next = new ArrayDeque<BlockPos>();
    seen.add(p);
    next.add(p);
    while (!next.isEmpty()) {
      var at = next.poll();
      for (var side : Direction.Plane.HORIZONTAL) {
        var near = at.relative(side);
        var state = l.getBlockState(near);
        if (!state.is(Blocks.ICE) && !state.getFluidState().isSourceOfType(Fluids.WATER)) continue;
        if (seen.add(near)) next.add(near);
        if (seen.size() >= POND) return true;
      }
    }
    return false;
  }

  /**
   * Thaws the ice older versions left on crop channels and along rivers and seas, once per chunk and
   * one chunk a tick. It can't be told from ice someone built with, so only ice lying in water or
   * ground as water would counts.
   */
  static void thawOnce(ServerLevel l, BlockPos pos) {
    var chunk = l.getChunkAt(pos);
    if (lastThaw == l.getGameTime() || chunk.hasAttached(THAWED)) return;
    lastThaw = l.getGameTime();
    for (int i = 0; i < 256; i++) {
      var column = chunk.getPos().getBlockAt(i & 15, 0, i >> 4);
      var top = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column).below();
      var shaded = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
      if (misplaced(l, top)) l.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
      if (!shaded.equals(top) && misplaced(l, shaded))
        l.setBlockAndUpdate(shaded, Blocks.WATER.defaultBlockState());
    }
    chunk.setAttached(THAWED, true);
  }

  private static boolean misplaced(ServerLevel l, BlockPos p) {
    if (!l.getBlockState(p).is(Blocks.ICE)) return false;
    var b = l.getBiome(p);
    if (b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_OCEAN) || Climate.hot(b)) return false;
    if (b.value().coldEnoughToSnow(p, l.getSeaLevel())) return false;
    boolean floats = false;
    for (var side : Direction.values()) {
      if (side == Direction.UP) continue;
      var near = l.getBlockState(p.relative(side));
      boolean water = near.getFluidState().is(FluidTags.WATER);
      if (!water && !near.isSolid()) return false;
      // Shore ice reaches two blocks from land, so open water may be one more block away.
      floats |= water || near.is(Blocks.ICE) && l.getFluidState(p.relative(side, 2)).is(FluidTags.WATER);
    }
    return waters(l, p) || floats && bySea(l, p);
  }
}
