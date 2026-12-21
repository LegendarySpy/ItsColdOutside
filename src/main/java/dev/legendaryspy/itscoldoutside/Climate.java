package dev.legendaryspy.itscoldoutside;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.levelgen.Heightmap;

public final class Climate {
  static final TagKey<Biome> DUST =
      TagKey.create(Registries.BIOME, Identifier.parse("itscoldoutside:dusting"));

  static boolean hot(Holder<Biome> b) {
    // Jungles winter like everywhere else: a green jungle in a white world looks out of place.
    return b.is(DUST) || b.is(Biomes.DESERT);
  }

  public static boolean hot(Level level, BlockPos pos) {
    return hot(level.getBiome(pos));
  }

  /** How much of the ground stays white: none in hot biomes, patchy in dry ones. */
  static float cover(Holder<Biome> b) {
    if (hot(b)) return 0;
    return b.is(BiomeTags.IS_SAVANNA) || b.is(BiomeTags.IS_BADLANDS) ? .5f : 1;
  }

  public static boolean covered(Level l, BlockPos p) {
    return l.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) > p.getY();
  }

  public enum Phase {
    CLEAR,
    SNOW,
    WARNING,
    BLIZZARD
  }

  public enum Ground {
    BARE,
    SNOW,
    ICE
  }

  /** {@code offset} is what add-ons moved the target by. */
  public record Sample(Phase phase, Ground ground, boolean roof, double heat, double offset) {
    public double target() {
      return base() + offset;
    }

    double base() {
      if (roof) return 50 + 50 * heat;
      int base =
          switch (phase) {
            case CLEAR -> ground == Ground.BARE ? 50 : ground == Ground.ICE ? 35 : 40;
            case BLIZZARD -> ground == Ground.BARE ? 5 : 0;
            default -> ground == Ground.BARE ? 35 : 25;
          };
      int near =
          switch (phase) {
            case CLEAR -> 90;
            case BLIZZARD -> 50;
            default -> 80;
          };
      return base + (near - base) * heat;
    }

    public boolean dangerous() {
      return phase == Phase.BLIZZARD && !roof && target() < 25;
    }

    public double advance(double t) {
      double rate = dangerous() ? Settings.storm : t > 50 ? Settings.cool : Settings.cold;
      double rise = Settings.recovery + (Settings.fire - Settings.recovery) * heat;
      return t > target() ? Math.max(target(), t - rate) : Math.min(target(), t + rise);
    }
  }
}
