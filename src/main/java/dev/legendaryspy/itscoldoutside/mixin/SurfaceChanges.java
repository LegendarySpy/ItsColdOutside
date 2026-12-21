package dev.legendaryspy.itscoldoutside.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.legendaryspy.itscoldoutside.BiomeBlend;

@Mixin(LevelChunk.class)
abstract class SurfaceChanges implements BiomeBlend.Source {
  @Unique private volatile BiomeBlend itscoldoutside$weights;

  @Override
  public BiomeBlend itscoldoutside$blend(ClientLevel level) {
    var blend = itscoldoutside$weights;
    if (blend == null) {
      var pos = ((LevelChunk) (Object) this).getPos();
      blend = new BiomeBlend(level, pos.x(), pos.z());
      itscoldoutside$weights = blend;
    }
    return blend;
  }

  @Inject(
      method = {"replaceBiomes", "replaceWithPacketData"},
      at = @At("RETURN"))
  private void resetBlend(CallbackInfo ci) {
    itscoldoutside$weights = null;
  }

  @WrapMethod(method = "setBlockState")
  private BlockState roofChange(
      BlockPos pos, BlockState state, int flags, Operation<BlockState> original) {
    var chunk = (LevelChunk) (Object) this;
    if (!(chunk.getLevel() instanceof ClientLevel level) || level.dimension() != Level.OVERWORLD)
      return original.call(pos, state, flags);
    int x = pos.getX(), z = pos.getZ();
    var type = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
    int before = chunk.getHeight(type, x, z);
    var old = original.call(pos, state, flags);
    if (old != null && pos.getY() >= before) {
      int after = chunk.getHeight(type, x, z);
      // A tall roof shades everything below it, possibly in other sections.
      int floor = Math.min(before, after);
      if (before != after && floor >= level.getMinY())
        // Frost drifts up to three blocks under the eaves, so neighbors change too.
        level.setSectionRangeDirty(
            (x - 3) >> 4, floor >> 4, (z - 3) >> 4, (x + 3) >> 4, Math.max(before, after) >> 4,
            (z + 3) >> 4);
    }
    return old;
  }
}
