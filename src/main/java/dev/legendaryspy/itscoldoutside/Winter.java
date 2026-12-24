package dev.legendaryspy.itscoldoutside;

import static dev.legendaryspy.itscoldoutside.Climate.*;
import static dev.legendaryspy.itscoldoutside.Climate.Phase.*;

import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;

public final class Winter implements ModInitializer {
  static final AttachmentType<Double> TEMP =
      AttachmentRegistry.createPersistent(Identifier.parse("itscoldoutside:warmth_v1"), Codec.DOUBLE);
  static final AttachmentType<List<Integer>> CLOCK =
      AttachmentRegistry.createPersistent(
          Identifier.parse("itscoldoutside:clock_v1"), Codec.INT.listOf());
  static final AttachmentType<Stay> STAY =
      AttachmentRegistry.createDefaulted(Identifier.parse("itscoldoutside:stay"), Stay::new);

  static class Stay {
    int exposure, interval;
    BlockPos previous;
    Phase last;
    boolean active;

    void reset() {
      exposure = interval = 0;
    }
  }

  static int roll(ServerLevel l, int min, int max) {
    return min + l.getRandom().nextInt(max - min + 1);
  }

  static List<Integer> clock(ServerLevel l) {
    return l.getAttachedOrCreate(
        CLOCK, () -> List.of(roll(l, Settings.intervalMin, Settings.intervalMax), 0, 0, 0));
  }

  public static Phase phase(ServerLevel l) {
    if (!l.getWeatherData().isRaining()) return CLEAR;
    var c = clock(l);
    return c.get(1) > 0 ? WARNING : c.get(2) > 0 ? BLIZZARD : SNOW;
  }

  static void start(ServerLevel l, int warning) {
    int length = roll(l, Settings.durationMin, Settings.durationMax);
    l.setAttached(
        CLOCK,
        List.of(
            roll(l, Settings.intervalMin, Settings.intervalMax),
            warning,
            length,
            l.getRandom().nextInt(6283)));
    l.getWeatherData()
        .setRainTime(Math.max(l.getWeatherData().getRainTime(), (warning + length + 1) * 20));
  }

  public static void syncWeather(ServerLevel l, Phase mode, int duration) {
    l.removeAttached(CLOCK);
    if (mode == WARNING || mode == BLIZZARD) {
      start(l, mode == WARNING ? Settings.warning : 0);
      if (mode == BLIZZARD) {
        var c = clock(l);
        int ticks = duration > 0 ? duration : c.get(2) * 20;
        l.getWeatherData().setRainTime(ticks);
        l.getWeatherData().setThunderTime(ticks);
        l.setAttached(CLOCK, List.of(c.get(0), 0, (int) Math.ceil(ticks / 20.0), c.get(3)));
      }
    }
    for (var p : l.players()) tick(p, false, true, false);
  }

  static void advance(ServerLevel l) {
    var c = clock(l);
    int wait = c.get(0), warning = c.get(1), storm = c.get(2), angle = c.get(3);
    var data = l.getWeatherData();
    if (!data.isRaining()) warning = storm = 0;
    if (!l.players().isEmpty()) {
      if (warning > 0) warning--;
      else if (storm > 0) storm--;
      else if (l.getGameRules().get(GameRules.ADVANCE_WEATHER)) {
        wait = Math.max(0, wait - 1);
        angle = (angle + 3) % 6283;
        if ((wait == 0
                || (data.isThundering()
                    && data.isRaining()
                    && wait <= Settings.intervalMax - Settings.intervalMin
                    && wait <= 300))
            && data.getClearWeatherTime() == 0) {
          if (!data.isRaining())
            l.getServer().setWeatherParameters(0, 20 * Settings.warning, true, false);
          start(l, Settings.warning);
          return;
        }
      }
    }
    l.setAttached(CLOCK, List.of(wait, warning, storm, angle));
  }

  public static boolean eligible(ServerPlayer p) {
    return p.level().dimension() == Level.OVERWORLD
        && !p.isCreative()
        && !p.isSpectator()
        && p.isAlive();
  }

  static Sample sample(ServerPlayer p) {
    var l = p.level();
    var feet = p.blockPosition();
    var floor = l.getBlockState(feet.below());
    Ground ground = Ground.BARE;
    if (!(p.getVehicle() instanceof AbstractMinecart)) {
      if (l.getBlockState(feet).is(Blocks.SNOW)
          || floor.is(Blocks.SNOW)
          || floor.is(Blocks.SNOW_BLOCK)) ground = Ground.SNOW;
      else if (floor.is(BlockTags.ICE)) ground = Ground.ICE;
    }
    var plain =
        new Sample(
            hot(l, feet) ? CLEAR : phase(l),
            ground,
            covered(l, BlockPos.containing(p.getEyePosition())),
            Math.max(Heat.weight(p), Addons.warmth(l, feet)),
            0);
    double base = plain.base();
    double target = Addons.target(p, base);
    return target == base
        ? plain
        : new Sample(plain.phase(), ground, plain.roof(), plain.heat(), target - base);
  }

  public static double temp(ServerPlayer p) {
    return p.getAttachedOrElse(TEMP, 50.0);
  }

  public static boolean safe(ServerPlayer p) {
    if (!eligible(p) || temp(p) >= 25) return true;
    if (phase(p.level()) == BLIZZARD && sample(p).dangerous()) return false;
    p.getAttachedOrCreate(STAY).reset();
    return true;
  }

  static void tick(ServerPlayer p, boolean second, boolean transition, boolean cue) {
    var stay = p.getAttachedOrCreate(STAY);
    if (p.level().dimension() != Level.OVERWORLD) {
      stay.reset();
      stay.active = false;
      stay.previous = null;
      return;
    }
    boolean play = eligible(p);
    if (play) Deposits.walk(p, stay);
    else {
      stay.reset();
      stay.previous = null;
    }
    var current = phase(p.level());
    if (stay.exposure > 0
        && (current != BLIZZARD
            || covered(p.level(), BlockPos.containing(p.getEyePosition()))
            || hot(p.level(), p.blockPosition()))) stay.reset();
    if (second && play) {
      var s = sample(p);
      double t = s.advance(temp(p));
      p.setAttached(TEMP, t);
      if (!s.dangerous()) stay.reset();
      else if (++stay.exposure >= Settings.grace && t < 10 && ++stay.interval >= Settings.hit) {
        stay.interval = 0;
        float hit = Math.min(Settings.damage, p.getHealth() - Addons.floor(p, Settings.floor));
        if (hit > 0) p.hurtServer(p.level(), p.damageSources().freeze(), hit);
      }
    }
    if (!stay.active || second || transition || cue || current != stay.last) {
      var l = p.level();
      var c = clock(l);
      var phase = phase(l);
      ServerPlayNetworking.send(
          p,
          new Forecast(
              phase.ordinal(),
              c.get(phase == WARNING ? 1 : 2),
              c.get(3) / 1000f,
              play ? (float) temp(p) : 50,
              cue && !hot(l, p.blockPosition())));
      stay.active = true;
      stay.last = current;
    }
  }

  public void onInitialize() {
    Settings.initialize();
    Ice.register();
    Embers.register();
    PayloadTypeRegistry.clientboundPlay().register(Forecast.TYPE, Forecast.CODEC);
    PayloadTypeRegistry.clientboundPlay().register(ShowVisuals.TYPE, ShowVisuals.CODEC);
    ServerPlayConnectionEvents.JOIN.register(
        (handler, sender, server) -> {
          if (!ServerPlayNetworking.canSend(handler, Forecast.TYPE))
            handler.disconnect(
                Component.literal(
                    "Install It's Cold Outside for 26.4 (protocol 1)."));
        });
    ServerTickEvents.START_SERVER_TICK.register(server -> Deposits.reset());
    ServerTickEvents.END_SERVER_TICK.register(
        server -> {
          var l = server.overworld();
          var before = phase(l);
          var previous = l.getAttached(CLOCK);
          if (before == CLEAR && previous != null && (previous.get(1) > 0 || previous.get(2) > 0))
            l.setAttached(CLOCK, List.of(previous.get(0), 0, 0, previous.get(3)));
          boolean beat = server.getTickCount() % 20 == 0;
          if (beat) advance(l);
          if (beat && phase(l) == BLIZZARD) Flames.tick(l);
          boolean cue = beat && phase(l) == WARNING && clock(l).get(1) == 30;
          for (var p : server.getPlayerList().getPlayers())
            tick(p, (server.getTickCount() + p.getId()) % 20 == 0, before != phase(l), cue);
        });
    CommandRegistrationCallback.EVENT.register(
        (dispatcher, context, env) -> {
          dispatcher.register(
              Commands.literal("winter")
                  .then(
                      Commands.literal("visuals")
                          .executes(
                              ctx -> {
                                ServerPlayNetworking.send(
                                    ctx.getSource().getPlayerOrException(), ShowVisuals.INSTANCE);
                                return 1;
                              }))
                  .then(
                      Commands.literal("status")
                          .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                          .executes(ctx -> status(ctx.getSource())))
                  // Blizzards are thunderstorms and snow is rain, so /weather covers the rest.
                  .then(
                      Commands.literal("warning")
                          .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                          .executes(
                              ctx -> {
                                var server = ctx.getSource().getServer();
                                server.setWeatherParameters(0, 12000, true, false);
                                syncWeather(server.overworld(), WARNING, -1);
                                ctx.getSource()
                                    .sendSuccess(
                                        () -> Component.literal("Blizzard warning started"), true);
                                return 1;
                              })));
        });
  }

  private static int status(CommandSourceStack src) {
    var l = src.getServer().overworld();
    var p = src.getPlayer();
    var c = clock(l);
    String report =
        String.format(
            Locale.ROOT,
            "%s cooldown=%ds warning=%ds storm=%ds heading=%.2f samples=%d edits=%d",
            phase(l),
            c.get(0),
            c.get(1),
            c.get(2),
            c.get(3) / 1000.0,
            Deposits.samples,
            Deposits.edits);
    if (p != null && p.level() == l) {
      var s = sample(p);
      var stay = p.getAttachedOrCreate(STAY);
      report +=
          String.format(
              Locale.ROOT,
              " local=%s T=%.1f target=%.1f roof=%b ground=%s campfire=%.2f grace=%ds",
              s.phase(),
              temp(p),
              s.target(),
              s.roof(),
              s.ground(),
              s.heat(),
              Math.max(0, Settings.grace - stay.exposure));
    }
    var message = Component.literal(report);
    src.sendSuccess(() -> message, false);
    return 1;
  }
}
