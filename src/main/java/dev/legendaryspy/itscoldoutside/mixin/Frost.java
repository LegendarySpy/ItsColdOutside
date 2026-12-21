package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.client.gui.Hud;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import dev.legendaryspy.itscoldoutside.Flurries;

@Mixin(Hud.class)
abstract class Frost {
  @Redirect(
      method = "extractCameraOverlays",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/player/LocalPlayer;getTicksFrozen()I"))
  private int visible(LocalPlayer p) {
    return Flurries.active() && Flurries.frost > .001 ? 1 : p.getTicksFrozen();
  }

  @Redirect(
      method = "extractCameraOverlays",
      at =
          @At(
              value = "INVOKE",
              target = "Lnet/minecraft/client/player/LocalPlayer;getPercentFrozen()F"))
  private float border(LocalPlayer p) {
    return Math.max(p.getPercentFrozen(), Flurries.active() ? Flurries.frost : 0);
  }
}
