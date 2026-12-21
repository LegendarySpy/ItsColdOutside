package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.legendaryspy.itscoldoutside.Deposits;

@Mixin(ServerLevel.class)
abstract class Weather {
  @Inject(method = "tickThunder", at = @At("HEAD"), cancellable = true)
  private void lightning(CallbackInfo ci) {
    if (((ServerLevel) (Object) this).dimension() == Level.OVERWORLD) ci.cancel();
  }

  @Redirect(
      method = "tickPrecipitation",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
  private boolean ice(Biome biome, LevelReader level, BlockPos pos) {
    return ((ServerLevel) level).dimension() != Level.OVERWORLD && biome.shouldFreeze(level, pos);
  }

  @Redirect(
      method = "tickPrecipitation",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
  private boolean snow(Biome biome, LevelReader level, BlockPos pos) {
    return ((ServerLevel) level).dimension() != Level.OVERWORLD && biome.shouldSnow(level, pos);
  }

  @Inject(method = "tickPrecipitation", at = @At("HEAD"))
  private void deposit(BlockPos pos, CallbackInfo ci) {
    var l = (ServerLevel) (Object) this;
    if (l.dimension() == Level.OVERWORLD) Deposits.sample(l, pos);
  }
}
