package dev.legendaryspy.itscoldoutside;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class Shelter {
  static float underground(LocalPlayer player, Vec3 eye) {
    var level = player.level();
    var pos = BlockPos.containing(eye);
    var surface = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
    int depth = level.getHeight(surface, pos.getX(), pos.getZ()) - pos.getY();
    float cave = 0;
    if (depth > 0) {
      int sky = level.getBrightness(LightLayer.SKY, pos);
      cave = Math.clamp((13 - sky) / 6f, 0, 1);
      if (cave == 1) return 1;
    }
    // Opposing high banks distinguish a ravine from a single cliff.
    float banks = 0;
    for (int i = 0; i < 8; i++) {
      double angle = i * Math.PI / 8;
      int dx = (int) Math.round(18 * Math.cos(angle));
      int dz = (int) Math.round(18 * Math.sin(angle));
      int a = level.getHeight(surface, pos.getX() + dx, pos.getZ() + dz);
      int b = level.getHeight(surface, pos.getX() - dx, pos.getZ() - dz);
      banks += Math.clamp((Math.min(a, b) - eye.y - 9) / 10, 0, 1);
    }
    return Math.max(cave, Math.clamp((banks - 1) / 2, 0, 1));
  }

  static float enclosure(LocalPlayer player, Vec3 eye) {
    var level = player.level();
    if (!Climate.covered(level, BlockPos.containing(eye))) return 0;
    float roof = 0, walls = 0;
    for (int i = 0; i < 8; i++) {
      double a = i * Math.PI / 4, dx = Math.cos(a), dz = Math.sin(a);
      var hit =
          level.clip(
              new ClipContext(
                  eye,
                  eye.add(8 * dx, 0, 8 * dz),
                  ClipContext.Block.COLLIDER,
                  ClipContext.Fluid.NONE,
                  player));
      double reach = hit.getType() == HitResult.Type.BLOCK ? eye.distanceTo(hit.getLocation()) : 8;
      if (reach < 8) walls++;
      for (int d = 1; d <= 6; d++) {
        double offset = Math.max(0, Math.min(d, reach - .15));
        if (!Climate.covered(level, BlockPos.containing(eye.add(dx * offset, 0, dz * offset))))
          break;
        roof++;
      }
    }
    float depth = roof / 48f;
    float enclosed = Math.clamp((walls - 3) / 4f, 0, 1);
    return .12f + .88f * depth * depth * (.28f + .72f * enclosed);
  }
}
