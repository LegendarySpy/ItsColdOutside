package dev.legendaryspy.itscoldoutside;

import dev.legendaryspy.itscoldoutside.api.ColdAddon;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** The installed add-ons, combined. With none installed every call is a no-op. */
public final class Addons {
  private static final List<ColdAddon> ALL =
      FabricLoader.getInstance().getEntrypoints("itscoldoutside", ColdAddon.class);

  public static boolean none() {
    return ALL.isEmpty();
  }

  public static float warmth(Level level, BlockPos pos) {
    float most = 0;
    for (var addon : ALL) most = Math.max(most, addon.warmth(level, pos));
    return Math.clamp(most, 0, 1);
  }

  static double target(ServerPlayer player, double target) {
    for (var addon : ALL) target = addon.target(player, target);
    return target;
  }

  static float floor(ServerPlayer player, float floor) {
    for (var addon : ALL) floor = addon.floor(player, floor);
    return floor;
  }
}
