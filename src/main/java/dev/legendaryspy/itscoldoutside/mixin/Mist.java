package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.*;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.legendaryspy.itscoldoutside.*;

// Runs before other mods' hooks on the same return, so renderers that copy the fog there (Sodium)
// copy the storm fog too.
@Mixin(value = FogRenderer.class, priority = 500)
abstract class Mist {
  @Inject(method = "setupFog", at = @At("RETURN"))
  private void whiteout(
      Camera camera,
      int radius,
      DeltaTracker delta,
      float darken,
      ClientLevel level,
      boolean boss,
      CallbackInfoReturnable<FogData> cir) {
    if (!Flurries.active() || camera.getFogType() != FogType.NONE) return;
    float cover = Flurries.terrainShelter(delta.getRealtimeDeltaTicks());
    float m = Flurries.whiteout();
    if (m < .001f) return;
    var fog = cir.getReturnValue();
    float far = fog.renderDistanceEnd + 16;
    float storm = 21 + (far - 21) * (1 - m) * (1 - m);
    // Strong gusts close the view in by a few blocks for a moment.
    storm *= 1 - .28f * m * Math.max(0, SnowField.gust - .6f) / .4f;
    // Interpolate ratios so the last few blocks close as gently as the distant horizon.
    float end = (float) (storm * Math.pow(far / storm, cover));
    float room = Flurries.clearDistance;
    float start = room + (end - room) * (.12f + .68f * cover * cover);
    start += (fog.renderDistanceStart - start) * (1 - m) * (1 - m) * end / far;
    if (fog.environmentalEnd >= 96)
      fog.environmentalStart +=
          m * Math.max(0, Math.min(start, fog.environmentalEnd * .8f) - fog.environmentalStart);
    fog.renderDistanceEnd = Math.min(fog.renderDistanceEnd, end);
    fog.renderDistanceStart = Math.min(fog.renderDistanceStart, start);
    fog.skyEnd += m * (Math.min(fog.skyEnd, 21) - fog.skyEnd);
    fog.cloudEnd += m * (Math.min(fog.cloudEnd, 21) - fog.cloudEnd);
    double hour = Math.floorMod(level.getOverworldClockTime(), 24000L) / 24000.0;
    float day = (float) Math.clamp(.54 + Math.sin(hour * 2 * Math.PI) * 1.55, 0, 1);
    // A touch darker than plain overcast, so a blizzard reads as heavy even at noon.
    day *= .88f;
    fog.color.x += (.16f + .54f * day - fog.color.x) * m;
    fog.color.y += (.25f + .56f * day - fog.color.y) * m;
    fog.color.z += (.38f + .53f * day - fog.color.z) * m;
    Veil.fog.set(fog.color);
  }
}
