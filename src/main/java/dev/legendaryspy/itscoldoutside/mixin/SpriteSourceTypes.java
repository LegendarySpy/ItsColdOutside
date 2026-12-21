package dev.legendaryspy.itscoldoutside.mixin;

import com.mojang.serialization.MapCodec;
import dev.legendaryspy.itscoldoutside.Frost;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpriteSources.class)
abstract class SpriteSourceTypes {
  @Inject(method = "bootstrap", at = @At("TAIL"))
  private static void frosted(
      WritableRegistry<MapCodec<? extends SpriteSource>> registry, CallbackInfo ci) {
    Registry.register(registry, Frost.TYPE, Frost.Source.CODEC);
  }
}
