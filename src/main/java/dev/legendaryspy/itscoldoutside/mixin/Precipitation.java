package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Rain falls as snow, so everything vanilla ties to rain (dripping leaves, splashes and their
 * sounds, doused fires, wet farmland, water in cauldrons) behaves as in a snowy biome. Biome
 * temperatures stay untouched so water doesn't freeze over. Nether and End biomes have no
 * precipitation, so only Overworld-style biomes are affected.
 */
@Mixin(Biome.class)
abstract class Precipitation {
  @Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
  private void snow(BlockPos pos, int seaLevel, CallbackInfoReturnable<Biome.Precipitation> cir) {
    if (cir.getReturnValue() == Biome.Precipitation.RAIN)
      cir.setReturnValue(Biome.Precipitation.SNOW);
  }
}
