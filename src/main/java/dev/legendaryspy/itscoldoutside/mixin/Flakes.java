package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.legendaryspy.itscoldoutside.*;

@Mixin(ParticleEngine.class)
abstract class Flakes {
  @Inject(method = "extract", at = @At("TAIL"))
  private void snow(
      ParticlesRenderState state, Frustum frustum, Camera camera, float partial, CallbackInfo ci) {
    if (Flurries.active()) SnowField.render(state, frustum, camera, partial);
  }
}
