package dev.legendaryspy.itscoldoutside.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.legendaryspy.itscoldoutside.Embers;
import dev.legendaryspy.itscoldoutside.Snowscape;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Blocks draw at least as bright as the light they give; a burnt-out torch gives none. */
@Mixin(LightCoordsUtil.class)
abstract class Unlit {
  @ModifyExpressionValue(
      method =
          "getLightCoords(Lnet/minecraft/util/LightCoordsUtil$BrightnessGetter;Lnet/minecraft/world/level/BlockAndLightGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
      at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getLightEmission()I"))
  private static int unlit(
      int emission, @Local(argsOnly = true) BlockState state, @Local(argsOnly = true) BlockPos pos) {
    return emission > 0
            && state.getBlock() instanceof TorchBlock
            && Embers.burnt(Snowscape.chunk(pos), pos)
        ? 0
        : emission;
  }
}
