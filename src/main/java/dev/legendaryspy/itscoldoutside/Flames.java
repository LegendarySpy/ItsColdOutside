package dev.legendaryspy.itscoldoutside;

import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Blizzard wind puts out open flames it can reach: torches burn out (see Embers), campfires and
 * candles go dark. A roof, a canopy or anything solid on the windward side within a few blocks keeps them
 * lit. Runs once a second near players, using the same per-section flame cache as campfire heat.
 */
final class Flames {
  private static final int CHUNKS = 3, SECTIONS = 3;

  static void tick(ServerLevel l) {
    if (!Settings.flames) return;
    double angle = Winter.clock(l).get(3) / 1000.0;
    double wx = Math.cos(angle), wz = Math.sin(angle);
    var seen = new HashSet<Long>();
    for (var p : l.players()) {
      int cx = p.getBlockX() >> 4, cz = p.getBlockZ() >> 4, cy = p.getBlockY() >> 4;
      for (int x = cx - CHUNKS; x <= cx + CHUNKS; x++)
        for (int z = cz - CHUNKS; z <= cz + CHUNKS; z++) {
          var chunk = l.getChunkSource().getChunkNow(x, z);
          if (chunk == null) continue;
          for (int y = Math.max(l.getMinSectionY(), cy - SECTIONS);
              y <= Math.min(l.getMaxSectionY(), cy + SECTIONS);
              y++) {
            if (!seen.add(BlockPos.asLong(x, y, z))) continue;
            var section = chunk.getSection(l.getSectionIndexFromSectionY(y));
            for (var local : Heat.cache.computeIfAbsent(section, Heat::scan)) {
              // About 45 seconds on average for an exposed flame.
              if (l.getRandom().nextInt(45) != 0) continue;
              var pos = local.offset(x << 4, y << 4, z << 4);
              var state = l.getBlockState(pos);
              if (Heat.flame(state) && !Embers.burnt(chunk, pos) && exposed(l, pos, wx, wz))
                douse(l, pos, state);
            }
          }
        }
    }
  }

  private static boolean exposed(ServerLevel l, BlockPos pos, double wx, double wz) {
    // Checked above the flame: a campfire is itself the top of its column.
    if (Climate.covered(l, pos.above()) || Climate.hot(l, pos) || Addons.warmth(l, pos) > .5f)
      return false;
    for (int d = 1; d <= 4; d++) {
      var upwind = pos.offset((int) -Math.round(wx * d), 0, (int) -Math.round(wz * d));
      if (shelters(l.getBlockState(upwind)) || shelters(l.getBlockState(upwind.above())))
        return false;
    }
    return true;
  }

  private static boolean shelters(BlockState s) {
    return s.isSolid() || s.is(BlockTags.LEAVES);
  }

  private static void douse(ServerLevel l, BlockPos pos, BlockState state) {
    if (state.getBlock() instanceof CampfireBlock) {
      CampfireBlock.douse(null, l, pos, state);
      l.setBlockAndUpdate(pos, state.setValue(CampfireBlock.LIT, false));
    } else if (state.getBlock() instanceof AbstractCandleBlock) {
      AbstractCandleBlock.extinguish(null, state, l, pos);
    } else if (state.getBlock() instanceof TorchBlock) {
      Embers.burnOut(l, pos);
    }
  }
}
