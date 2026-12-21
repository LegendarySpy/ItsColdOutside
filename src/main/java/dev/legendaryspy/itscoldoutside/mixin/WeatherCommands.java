package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.WeatherCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.legendaryspy.itscoldoutside.*;

@Mixin(WeatherCommand.class)
abstract class WeatherCommands {
  @Inject(
      method = {"setRain", "setClear", "setThunder"},
      at = @At("RETURN"))
  private static void sync(
      CommandSourceStack source, int duration, CallbackInfoReturnable<Integer> cir) {
    var l = source.getServer().overworld();
    var data = l.getWeatherData();
    var mode =
        !data.isRaining()
            ? Climate.Phase.CLEAR
            : data.isThundering() ? Climate.Phase.BLIZZARD : Climate.Phase.SNOW;
    Winter.syncWeather(l, mode, duration);
  }
}
