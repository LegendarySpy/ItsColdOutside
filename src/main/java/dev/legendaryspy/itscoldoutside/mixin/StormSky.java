package dev.legendaryspy.itscoldoutside.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import dev.legendaryspy.itscoldoutside.Flurries;
import dev.legendaryspy.itscoldoutside.Veil;
import java.util.Optional;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Runs after other mods' hooks at the end of the sky pass, so the veil covers what they add there.
@Mixin(value = LevelRenderer.class, priority = 1500)
abstract class StormSky {
  @Shadow @Final private LevelTargetBundle targets;

  /** The sky shares the main pass with the terrain, which comes right after it. */
  @Inject(method = "executeSolid", at = @At("HEAD"))
  private void veilBehindTerrain(
      ChunkSectionsToRender chunks,
      ChunkSectionsToRender.ImprovedFogTextures textures,
      FeatureRenderDispatcher.PreparedFrame frame,
      RenderPass pass,
      boolean flag,
      CallbackInfo ci) {
    Veil.draw(pass);
  }

  /** With improved transparency the sky has a texture of its own, which terrain fades into. */
  @Inject(method = "lambda$addSkyPass$0", at = @At("TAIL"))
  private void veilSkyTexture(GpuBufferSlice fog, CallbackInfo ci) {
    if (Flurries.whiteout() < .001f) return;
    try (var pass =
        RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(
                () -> "Storm veil",
                RenderPassLayouts.COLOR_ONLY,
                targets.sky.get().getColorTextureView(),
                Optional.empty())) {
      Veil.draw(pass);
    }
  }
}
