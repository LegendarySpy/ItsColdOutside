package dev.legendaryspy.itscoldoutside;

import java.util.ArrayList;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Scripted checks with screenshots. With COLD_SETUP set it only creates the survival world
 * that ./play.sh opens.
 */
public class Preview implements FabricClientGameTest {
  private final ArrayList<String> failures = new ArrayList<>();

  public void runTest(ClientGameTestContext c) {
    if (System.getenv("COLD_SETUP") != null) {
      setup(c);
      return;
    }
    if (System.getenv("COLD_PERF") != null) {
      perf(c);
      return;
    }
    if (System.getenv("COLD_STREAMS") != null) {
      failures.addAll(Streams.run(c));
      if (!failures.isEmpty()) throw new AssertionError(String.join(", ", failures));
      return;
    }
    if (System.getenv("COLD_SKY") != null) {
      try (var world = c.worldBuilder().create()) {
        world.getConnection().waitForChunksDownload();
        world.getServer().runCommand("fill -40 119 40 60 119 110 grass_block");
        bare(c, world.getServer());
        sky(c, world.getServer());
      }
      if (!failures.isEmpty()) throw new AssertionError(String.join(", ", failures));
      return;
    }
    if (System.getenv("COLD_WATER") != null) {
      try (var world = c.worldBuilder().create()) {
        world.getConnection().waitForChunksDownload();
        world.getServer().runCommand("time set noon");
        world.getServer().runCommand("fill 30 119 40 60 119 75 grass_block");
        underwater(c, world.getServer());
      }
      if (!failures.isEmpty()) throw new AssertionError(String.join(", ", failures));
      return;
    }
    try (var world = c.worldBuilder().create()) {
      var s = world.getServer();
      world.getConnection().waitForChunksDownload();
      s.runCommand("gamemode creative @a");
      s.runCommand("time set noon");
      s.runCommand("weather clear");
      s.runCommand("fill -40 119 40 60 119 110 grass_block");
      s.runCommand("fill -14 136 68 -1 136 82 glass");
      s.runCommand("setblock 20 120 75 glowstone");
      s.runCommand("fill -3 120 58 3 120 62 snow");
      s.runCommand("fill -3 120 64 3 120 66 snow_block");
      s.runCommand("setblock 10 126 75 oak_leaves[persistent=false]");
      s.runCommand("fillbiome 20 110 90 60 130 110 minecraft:desert");
      s.runCommand("place feature minecraft:oak 6 120 66");
      s.runCommand("place feature minecraft:spruce -8 120 62");
      // Real snow on half the oak's crown; the other half shows white leaves without clumps.
      s.runCommand("fill 3 121 62 6 132 70 snow replace air");
      // A leaf wall, snowed on over its left half, with sugar cane beside it.
      s.runCommand("fill -31 120 90 -25 122 90 oak_leaves[persistent=true]");
      s.runCommand("setblock -31 123 90 snow[layers=8]");
      s.runCommand("setblock -30 123 90 snow[layers=6]");
      s.runCommand("setblock -29 123 90 snow[layers=4]");
      s.runCommand("setblock -28 123 90 snow[layers=2]");
      s.runCommand("setblock -31 120 87 poppy");
      s.runCommand("setblock -30 120 87 red_mushroom");
      s.runCommand("setblock -29 120 87 sweet_berry_bush[age=3]");
      s.runCommand("setblock -28 120 87 fern");
      s.runCommand("setblock -27 119 87 coarse_dirt");
      s.runCommand("setblock -26 119 87 dirt");
      // Leaves running out from under the glass roof, to show the edge blending.
      s.runCommand("fill -11 135 75 -18 135 75 oak_leaves[persistent=true]");
      s.runCommand("setblock -24 119 89 water");
      s.runCommand("fill -24 120 88 -24 122 88 sugar_cane");
      s.runCommand("tp @a 0.5 132 50 0 30");
      world.getConnection().waitForChunksRender(20 * 120);
      c.waitTicks(40);
      c.takeScreenshot("ground");

      expect(c, "open", 6, 75, true);
      expect(c, "glass roof", -6, 75, false);
      expect(c, "lamp light", 20, 76, false);
      expect(c, "past the light", 20, 80, true);
      expect(c, "natural canopy", 10, 75, true);
      expect(c, "desert", 40, 100, false);
      expect(c, "unloaded", 50000, 50000, true);

      s.runCommand("fill -14 136 68 -1 136 82 air");
      c.waitTicks(20);
      expect(c, "roof removed", -6, 75, true);
      c.takeScreenshot("roof-removed");
      s.runCommand("fill -14 136 68 -1 136 82 glass");
      c.waitTicks(20);
      expect(c, "roof restored", -6, 75, false);

      c.runOnClient(mc -> mc.player.connection.sendCommand("winter visuals"));
      c.waitTicks(10);
      boolean opened = c.computeOnClient(mc -> mc.gui.screen() instanceof Visuals);
      System.out.println("COLD visuals screen=" + opened);
      if (!opened) failures.add("visuals");
      c.takeScreenshot("visuals");
      c.runOnClient(mc -> mc.gui.setScreen(null));

      s.runCommand("weather thunder");
      s.runCommand("tp @a 4.5 121 60 0 -10");
      c.waitTicks(60);
      c.takeScreenshot("trees-storm");
      s.runCommand("weather clear");
      s.runCommand("gamemode spectator @a");
      s.runCommand("tp @a 14.5 129 58.5 45 18");
      c.waitTicks(20);
      c.takeScreenshot("tree-caps");
      s.runCommand("tp @a -27.5 122.8 83.5 0 24");
      c.waitTicks(10);
      c.takeScreenshot("leaf-close");
      s.runCommand("fill -37 119 84 -36 119 86 coarse_dirt");
      s.runCommand("fill -35 119 84 -34 119 86 dirt");
      s.runCommand("tp @a -35 122.5 82 0 55");
      c.waitTicks(10);
      c.takeScreenshot("soil");
      s.runCommand("tp @a -14.5 133.5 72 0 10");
      c.waitTicks(10);
      c.takeScreenshot("leaf-roof-edge");
      s.runCommand("gamemode creative @a");
      s.runCommand("fill 9 121 73 11 121 73 oak_leaves");
      s.runCommand("fill 9 120 73 11 120 73 grass_block");
      s.runCommand("tp @a 10.5 120 70.5 0 20");
      c.waitTicks(10);
      s.runCommand("fill 9 121 73 11 121 73 air destroy");
      s.runCommand("fill 9 120 73 11 120 73 air destroy");
      c.waitTicks(2);
      c.takeScreenshot("leaf-particles");

      s.runCommand("weather clear");
      s.runCommand("tp @a 3.5 128 70.5 90 45");
      c.waitTicks(30);
      c.takeScreenshot("roof-edge");

      // Shore ice: a 7x7 pond freezes two blocks in from its banks and leaves the middle open.
      s.runCommand("fill 40 119 45 46 119 51 water");
      s.runCommand("weather rain");
      boolean[] ice =
          s.computeOnServer(
              server -> {
                var l = server.overworld();
                for (int i = 0; i < 400; i++)
                  for (int x = 40; x <= 46; x++)
                    for (int z = 45; z <= 51; z++) {
                      Deposits.reset();
                      Ice.tend(l, new BlockPos(x, 119, z));
                    }
                return new boolean[] {
                  l.getBlockState(new BlockPos(40, 119, 48)).is(Blocks.ICE),
                  l.getBlockState(new BlockPos(43, 119, 48)).is(Blocks.WATER)
                };
              });
      System.out.println("COLD shore ice=" + ice[0] + " open middle=" + ice[1]
          + (ice[0] && ice[1] ? "" : " FAIL"));
      if (!ice[0] || !ice[1]) failures.add("shore ice");
      // A long blizzard on snowy plains tops out at three layers, built evenly with its neighbors.
      s.runCommand("fillbiome 26 110 46 34 130 54 minecraft:snowy_plains");
      s.runCommand("weather thunder");
      int depth =
          s.computeOnServer(
              server -> {
                var l = server.overworld();
                var spot = new BlockPos(30, 120, 50);
                for (int i = 0; i < 400; i++)
                  for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                      Deposits.reset();
                      Deposits.sample(l, spot.offset(dx, 0, dz));
                    }
                // A lone column can't outgrow bare ground around it.
                var lone = new BlockPos(30, 120, 40);
                for (int i = 0; i < 100; i++) {
                  Deposits.reset();
                  Deposits.sample(l, lone);
                }
                if (l.getBlockState(lone).getValueOrElse(SnowLayerBlock.LAYERS, 0) > 1) return -1;
                int layers = 0;
                for (int y = 120; y < 124; y++)
                  layers += l.getBlockState(spot.atY(y)).getValueOrElse(SnowLayerBlock.LAYERS, 0);
                return layers;
              });
      boolean deep = depth >= 2 && depth <= 3;
      System.out.println("COLD blizzard depth=" + depth + (deep ? "" : " FAIL"));
      if (!deep) failures.add("blizzard depth");
      // Blizzard wind puts out exposed flames; leaves and a roof protect theirs.
      s.runCommand("setblock 50 120 70 torch");
      s.runCommand("setblock 50 120 74 campfire");
      s.runCommand("setblock 52 120 72 candle[lit=true]");
      s.runCommand("fill 53 120 69 55 121 71 oak_leaves[persistent=true]");
      s.runCommand("setblock 54 120 70 torch");
      s.runCommand("setblock 54 121 70 air");
      s.runCommand("setblock 54 120 74 campfire");
      s.runCommand("setblock 54 122 74 stone");
      s.runCommand("tp @a 52 126 72");
      String flames =
          s.computeOnServer(
              server -> {
                var l = server.overworld();
                // Wind from the west, so the leaves east of the open flames never shelter them.
                var clock = Winter.clock(l);
                l.setAttached(Winter.CLOCK, java.util.List.of(clock.get(0), clock.get(1), clock.get(2), 0));
                for (int i = 0; i < 600; i++) Flames.tick(l);
                var torch = new BlockPos(50, 120, 70);
                return "" + !Embers.burnt(l, torch)
                    + l.getBlockState(new BlockPos(50, 120, 74)).getValue(CampfireBlock.LIT)
                    + l.getBlockState(new BlockPos(52, 120, 72)).getValue(CandleBlock.LIT)
                    + l.getBlockState(new BlockPos(54, 120, 70)).is(Blocks.TORCH)
                    + l.getBlockState(new BlockPos(54, 120, 74)).getValue(CampfireBlock.LIT);
              });
      boolean doused = flames.equals("falsefalsefalsetruetrue");
      System.out.println("COLD flames open out, sheltered lit=" + doused + (doused ? "" : " FAIL " + flames));
      if (!doused) failures.add("flames");
      // A burnt-out torch stays a torch but goes dark, on the server and in the picture.
      c.waitTicks(20);
      String dark =
          s.computeOnServer(
              server -> {
                var l = server.overworld();
                var torch = new BlockPos(50, 120, 70);
                return l.getBlockState(torch).is(Blocks.TORCH) + " light=" + l.getBrightness(LightLayer.BLOCK, torch);
              });
      int light = Integer.parseInt(dark.substring(dark.indexOf('=') + 1));
      boolean out = dark.startsWith("true") && light <= 11;
      System.out.println("COLD burnt torch stays, dark=" + out + " " + dark + (out ? "" : " FAIL"));
      if (!out) failures.add("burnt torch");
      s.runCommand("time set midnight");
      s.runCommand("weather clear");
      // Only the burnt torch nearby, a lit one far behind it for comparison.
      s.runCommand("fill 52 120 69 56 122 75 air");
      s.runCommand("setblock 50 120 74 air");
      s.runCommand("setblock 50 120 62 torch");
      s.runCommand("tp @a 50.5 120.4 71.6 180 40");
      s.runCommand("clear @a");
      c.waitTicks(40);
      int seen =
          c.computeOnClient(
              mc ->
                  net.minecraft.util.LightCoordsUtil.block(
                      net.minecraft.util.LightCoordsUtil.getLightCoords(mc.level, new BlockPos(50, 120, 70))));
      System.out.println("COLD burnt torch drawn light=" + seen + (seen <= 8 ? "" : " FAIL"));
      if (seen > 8) failures.add("burnt torch client light");
      c.takeScreenshot("burnt-torch");
      s.runCommand("setblock 50 120 70 air");
      s.runCommand("setblock 50 120 70 torch");
      c.waitTicks(5);
      boolean fresh = s.computeOnServer(server -> !Embers.burnt(server.overworld(), new BlockPos(50, 120, 70)));
      System.out.println("COLD replaced torch burns=" + fresh + (fresh ? "" : " FAIL"));
      if (!fresh) failures.add("replaced torch");
      s.runCommand("time set noon");
      s.runCommand("weather clear");
      s.runCommand("tp @a 43 126 41 0 50");
      c.waitTicks(10);
      c.takeScreenshot("shore-ice");

      s.runCommand("fill 38 119 98 42 119 102 sand");
      underwater(c, s);
      expect(c, "desert sand", 40, 100, false);
      plants(c, s);
      ground(c, s);
      bamboo(c, s);
      bare(c, s);
      sky(c, s);

      s.runCommand("time set midnight");
      c.waitTicks(10);
      c.takeScreenshot("ground-night");
    }
    if (!failures.isEmpty()) throw new AssertionError(String.join(", ", failures));
  }

  /** Nothing below the surface of a pool is snowy, while its banks are. */
  private void underwater(ClientGameTestContext c, TestServerContext s) {
    s.runCommand("fill 41 115 53 51 118 61 dirt");
    s.runCommand("fill 42 117 54 50 119 60 water");
    String[] floor = {"grass_block", "grass_block[snowy=true]", "dirt", "coarse_dirt", "sand", "podzol"};
    for (int i = 0; i < floor.length; i++)
      s.runCommand("fill " + (43 + i) + " 116 54 " + (43 + i) + " 116 60 " + floor[i]);
    s.runCommand("fill 43 117 55 48 117 55 seagrass");
    // A shallow strip between snowy banks, where Better Snow Coverage draws snow under the seagrass.
    s.runCommand("fill 38 112 62 52 118 68 stone");
    s.runCommand("fill 41 119 63 42 119 63 water");
    s.runCommand("fill 43 119 63 48 119 63 seagrass");
    s.runCommand("fill 42 120 62 49 120 62 snow");
    s.runCommand("fill 42 120 64 49 120 64 snow");
    for (int x = 43; x <= 48; x += 2) {
      s.runCommand("setblock " + x + " 117 57 tall_seagrass[half=lower]");
      s.runCommand("setblock " + x + " 118 57 tall_seagrass[half=upper]");
    }
    s.runCommand("fill 41 120 53 51 120 53 snow");
    s.runCommand("gamemode spectator @a");
    s.runCommand("effect give @a night_vision infinite 0 true");
    c.runOnClient(mc -> mc.gui.hud.toggle());
    s.runCommand("tp @a 46 122.5 51.5 0 50");
    c.waitTicks(20);
    c.takeScreenshot("underwater");
    s.runCommand("tp @a 46 117.9 60.5 180 25");
    c.waitTicks(20);
    c.takeScreenshot("underwater-close");
    s.runCommand("tp @a 41.4 118.15 63.5 -90 25");
    c.waitTicks(20);
    c.takeScreenshot("underwater-shallow");
    // The waterline: snowy grass, dirt and podzol keep a thin lip of snow above the water.
    String[] bank = {"sand", "gravel", "clay", "stone", "dirt", "podzol"};
    for (int i = 0; i < bank.length; i++) s.runCommand("setblock 51 119 " + (54 + i) + " " + bank[i]);
    s.runCommand("tp @a 49.3 118.9 57.6 -75 25");
    c.waitTicks(20);
    c.takeScreenshot("waterline");
    kinds(c, s);
    c.runOnClient(mc -> mc.gui.hud.toggle());
    s.runCommand("effect clear @a night_vision");
    for (int x = 43; x <= 48; x++)
      for (int z = 54; z <= 60; z++) {
        var pos = new BlockPos(x, 116, z);
        if (!c.computeOnClient(mc -> Snowscape.white(mc.level, pos))) continue;
        System.out.println("COLD underwater white at " + pos + " FAIL");
        failures.add("underwater");
        return;
      }
    System.out.println("COLD underwater bare=true");
  }

  /** Close-ups of every kind of plant on snowy ground, then a mixed meadow from standing height. */
  private static void plants(ClientGameTestContext c, TestServerContext s) {
    s.runCommand("setblock -19 119 101 water");
    s.runCommand("fill -19 120 100 -19 122 100 sugar_cane");
    s.runCommand("setblock -18 120 100 short_grass");
    s.runCommand("setblock -17 120 100 tall_grass[half=lower]");
    s.runCommand("setblock -17 121 100 tall_grass[half=upper]");
    s.runCommand("setblock -16 120 100 fern");
    s.runCommand("setblock -15 120 100 large_fern[half=lower]");
    s.runCommand("setblock -15 121 100 large_fern[half=upper]");
    s.runCommand("setblock -11 120 100 sweet_berry_bush[age=3]");
    s.runCommand("setblock -10 120 100 firefly_bush");
    s.runCommand("setblock -9 120 100 poppy");
    s.runCommand("setblock -8 120 100 red_mushroom");
    s.runCommand("setblock -7 120 100 bush");
    String[] meadow = {"short_grass", "short_grass", "short_grass", "fern", "bush", "dandelion"};
    for (int x = -24; x <= -2; x++)
      for (int z = 104; z <= 112; z++) {
        int roll = Math.floorMod(x * 734287 + z * 912931, 17);
        if (roll == 0) {
          s.runCommand("setblock " + x + " 120 " + z + " tall_grass[half=lower]");
          s.runCommand("setblock " + x + " 121 " + z + " tall_grass[half=upper]");
        } else if (roll < 12) s.runCommand("setblock " + x + " 120 " + z + " " + meadow[roll % 6]);
      }
    s.runCommand("gamemode spectator @a");
    c.runOnClient(mc -> mc.gui.hud.toggle());
    s.runCommand("tp @a -16.5 119.7 97.9 0 14");
    c.waitTicks(20);
    c.takeScreenshot("plants-a");
    s.runCommand("tp @a -8.5 119.4 98.3 0 20");
    c.waitTicks(10);
    c.takeScreenshot("plants-b");
    s.runCommand("tp @a -12.5 120.4 94.5 0 16");
    c.waitTicks(10);
    c.takeScreenshot("plants-meadow");
    c.runOnClient(mc -> mc.gui.hud.toggle());
  }

  /**
   * Every kind of ground side by side, raised a block so their sides show, with a snow layer and a
   * snow block for reference, by day and by night.
   */
  /** A bamboo grove and a few cacti, close up and from a distance, by day and by night. */
  private static void bamboo(ClientGameTestContext c, TestServerContext s) {
    for (int x = -38; x <= -31; x++)
      for (int z = 64; z <= 71; z++) {
        int roll = Math.floorMod(x * 734287 + z * 912931, 11);
        if (roll > 3) continue;
        int height = 4 + Math.floorMod(x * 31 + z * 17, 6), age = roll & 1;
        for (int i = 0; i < height; i++) {
          String leaves = i == height - 1 || i == height - 2 ? "large" : i == height - 3 ? "small" : "none";
          s.runCommand("setblock " + x + " " + (120 + i) + " " + z + " bamboo[age=" + age + ",leaves=" + leaves + "]");
        }
      }
    s.runCommand("fill -29 118 59 -26 118 61 stone");
    s.runCommand("fill -29 119 59 -26 119 61 sand");
    s.runCommand("fill -29 120 60 -29 122 60 cactus");
    s.runCommand("fill -27 120 60 -27 121 60 cactus");
    s.runCommand("setblock -28 120 61 cactus");
    s.runCommand("gamemode spectator @a");
    c.runOnClient(mc -> mc.gui.hud.toggle());
    s.runCommand("tp @a -34 126 55 0 18");
    c.waitTicks(20);
    c.takeScreenshot("bamboo-grove");
    s.runCommand("tp @a -34.5 123 61 0 22");
    c.waitTicks(10);
    c.takeScreenshot("bamboo-close");
    s.runCommand("tp @a -27.5 121 56.5 0 30");
    c.waitTicks(10);
    c.takeScreenshot("cactus");
    s.runCommand("time set midnight");
    s.runCommand("tp @a -34 126 55 0 18");
    c.waitTicks(10);
    c.takeScreenshot("bamboo-grove-night");
    s.runCommand("time set noon");
    c.runOnClient(mc -> mc.gui.hud.toggle());
  }

  /** All natural ground is dusted, whatever it's made of; what people build with isn't. */
  private void kinds(ClientGameTestContext c, TestServerContext s) {
    String[] kinds = {
      "sand", "red_sand", "gravel", "clay", "mud", "moss_block", "stone", "andesite", "granite", "tuff",
      "calcite", "sandstone", "terracotta", "coal_ore", "cobblestone", "oak_planks"
    };
    for (int i = 0; i < kinds.length; i++) {
      int x = 34 + 2 * (i % 8), z = 68 + 3 * (i / 8);
      s.runCommand("fill " + x + " 120 " + z + " " + (x + 1) + " 120 " + (z + 1) + " " + kinds[i]);
    }
    s.runCommand("tp @a 42 124 63 0 42");
    c.waitTicks(20);
    c.takeScreenshot("natural-ground");
    for (int i = 0; i < kinds.length; i++) {
      var pos = new BlockPos(34 + 2 * (i % 8), 120, 68 + 3 * (i / 8));
      boolean white =
          c.computeOnClient(
              mc -> {
                var state = mc.level.getBlockState(pos);
                var look = Snowscape.look(state, mc.getBlockColors());
                return look != null && Snowscape.swaps(look, Snowscape.cover(mc.level, pos, state, look), pos);
              });
      if (white == i < 14) continue;
      System.out.println("COLD natural ground " + kinds[i] + " white=" + white + " FAIL");
      failures.add(kinds[i]);
    }
    System.out.println("COLD natural ground checked=" + kinds.length);
    s.runCommand("fill 34 120 68 49 120 72 air");
  }

  private static void ground(ClientGameTestContext c, TestServerContext s) {
    String[] kinds = {
      "grass_block", "podzol", "mycelium", "dirt", "coarse_dirt", "rooted_dirt", "grass_block", "snow_block"
    };
    for (int i = 0; i < kinds.length; i++) {
      int x = -38 + 2 * i;
      s.runCommand("fill " + x + " 120 50 " + (x + 1) + " 120 51 " + kinds[i]);
    }
    s.runCommand("fill -26 121 50 -25 121 51 snow[layers=2]");
    s.runCommand("setblock -33 121 50 short_grass");
    s.runCommand("setblock -31 121 51 fern");
    s.runCommand("gamemode spectator @a");
    c.runOnClient(mc -> mc.gui.hud.toggle());
    s.runCommand("tp @a -30 124 44 0 45");
    c.waitTicks(20);
    c.takeScreenshot("ground-kinds");
    s.runCommand("tp @a -32 121.4 47.4 0 50");
    c.waitTicks(10);
    c.takeScreenshot("ground-kinds-close");
    s.runCommand("time set midnight");
    s.runCommand("tp @a -30 124 44 0 45");
    c.waitTicks(10);
    c.takeScreenshot("ground-kinds-night");
    s.runCommand("time set noon");
    c.runOnClient(mc -> mc.gui.hud.toggle());
  }

  private void expect(ClientGameTestContext c, String name, int x, int z, boolean white) {
    boolean actual = c.computeOnClient(mc -> Snowscape.white(mc.level, new BlockPos(x, 119, z)));
    System.out.println("COLD " + name + " white=" + actual + (actual == white ? "" : " FAIL"));
    if (actual != white) failures.add(name);
  }

  /**
   * Loads real terrain in several places, then sprints a blizzard, for the profiler (see COLD_PERF in
   * build.gradle). Run once normally and once with plain looks to compare.
   */
  private static void perf(ClientGameTestContext c) {
    c.runOnClient(mc -> mc.options.renderDistance().set(12));
    try (TestSingleplayerContext world =
        c.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(s -> s.setSeed("2412"))
            .create()) {
      var s = world.getServer();
      s.runCommand("gamemode spectator @a");
      s.runCommand("time set noon");
      // Fixed waits: at this distance the client never reports every chunk as rendered.
      c.waitTicks(600);
      int[][] spots = {{600, 0}, {600, 600}, {0, 600}, {-600, 300}};
      for (var spot : spots) {
        s.runCommand("tp @a " + spot[0] + " 140 " + spot[1]);
        c.waitTicks(300);
      }
      s.runCommand("weather thunder");
      long start = System.nanoTime();
      s.runCommand("tick sprint 6000");
      c.waitTicks(20);
      c.waitFor(mc -> !mc.getSingleplayerServer().tickRateManager().isSprinting(), 600 * 20);
      System.out.println(
          "COLD perf sprint 6000 ticks " + (System.nanoTime() - start) / 1_000_000 + " ms");
      start = System.nanoTime();
      c.waitTicks(200);
      System.out.println("COLD perf 200 client ticks " + (System.nanoTime() - start) / 1_000_000 + " ms");
      c.takeScreenshot("perf-blizzard");
    }
  }

  /** Ground still marked snowy after its snow is gone looks like the snowy ground beside it. */
  private void bare(ClientGameTestContext c, TestServerContext s) {
    s.runCommand("gamemode spectator @a");
    s.runCommand("time set noon");
    s.runCommand("weather clear");
    // Set without block updates, or the ground would notice it has no snow on top.
    s.computeOnServer(
        server -> {
          String[] kinds = {"grass_block", "podzol", "mycelium"};
          for (int i = 0; i < 6; i++)
            for (int z = 100; z < 102; z++)
              server
                  .overworld()
                  .setBlock(
                      new BlockPos(-30 + i, 119, z),
                      BuiltInRegistries.BLOCK
                          .getValue(Identifier.withDefaultNamespace(kinds[i / 2]))
                          .defaultBlockState()
                          .setValue(BlockStateProperties.SNOWY, true),
                      Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
          return true;
        });
    c.runOnClient(mc -> mc.gui.hud.toggle());
    s.runCommand("tp @a -27 123 97 0 45");
    c.waitTicks(20);
    c.takeScreenshot("bare-snowy-ground");
    c.runOnClient(mc -> mc.gui.hud.toggle());
  }

  /** In a full blizzard the sky is as white as the fog, day and night, whatever draws it. */
  private void sky(ClientGameTestContext c, TestServerContext s) {
    s.runCommand("gamemode spectator @a");
    c.runOnClient(mc -> mc.gui.hud.toggle());
    // Clear away what earlier checks built near the camera.
    s.runCommand("fill -16 120 58 16 137 99 air");
    // A tower past the edge of the fog, which shows as an outline if the sky doesn't match.
    s.runCommand("fill -5 120 100 5 150 104 stone");
    s.runCommand("tp @a 0.5 122 60 0 -20");
    c.runOnClient(mc -> mc.options.cloudStatus().set(CloudStatus.FANCY));
    s.runCommand("weather thunder");
    for (boolean improved : new boolean[] {false, true})
      for (var time : new String[] {"noon", "midnight"}) {
        c.runOnClient(mc -> mc.options.improvedTransparency().set(improved));
        s.runCommand("time set " + time);
        settle(c, 1);
        var name = "storm-sky-" + time + (improved ? "-improved" : "");
        float off = uneven(c.takeScreenshot(name));
        System.out.println("COLD " + name + " unlike fog=" + off + (off < .1f ? "" : " FAIL"));
        if (off >= .1f) failures.add(name);
      }
    c.runOnClient(mc -> mc.options.improvedTransparency().set(false));
    c.waitTicks(20);
    c.runOnClient(mc -> Flurries.mist = .5f);
    c.waitTicks(2);
    c.takeScreenshot("storm-sky-closing-in");
    s.runCommand("weather clear");
    s.runCommand("time set noon");
    settle(c, 0);
    c.takeScreenshot("sky-clear");
    c.runOnClient(mc -> mc.options.cloudStatus().set(CloudStatus.OFF));
    c.runOnClient(mc -> mc.gui.hud.toggle());
  }

  /** Skips the seconds a storm takes to close in or lift, then lets the rest catch up. */
  private static void settle(ClientGameTestContext c, float mist) {
    c.waitTicks(20);
    c.runOnClient(mc -> Flurries.mist = mist);
    c.waitTicks(30);
  }

  /** The share of a picture that differs clearly from its most common color. */
  private static float uneven(java.nio.file.Path file) {
    try {
      var image = javax.imageio.ImageIO.read(file.toFile());
      var counts = new java.util.HashMap<Integer, Integer>();
      int w = image.getWidth(), h = image.getHeight();
      for (int y = 0; y < h; y++)
        for (int x = 0; x < w; x++) counts.merge(image.getRGB(x, y) & 0xf8f8f8, 1, Integer::sum);
      int fog = java.util.Collections.max(counts.entrySet(), java.util.Map.Entry.comparingByValue()).getKey();
      int off = 0;
      for (var e : counts.entrySet()) {
        int p = e.getKey();
        int d = Math.abs((p >> 16 & 255) - (fog >> 16 & 255)) + Math.abs((p >> 8 & 255) - (fog >> 8 & 255))
            + Math.abs((p & 255) - (fog & 255));
        if (d > 40) off += e.getValue();
      }
      return off / (float) (w * h);
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  private static void setup(ClientGameTestContext c) {
    try (TestSingleplayerContext world =
        c.worldBuilder()
            .setUseConsistentSettings(false)
            .adjustSettings(
                s -> {
                  s.setName("Winter");
                  s.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
                  s.setAllowCommands(true);
                })
            .create()) {
      world.getConnection().waitForChunksDownload();
      c.waitTicks(20);
    }
  }
}
