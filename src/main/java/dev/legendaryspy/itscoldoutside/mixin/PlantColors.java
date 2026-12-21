package dev.legendaryspy.itscoldoutside.mixin;

import dev.legendaryspy.itscoldoutside.Snowscape;
import net.minecraft.client.color.block.BlockColors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockColors.class)
abstract class PlantColors {
  @Inject(method = "createDefault", at = @At("RETURN"))
  private static void frost(CallbackInfoReturnable<BlockColors> cir) {
    Snowscape.frostTints(cir.getReturnValue());
  }
}
