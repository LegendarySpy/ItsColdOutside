package dev.legendaryspy.itscoldoutside.mixin;

import dev.legendaryspy.itscoldoutside.Embers;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A burnt-out torch has no flame or smoke. */
@Mixin({TorchBlock.class, WallTorchBlock.class})
abstract class Snuffed {
  @Inject(method = "animateTick", at = @At("HEAD"), cancellable = true)
  private void snuffed(BlockState state, Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
    if (Embers.burnt(level, pos)) ci.cancel();
  }
}
