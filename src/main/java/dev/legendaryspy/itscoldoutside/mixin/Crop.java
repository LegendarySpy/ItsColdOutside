package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.legendaryspy.itscoldoutside.*;

@Mixin(CropBlock.class)
abstract class Crop {
  @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
  private void growth(
      BlockState state, ServerLevel l, BlockPos pos, RandomSource random, CallbackInfo ci) {
    if (!Settings.crops
        || l.dimension() != Level.OVERWORLD
        || !l.getWeatherData().isRaining()
        || Climate.covered(l, pos)
        || Climate.hot(l, pos)
        || Addons.warmth(l, pos) > .5f) return;
    if (Winter.phase(l) == Climate.Phase.BLIZZARD || random.nextInt(4) == 0) ci.cancel();
  }
}
