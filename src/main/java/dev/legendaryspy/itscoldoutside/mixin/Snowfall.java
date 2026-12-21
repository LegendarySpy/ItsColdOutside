package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.legendaryspy.itscoldoutside.Flurries;

@Mixin(WeatherEffectRenderer.class)
abstract class Snowfall {
  @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
  private void skipColumns(CallbackInfo ci) {
    if (Flurries.active()) ci.cancel();
  }
}
