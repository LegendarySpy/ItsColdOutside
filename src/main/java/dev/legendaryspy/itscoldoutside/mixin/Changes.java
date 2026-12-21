package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.legendaryspy.itscoldoutside.Deposits;

@Mixin(LevelChunk.class)
abstract class Changes {
  @Inject(method = "setBlockState", at = @At("RETURN"))
  private void change(
      BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
    if (cir.getReturnValue() != null)
      Deposits.changed((LevelChunk) (Object) this, pos, state, cir.getReturnValue());
  }
}
