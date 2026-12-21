package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.legendaryspy.itscoldoutside.*;

@Mixin(FoodData.class)
abstract class Food {
  @Unique private ServerPlayer owner;

  @Inject(method = "tick", at = @At("HEAD"))
  private void bind(ServerPlayer p, CallbackInfo ci) {
    owner = p;
  }

  @ModifyVariable(method = "addExhaustion", at = @At("HEAD"), argsOnly = true)
  private float discount(float amount) {
    return amount > 0 && owner != null && Winter.eligible(owner) && Winter.temp(owner) >= 75
        ? amount * Settings.exhaustion
        : amount;
  }

  @Redirect(
      method = "tick",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/server/level/ServerPlayer;canHealNaturally()Z"))
  private boolean heal(ServerPlayer p) {
    return p.canHealNaturally() && (!Settings.regen || Winter.safe(p));
  }
}
