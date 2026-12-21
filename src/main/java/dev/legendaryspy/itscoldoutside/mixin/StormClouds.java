package dev.legendaryspy.itscoldoutside.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.legendaryspy.itscoldoutside.Flurries;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.CloudRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = CloudRenderer.class, priority = 1500)
abstract class StormClouds {
  /** Clouds are long gone behind the fog by now, unless a mod draws them without it. */
  @WrapMethod(
      method =
          "render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V")
  private void hide(CloudStatus status, RenderPass pass, Operation<Void> original) {
    if (Flurries.whiteout() < .9f) original.call(status, pass);
  }
}
