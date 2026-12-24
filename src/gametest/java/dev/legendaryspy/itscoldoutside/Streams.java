package dev.legendaryspy.itscoldoutside;

import java.util.*;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * What freezes and what doesn't, with COLD_STREAMS=1. With Rivers & Streams in COLD_MODS it also checks that mod's
 * streams on real terrain: they stay open, thaw if an older version froze them, and carry items at a sane speed.
 */
final class Streams {
  /** Where two streams join on seed 42. */
  static final int X = 7829, Z = 5409, R = 5;

  static List<String> run(ClientGameTestContext c) {
    var failures = new ArrayList<String>();
    try (var world =
        c.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(s -> s.setSeed("42"))
            .create()) {
      var s = world.getServer();
      s.runCommand("gamemode spectator @a");
      s.runCommand("time set noon");
      s.runCommand("gamerule advance_weather false");
      s.runCommand("tp @a " + X + " 150 " + Z);
      c.waitFor(
          mc -> {
            var l = mc.level;
            for (int i = 0; l != null && i < 81; i++)
              if (!l.getChunkSource().hasChunk((X >> 4) - 4 + i % 9, (Z >> 4) - 4 + i / 9)) return false;
            return l != null;
          },
          1200);
      s.runCommand("weather rain");
      c.waitTicks(20);
      var moving = s.computeOnServer(m -> moving(m.overworld()));
      report(failures, "stream water found", moving.size(), moving.size() > 30 || !rivers());
      if (!moving.isEmpty()) {
        report(failures, "places where currents meet", s.computeOnServer(m -> joins(m.overworld(), moving)), true);
        snow(s, 40);
        report(failures, "stream blocks frozen", frozen(s, moving), frozen(s, moving) == 0);
        s.runCommand("weather clear");
        c.waitTicks(100);
        ride(c, s, moving, failures);
      }
      s.runCommand("weather rain");
      ponds(c, s, failures);
      beach(c, s, failures);
    }
    return failures;
  }

  static boolean rivers() {
    return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("riversandstreams");
  }

  static void report(List<String> failures, String what, Object got, boolean ok) {
    System.out.println("COLD " + what + ": " + got + (ok ? "" : " FAIL"));
    if (!ok) failures.add(what);
  }

  /** Open water with a current that isn't vanilla's, whose currents all have length one. */
  static List<BlockPos> moving(ServerLevel l) {
    var out = new ArrayList<BlockPos>();
    for (int x = X - R * 16; x < X + R * 16; x++)
      for (int z = Z - R * 16; z < Z + R * 16; z++) {
        var p = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(x, 0, z)).below();
        var fluid = l.getFluidState(p);
        if (!l.getBlockState(p).is(Blocks.WATER) || !fluid.isSource()) continue;
        double flow = fluid.getFlow(l, p).length();
        if (flow > .2 && Math.abs(flow - 1) > .01) out.add(p);
      }
    return out;
  }

  /** Blocks whose current turns sharply from a neighbor's. */
  static int joins(ServerLevel l, List<BlockPos> water) {
    int n = 0;
    for (var p : water)
      for (var q : List.of(p.east(), p.south())) {
        var a = l.getFluidState(p).getFlow(l, p).normalize();
        var b = l.getFluidState(q);
        if (!b.isEmpty() && b.getFlow(l, q).length() > .2 && a.dot(b.getFlow(l, q).normalize()) < .7) n++;
      }
    return n;
  }

  static int frozen(TestServerContext s, List<BlockPos> water) {
    return s.computeOnServer(
        m -> (int) water.stream().filter(p -> m.overworld().getBlockState(p).is(Blocks.ICE)).count());
  }

  /** What a long snowfall does to every column around the river. */
  static void snow(TestServerContext s, int passes) {
    s.runOnServer(
        m -> {
          for (int i = 0; i < passes; i++)
            for (int x = X - R * 16; x < X + R * 16; x++)
              for (int z = Z - R * 16; z < Z + R * 16; z++) {
                Deposits.reset();
                Deposits.sample(m.overworld(), new BlockPos(x, 0, z));
              }
        });
  }

  static void ride(
      ClientGameTestContext c, TestServerContext s, List<BlockPos> water, List<String> failures) {
    var items =
        s.computeOnServer(
            m -> {
              var out = new ArrayList<ItemEntity>();
              for (int i = 0; i < 60; i++) {
                var p = water.get(i * water.size() / 60);
                // One of each item, so they don't merge.
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.byId(i + 1);
                var e = new ItemEntity(m.overworld(), p.getX() + .5, p.getY() + .7, p.getZ() + .5, new ItemStack(item), 0, 0, 0);
                m.overworld().addFreshEntity(e);
                out.add(e);
              }
              return out;
            });
    double fastest = 0, sum = 0;
    int n = 0;
    var from = s.computeOnServer(m -> items.stream().map(e -> e.position()).toList());
    for (int t = 0; t < 200; t++) {
      c.waitTick();
      double[] now =
          s.computeOnServer(
              m -> items.stream().filter(e -> e.isAlive() && e.isInWater()).mapToDouble(e -> e.getDeltaMovement().horizontalDistance()).toArray());
      for (double v : now) {
        fastest = Math.max(fastest, v);
        sum += v;
        n++;
      }
    }
    double far =
        s.computeOnServer(
            m -> {
              double d = 0;
              for (int i = 0; i < items.size(); i++) d = Math.max(d, items.get(i).position().distanceTo(from.get(i)));
              return d;
            });
    report(failures, "fastest item, blocks/s", String.format("%.1f", fastest * 20), fastest * 20 < 5);
    report(failures, "average item, blocks/s", String.format("%.1f", sum / Math.max(1, n) * 20), true);
    report(failures, "farthest item, blocks", String.format("%.1f", far), far > 5);
  }

  /** Small scenes on a platform in the sky. */
  static void ponds(ClientGameTestContext c, TestServerContext s, List<String> failures) {
    int x = X - 30, z = Z - 30, y = 200;
    s.runCommand("fillbiome " + (x - 4) + " 190 " + (z - 4) + " " + (x + 60) + " 210 " + (z + 40) + " plains");
    s.runCommand("fill " + x + " 197 " + z + " " + (x + 50) + " 200 " + (z + 30) + " dirt");
    pool(s, x + 3, y, z + 3, 8, 8); // a pond
    pool(s, x + 16, y, z + 3, 2, 2); // a well
    pool(s, x + 22, y, z + 3, 1, 14); // a crop channel
    s.runCommand("fill " + (x + 23) + " 200 " + (z + 3) + " " + (x + 24) + " 200 " + (z + 16) + " farmland");
    pool(s, x + 30, y, z + 3, 8, 8); // a pond with a stream running out of it
    s.runCommand("setblock " + (x + 38) + " 200 " + (z + 6) + " air");
    s.runCommand("fill " + (x + 39) + " 200 " + (z + 6) + " " + (x + 44) + " 200 " + (z + 6) + " air");
    // An ordinary water channel, to compare with and without Rivers & Streams.
    s.runCommand("fill " + (x + 40) + " 200 " + (z + 20) + " " + (x + 47) + " 200 " + (z + 20) + " air");
    s.runCommand("setblock " + (x + 40) + " 200 " + (z + 20) + " water");
    c.waitTicks(60);
    s.runCommand("summon item " + (x + 40.5) + " 200.6 " + (z + 20.5) + " {Item:{id:stick},Tags:[channel]}");
    c.waitTicks(40);
    double went =
        s.computeOnServer(m -> {
          for (var e : m.overworld().getAllEntities())
            if (e instanceof ItemEntity i && i.getItem().is(Items.STICK) && i.getY() > 199) return e.getX() - x - 40.5;
          return -1.0;
        });
    report(failures, "ordinary channel, blocks in 40 ticks", String.format("%.2f", went), went > 1);
    var l = s.computeOnServer(m -> m.overworld());
    s.runOnServer(m -> freeze(l, x, z));
    report(failures, "pond ice", ice(s, x + 3, z + 3, 8, 8), ice(s, x + 3, z + 3, 8, 8) > 20);
    report(failures, "well ice", ice(s, x + 16, z + 3, 2, 2), ice(s, x + 16, z + 3, 2, 2) == 0);
    report(failures, "crop channel ice", ice(s, x + 22, z + 3, 1, 14), ice(s, x + 22, z + 3, 1, 14) == 0);
    report(failures, "outlet ice", ice(s, x + 37, z + 6, 1, 1), ice(s, x + 37, z + 6, 1, 1) == 0);
    // An older version froze the channel; ice in someone's build stays.
    String channel = "fill " + (x + 22) + " 200 " + (z + 3) + " " + (x + 22) + " 200 " + (z + 16) + " ice";
    s.runCommand(channel);
    s.runCommand("fill " + (x + 3) + " 200 " + (z + 20) + " " + (x + 8) + " 200 " + (z + 25) + " ice");
    s.runCommand("fill " + (x + 26) + " 201 " + (z + 3) + " " + (x + 26) + " 201 " + (z + 12) + " ice");
    thaw(c, s, x, z);
    report(failures, "old crop channel ice left", ice(s, x + 22, z + 3, 1, 14), ice(s, x + 22, z + 3, 1, 14) == 0);
    report(failures, "built ice kept", ice(s, x + 3, z + 20, 6, 6), ice(s, x + 3, z + 20, 6, 6) == 36);
    int path = s.computeOnServer(m -> {
      int n = 0;
      for (int i = 3; i <= 12; i++) if (l.getBlockState(new BlockPos(x + 26, 201, z + i)).is(Blocks.ICE)) n++;
      return n;
    });
    report(failures, "raised ice path by a field kept", path, path == 10);
    s.runCommand(channel);
    s.runOnServer(m -> freeze(l, x, z));
    report(failures, "ice placed later kept", ice(s, x + 22, z + 3, 1, 14), ice(s, x + 22, z + 3, 1, 14) == 14);
  }

  /** The first snowfall after an update, over a scene's chunks: they thaw one a tick. */
  static void thaw(ClientGameTestContext c, TestServerContext s, int x, int z) {
    for (int dx = 0; dx <= 64; dx += 16)
      for (int dz = 0; dz <= 48; dz += 16) {
        var p = new BlockPos(x + dx, 0, z + dz);
        s.runOnServer(
            m -> {
              m.overworld().getChunkAt(p).removeAttached(Ice.THAWED);
              Deposits.reset();
              Deposits.sample(m.overworld(), p);
            });
        c.waitTicks(2);
        s.runOnServer(
            m -> {
              Deposits.reset();
              Deposits.sample(m.overworld(), p);
            });
        c.waitTicks(1);
      }
  }

  /** Sea level water in a bank biome beside a river stays open; a lake at the same height freezes. */
  static void beach(ClientGameTestContext c, TestServerContext s, List<String> failures) {
    int x = X - 60, z = Z + 30, y = 62;
    s.runCommand("fillbiome " + (x - 24) + " 56 " + (z - 24) + " " + (x + 32) + " 67 " + (z + 24) + " plains");
    s.runCommand("fill " + (x - 2) + " 58 " + (z - 2) + " " + (x + 9) + " 62 " + (z + 9) + " dirt");
    s.runCommand("fill " + (x - 2) + " 63 " + (z - 2) + " " + (x + 9) + " 200 " + (z + 9) + " air");
    pool(s, x, y, z, 8, 8);
    s.runCommand("fillbiome " + (x + 12) + " 56 " + z + " " + (x + 16) + " 67 " + (z + 8) + " river");
    c.waitTicks(20);
    int sea = s.computeOnServer(m -> m.overworld().getSeaLevel());
    report(failures, "sea level", sea, sea == y + 1);
    report(failures, "riverbank ice", shoreline(s, x, z), shoreline(s, x, z) == 0);
    s.runCommand("fill " + x + " 62 " + z + " " + (x + 1) + " 62 " + (z + 7) + " ice");
    thaw(c, s, x, z);
    report(failures, "old riverbank ice left", shoreline(s, x, z), shoreline(s, x, z) == 0);
    s.runCommand("fillbiome " + (x + 12) + " 56 " + z + " " + (x + 16) + " 67 " + (z + 8) + " plains");
    report(failures, "sea level lake ice", shoreline(s, x, z), shoreline(s, x, z) > 20);
  }

  private static int shoreline(TestServerContext s, int x, int z) {
    return s.computeOnServer(
        m -> {
          var l = m.overworld();
          int n = 0;
          for (int i = 0; i < 80; i++)
            for (var p : BlockPos.betweenClosed(x, 62, z, x + 7, 62, z + 7)) {
              Deposits.reset();
              Deposits.sample(l, p);
            }
          for (var p : BlockPos.betweenClosed(x, 62, z, x + 7, 62, z + 7)) if (l.getBlockState(p).is(Blocks.ICE)) n++;
          return n;
        });
  }

  static void pool(TestServerContext s, int x, int y, int z, int w, int d) {
    s.runCommand("fill " + x + " " + y + " " + z + " " + (x + w - 1) + " " + y + " " + (z + d - 1) + " water");
  }

  static void freeze(ServerLevel l, int x, int z) {
    for (int i = 0; i < 80; i++)
      for (int dx = 0; dx <= 50; dx++)
        for (int dz = 0; dz <= 30; dz++) {
          Deposits.reset();
          Deposits.sample(l, new BlockPos(x + dx, 0, z + dz));
        }
  }

  static int ice(TestServerContext s, int x, int z, int w, int d) {
    return s.computeOnServer(
        m -> {
          int n = 0;
          for (var p : BlockPos.betweenClosed(x, 200, z, x + w - 1, 200, z + d - 1))
            if (m.overworld().getBlockState(p).is(Blocks.ICE)) n++;
          return n;
        });
  }
}
