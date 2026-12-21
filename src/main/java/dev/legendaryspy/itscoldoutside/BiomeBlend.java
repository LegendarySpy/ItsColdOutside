package dev.legendaryspy.itscoldoutside;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/** Snowfall and ground cover for one chunk, smoothed across biome borders on a 4-block grid. */
public final class BiomeBlend {
  public interface Source {
    BiomeBlend itscoldoutside$blend(ClientLevel level);
  }

  private final float[] weather = new float[25], ground = new float[25];

  public BiomeBlend(ClientLevel level, int x, int z) {
    // Share the outer samples with adjacent chunks so the slopes meet at the seam.
    var pos = new BlockPos.MutableBlockPos();
    for (int dz = -2; dz <= 6; dz++)
      for (int dx = -2; dx <= 6; dx++) {
        int bx = (x << 4) + 4 * dx, bz = (z << 4) + 4 * dz;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        float cover = Climate.cover(level.getBiome(pos.set(bx, y, bz)));
        if (cover == 0) continue;
        for (int j = Math.max(0, dz - 2); j <= Math.min(4, dz + 2); j++)
          for (int i = Math.max(0, dx - 2); i <= Math.min(4, dx + 2); i++) {
            int w = (3 - Math.abs(dx - i)) * (3 - Math.abs(dz - j));
            weather[j * 5 + i] += w;
            ground[j * 5 + i] += cover * w;
          }
      }
  }

  /** Snowfall strength, 0 in hot biomes. */
  float weather(int x, int z) {
    return at(weather, x, z);
  }

  /** Share of the ground that stays white. */
  float ground(int x, int z) {
    return at(ground, x, z);
  }

  private static float at(float[] weights, int x, int z) {
    int i = ((z & 15) >> 2) * 5 + ((x & 15) >> 2);
    float u = (x & 3) * .25f, v = (z & 3) * .25f;
    return ((1 - v) * ((1 - u) * weights[i] + u * weights[i + 1])
            + v * ((1 - u) * weights[i + 5] + u * weights[i + 6]))
        / 81f;
  }
}
