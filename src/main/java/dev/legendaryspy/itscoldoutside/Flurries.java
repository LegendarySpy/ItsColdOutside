package dev.legendaryspy.itscoldoutside;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

public final class Flurries implements ClientModInitializer {
  static float localSnow, calm = 1;
  static boolean open, exposed;
  static float shelter, lee, enclosure, underground, fogShelter;
  public static float clearDistance;
  static int nextBreath;
  static Forecast weather;
  public static float intensity, wind, angle, frost, mist;

  public static boolean active() {
    var l = Minecraft.getInstance().level;
    return weather != null && l != null && l.dimension() == Level.OVERWORLD;
  }

  /** How far storm fog has closed in, 0 to 1. */
  public static float whiteout() {
    return active() ? Math.min(1, mist / .99f) : 0;
  }

  public void onInitializeClient() {
    Snowscape.register();
    // A torch burning out or relighting changes its light and its look on this client too.
    ClientChunkEvents.CHUNK_LOAD.register(
        (level, chunk) ->
            chunk
                .onAttachedSet(Embers.BURNT)
                .register(
                    (before, after) -> {
                      var changed = new java.util.HashSet<Integer>();
                      if (before != null) for (int k : before) changed.add(k);
                      if (after != null) for (int k : after) if (!changed.remove(k)) changed.add(k);
                      for (int k : changed) {
                        var pos = chunk.getPos().getBlockAt(k >> 4 & 15, k >> 12, k >> 8 & 15);
                        level.getLightEngine().checkBlock(pos);
                        level.setSectionDirtyWithNeighbors(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
                      }
                    }));
    // Open on the next tick so the chat screen closing doesn't replace it.
    ClientPlayNetworking.registerGlobalReceiver(ShowVisuals.TYPE, (packet, context) -> open = true);
    ClientPlayConnectionEvents.DISCONNECT.register(
        (handler, client) -> {
          weather = null;
          SnowField.reset();
          WindSound.reset();
          underground = fogShelter = clearDistance = enclosure = shelter = lee = 0;
          exposed = false;
          intensity = wind = angle = frost = mist = 0;
        });
    ClientPlayNetworking.registerGlobalReceiver(
        Forecast.TYPE,
        (packet, context) -> {
          weather = packet;
          if (packet.cue() && active())
            Minecraft.getInstance()
                .getSoundManager()
                .play(
                    SimpleSoundInstance.forLocalAmbience(
                        SoundEvent.createVariableRangeEvent(
                            Identifier.parse("itscoldoutside:warning")),
                        1,
                        1));
        });
    ClientTickEvents.END_CLIENT_TICK.register(
        mc -> {
          if (open) {
            open = false;
            mc.gui.setScreen(new Visuals());
          }
          if (!active()) {
            if (SnowField.world != null) SnowField.reset();
            localSnow = 0;
            return;
          }
          if (mc.player == null || mc.isPaused()) return;
          var feet = mc.player.blockPosition();
          int phase = weather.phase();
          if (mc.player.tickCount % 5 == 0) calm = 1 - Addons.warmth(mc.level, feet);
          if (phase == 0) localSnow = 0;
          else if (mc.player.tickCount % 5 == 0)
            localSnow =
                ((BiomeBlend.Source) mc.level.getChunkAt(feet))
                    .itscoldoutside$blend(mc.level)
                    .weather(feet.getX(), feet.getZ());
          int left = weather.seconds();
          float strength =
              switch (phase) {
                case 0 -> .1f;
                case 1 -> .41f;
                case 2 -> .54f;
                default -> 1f;
              };
          float drift =
              switch (phase) {
                case 0 -> .07f;
                case 1 -> .23f;
                case 2 -> left > 90 ? .4f : .72f;
                default -> 1f;
              };
          float haze = phase == 3 ? 1 : phase == 2 ? (left > 60 ? .19f : .55f) : 0;
          float cold =
              Math.clamp((50 - weather.temperature()) * .009f, 0, phase == 3 ? .46f : .225f);
          intensity += (.1f + (strength - .1f) * (.3f + .7f * localSnow) - intensity) * .08f;
          wind += (.07f + (drift - .07f) * localSnow - wind) * .06f;
          angle += (float) Math.IEEEremainder(weather.heading() - angle, 2 * Math.PI) * .07f;
          mist += (haze * localSnow * calm - mist) * .025f;
          frost += (cold * Settings.frost - frost) * .08f;
          var camera = mc.gameRenderer.mainCamera();
          SnowField.tick(mc.level, camera.position());
          int physical = Climate.hot(mc.level, feet) ? 0 : phase;
          surroundings(mc, physical);
          WindSound.update(
              localSnow * (phase == 1 ? .26f : phase == 2 ? .63f : 1) * (.35f + .65f * calm),
              shelter,
              lee);
          breath(mc, physical);
        });
  }

  private static void surroundings(Minecraft mc, int phase) {
    var p = mc.player;
    var eye = p.getEyePosition();
    var fromWind = eye.add(-5 * Math.cos(angle), 0, -5 * Math.sin(angle));
    boolean blocked =
        phase > 0
            && mc.level
                    .clip(
                        new ClipContext(
                            eye, fromWind, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p))
                    .getType()
                == HitResult.Type.BLOCK;
    if (p.tickCount % 4 == 0) {
      enclosure = Shelter.enclosure(p, eye);
      underground = Shelter.underground(p, eye);
    }

    exposed =
        phase == 3
            && calm > .5f
            && !blocked
            && !Climate.covered(mc.level, BlockPos.containing(eye));
    shelter += (enclosure - shelter) * .12f;
    lee += ((blocked ? 1 : 0) - lee) * .18f;
    clearDistance = 14 * shelter;
  }

  public static float terrainShelter(float ticks) {
    if (!Minecraft.getInstance().isPaused()) {
      float dt = Math.clamp(ticks, 0, 2);
      fogShelter += Math.clamp(underground - fogShelter, -dt / 60, dt / 36);
    }
    return fogShelter * fogShelter * (3 - 2 * fogShelter);
  }

  public static Vec2 resist(LocalPlayer p, Vec2 input) {
    if (!exposed
        || p.isCreative()
        || p.isSpectator()
        || p.isPassenger()
        || !p.onGround()
        || p.isInLiquid()
        || p.isShiftKeyDown()
        || p.getAbilities().flying
        || input.lengthSquared() < .001f) return input;
    double relative = angle - Math.toRadians(p.getYRot());
    float cos = (float) Math.cos(relative), sin = (float) Math.sin(relative);
    float drag = Math.max(0, -(input.x * cos + input.y * sin)) * (.035f + .025f * SnowField.gust);
    // Walking, the wind also nudges you downwind, harder in gusts. Standing still it can't move you.
    float push = (.04f + .05f * SnowField.gust) * input.length();
    return new Vec2(input.x * (1 - drag) + cos * push, input.y * (1 - drag) + sin * push);
  }

  private static void breath(Minecraft mc, int phase) {
    var p = mc.player;
    if (p.isSpectator()
        || !p.isAlive()
        || p.isUnderWater()
        || p.isInLava()
        || p.isSleeping()
        || weather.temperature() >= 50
        || phase == 0
        || --nextBreath > 0) return;
    var random = p.getRandom();
    nextBreath = (p.isSprinting() ? 24 : 57) + random.nextInt(12);
    var look = p.getLookAngle();
    var mouth = p.getEyePosition().add(look.scale(.38)).add(0, -.17, 0);
    if (!mc.level.getBlockState(BlockPos.containing(mouth)).isAir()) return;
    for (int i = 0; i < 4; i++) {
      var motion =
          look.scale(.033 + .012 * i)
              .add(
                  random.nextGaussian() * .008,
                  .008 + random.nextDouble() * .009,
                  random.nextGaussian() * .008);
      mc.particleEngine.add(new Breath(mc.level, mouth, motion, 14 + i * 3));
    }
  }
}
