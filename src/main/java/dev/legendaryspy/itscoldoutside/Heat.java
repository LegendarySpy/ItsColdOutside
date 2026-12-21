package dev.legendaryspy.itscoldoutside;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.phys.*;

final class Heat {
  static final Map<LevelChunkSection, List<BlockPos>> cache = new WeakHashMap<>();

  /** A lit campfire, the only block that warms players. */
  static boolean lit(BlockState s) {
    return s.is(Blocks.CAMPFIRE) && s.getValue(CampfireBlock.LIT);
  }

  /** Any open flame: campfires, torches and lit candles. Redstone torches aren't flames here. */
  static boolean flame(BlockState s) {
    return s.getBlock() instanceof TorchBlock
        || s.getBlock() instanceof CampfireBlock && s.getValue(CampfireBlock.LIT)
        || s.getBlock() instanceof AbstractCandleBlock && AbstractCandleBlock.isLit(s);
  }

  /** Flames in a section, by position within it; cached until a flame changes there. */
  static List<BlockPos> scan(LevelChunkSection section) {
    if (!section.maybeHas(Heat::flame)) return List.of();
    var fires = new ArrayList<BlockPos>();
    for (int i = 0; i < 4096; i++) {
      int x = i & 15, y = i >> 8, z = (i >> 4) & 15;
      if (flame(section.getBlockState(x, y, z))) fires.add(new BlockPos(x, y, z));
    }
    return fires;
  }

  static double weight(ServerPlayer p) {
    var l = p.level();
    var feet = p.blockPosition();
    double best = 6;
    for (int x = (feet.getX() - 6) >> 4; x <= (feet.getX() + 6) >> 4; x++)
      for (int z = (feet.getZ() - 6) >> 4; z <= (feet.getZ() + 6) >> 4; z++) {
        var chunk = l.getChunkSource().getChunkNow(x, z);
        if (chunk == null) continue;
        for (int y = Math.max(l.getMinSectionY(), (feet.getY() - 6) >> 4);
            y <= Math.min(l.getMaxSectionY(), (feet.getY() + 6) >> 4);
            y++) {
          var section = chunk.getSection(l.getSectionIndexFromSectionY(y));
          for (var local : cache.computeIfAbsent(section, Heat::scan)) {
            var pos = local.offset(x << 4, y << 4, z << 4);
            var center = Vec3.atCenterOf(pos);
            double d = center.distanceTo(p.position());
            if (d >= best || !lit(l.getBlockState(pos))) continue;
            if (!l.isLoaded(new BlockPos(pos.getX(), feet.getY(), feet.getZ()))
                || !l.isLoaded(new BlockPos(feet.getX(), feet.getY(), pos.getZ()))) continue;
            var hit =
                l.clip(
                    new ClipContext(
                        p.getEyePosition(),
                        center,
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        p));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(pos)) best = d;
          }
        }
      }
    return Math.min(1, (6 - best) / 5);
  }
}
