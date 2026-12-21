package dev.legendaryspy.itscoldoutside.mixin;

import dev.legendaryspy.itscoldoutside.Embers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.BlockLightEngine;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A burnt-out torch gives no light, on the server and on every client. */
@Mixin(BlockLightEngine.class)
abstract class Dark {
  @Inject(method = "getEmission", at = @At("HEAD"), cancellable = true)
  private void dark(long packed, BlockState state, CallbackInfoReturnable<Integer> cir) {
    if (!(state.getBlock() instanceof TorchBlock)) return;
    if (burnt(BlockPos.of(packed))) cir.setReturnValue(0);
  }

  /** Relighting a whole chunk reads emission directly, so it needs the same check. */
  @ModifyExpressionValue(
      method = "lambda$propagateLightSources$0",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission()I"))
  private int dark(int emission, @Local(argsOnly = true) BlockPos pos, @Local(argsOnly = true) BlockState state) {
    if (emission == 0 || !(state.getBlock() instanceof TorchBlock)) return emission;
    return burnt(pos) ? 0 : emission;
  }

  /** The server lights a loaded chunk through its proto wrapper; the client hands over the chunk. */
  private boolean burnt(BlockPos pos) {
    var chunk = ((LightSource) this).itscoldoutside$chunks().getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
    if (chunk instanceof ImposterProtoChunk proto) chunk = proto.getWrapped();
    return chunk instanceof LevelChunk level && Embers.burnt(level, pos);
  }
}
