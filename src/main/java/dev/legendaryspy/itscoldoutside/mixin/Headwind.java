package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.legendaryspy.itscoldoutside.Flurries;

@Mixin(LocalPlayer.class)
abstract class Headwind {
  @Inject(method = "modifyInput", at = @At("RETURN"), cancellable = true)
  private void resistance(Vec2 input, CallbackInfoReturnable<Vec2> cir) {
    if (Flurries.active())
      cir.setReturnValue(Flurries.resist((LocalPlayer) (Object) this, cir.getReturnValue()));
  }
}
