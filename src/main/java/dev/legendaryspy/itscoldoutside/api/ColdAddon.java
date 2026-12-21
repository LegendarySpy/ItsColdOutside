package dev.legendaryspy.itscoldoutside.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Lets another mod shape the winter without It's Cold Outside depending on it. Implement this and
 * list the class under the {@code "itscoldoutside"} entrypoint in your fabric.mod.json. Every
 * method is optional.
 *
 * <p>Example: a heater mod whose domes keep the snow out and the village warm, and that makes the
 * cold outside them deadly, would return 1 from {@link #warmth} inside a dome, lower {@link
 * #target} outside it and return 0 from {@link #floor}.
 */
public interface ColdAddon {
  /**
   * How sheltered a spot is from winter, 0 to 1. At 1 no snow settles or shows on the ground,
   * falling snow fades out, crops grow normally, plants keep their color, ponds stay open and
   * players warm up as if beside a fire; storm fog, wind and headwind ease off around a player. Called on the
   * server and, for rendering, on the client, often once per block, so keep it cheap and make sure
   * the client knows your data.
   */
  default float warmth(Level level, BlockPos pos) {
    return 0;
  }

  /**
   * A player's target body temperature, from 0 (freezing) to 100 (warm). The body drifts toward it
   * each second; below 25 in a blizzard counts as dangerous. Lower it to make winter harsher.
   */
  default double target(ServerPlayer player, double target) {
    return target;
  }

  /**
   * The health the cold won't take a player below (6 by default, three hearts). Return 0 to let
   * the cold kill.
   */
  default float floor(ServerPlayer player, float floor) {
    return floor;
  }
}
