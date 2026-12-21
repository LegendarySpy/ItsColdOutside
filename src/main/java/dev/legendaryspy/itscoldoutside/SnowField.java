package dev.legendaryspy.itscoldoutside;

import net.minecraft.core.BlockPos;

import java.util.SplittableRandom;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.*;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class SnowField {
  private static final int RADIUS = 14, WIDTH = 2 * RADIUS, COUNT = 9000;
  private static final Identifier POWDER = Identifier.withDefaultNamespace("generic_0");
  private static final Identifier ICE = Identifier.withDefaultNamespace("generic_3");
  private static final Identifier SPRITE = Identifier.withDefaultNamespace("generic_5");
  private static final QuadParticleRenderState batch = new QuadParticleRenderState();
  private static final SplittableRandom random = new SplittableRandom();
  private static final Flake[] flakes = new Flake[COUNT];
  private static final int[] surface = new int[(WIDTH + 1) * (WIDTH + 1)];
  private static final int[] windbreak = new int[surface.length];
  static ClientLevel world;
  private static int count, ticks;
  private static final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
  private static double clock;
  public static float gust;

  private static class Flake {
    double x, y, z;
    float dx, dy, dz, alpha, lastAlpha, warm;
    boolean intercepted;
    final float seed = random.nextFloat();
    final float size = .028f + .043f * random.nextFloat();
    final boolean spindrift = random.nextFloat() < .15f;

    final int radius = random.nextFloat() < .25f ? RADIUS : 9;

    Flake(Vec3 center) {
      x = center.x + random.nextDouble(-radius, radius);
      y = center.y + random.nextDouble(-radius, radius);
      z = center.z + random.nextDouble(-radius, radius);
    }
  }

  static void reset() {
    world = null;
    count = 0;
    gust = 0;
  }

  static void tick(ClientLevel level, Vec3 center) {
    if (level != world) {
      reset();
      world = level;
    }
    clock += .05;
    ticks++;
    gust = (float) (.5 + .31 * Math.sin(clock * 1.63) + .19 * Math.sin(clock * 3.37));
    float storm = Flurries.mist;
    double speed = (.02 + .46 * Flurries.wind * Flurries.wind) * (1 + storm * (gust - .5) * .9);
    if (Settings.reduced) speed *= .4;
    double cos = Math.cos(Flurries.angle), sin = Math.sin(Flurries.angle);
    float vx = (float) (speed * cos), vz = (float) (speed * sin);
    int minX = (int) Math.floor(center.x) - RADIUS, minZ = (int) Math.floor(center.z) - RADIUS;
    for (int i = 0; i < surface.length; i++)
      surface[i] =
          level.getHeight(
              Heightmap.Types.MOTION_BLOCKING, minX + i % (WIDTH + 1), minZ + i / (WIDTH + 1));
    for (int i = 0; i < surface.length; i++) {
      int x = i % (WIDTH + 1), z = i / (WIDTH + 1);
      windbreak[i] = surface[i];
      for (int d = 1; d <= RADIUS; d++) {
        int sx = x - (int) Math.round(d * cos);
        int sz = z - (int) Math.round(d * sin);
        if (sx < 0 || sz < 0 || sx > WIDTH || sz > WIDTH) break;
        windbreak[i] = Math.max(windbreak[i], surface[sz * (WIDTH + 1) + sx] - d / 2);
      }
    }
    double sweep = clock * 5;
    int wanted = (int) (COUNT * Flurries.intensity);
    int limit = Math.max(wanted, count);
    for (int i = 0; i < limit; i++) {
      Flake f = flakes[i];
      if (i >= count) flakes[i] = f = new Flake(center);
      f.lastAlpha = f.alpha;
      int start = cell(f.x, f.z, minX, minZ);
      if (i < count && start >= 0 && f.y < surface[start]) f.intercepted = true;
      float lee = start < 0 ? 0 : (float) Math.clamp((windbreak[start] - f.y) * .33, 0, 1);
      float drag = (.80f + .38f * f.seed) * (1 - lee);
      float flutter = (float) Math.sin(clock * 1.8 + f.seed * 80);
      f.dx = vx * drag + .013f * flutter;
      f.dz = vz * drag + .011f * (float) Math.cos(clock * 1.4 + f.seed * 52);
      f.dy = -.048f - .068f * f.seed + .009f * flutter;
      f.x += f.dx;
      f.z += f.dz;
      f.y += f.dy;
      int width = 2 * f.radius;
      double wx = Math.floor((f.x - center.x + f.radius) / width);
      double wz = Math.floor((f.z - center.z + f.radius) / width);
      double wy = f.spindrift ? 0 : Math.floor((f.y - center.y + f.radius) / width);
      boolean recycled = wx != 0 || wz != 0 || wy != 0;
      if (recycled) {
        f.x -= width * wx;
        f.z -= width * wz;
        f.y -= width * wy;
        f.intercepted = false;
        f.alpha = f.lastAlpha = 0;
      }
      int index = cell(f.x, f.z, minX, minZ);
      int ground = surface[index];
      if (f.spindrift) {
        double front = (f.x * cos + f.z * sin) * .75 - sweep;
        float crest = (float) Math.max(0, Math.cos(front)) * gust * (1 - lee);
        float height =
            .14f + .42f * f.seed + .09f * flutter + (Settings.reduced ? 0 : .62f * crest * f.seed);
        if (recycled || i >= count) {
          f.y = ground + height;
          f.dy = 0;
        } else if (Math.abs(f.y - ground) > 1.5) f.intercepted = true;
        else {
          float lift = (float) Math.clamp((ground + height - f.y) * .32, -.18, .18);
          f.y += lift - f.dy;
          f.dy = lift;
        }
      }
      // A stopped flake stays invisible until recycled outside the visible radius.
      if (f.y < ground || (!recycled && start >= 0 && crossesCorner(start, index, f.y)))
        f.intercepted = true;
      if (f.intercepted) {
        f.alpha = f.lastAlpha = 0;
        continue;
      }
      float target =
          i >= wanted
              ? 0
              : f.spindrift ? Math.max(0, storm * 2 - 1) * (1 - lee) * (.48f + .52f * gust) : 1;
      if (f.y < windbreak[index]) target *= 1 - .74f * storm;
      // Inside an add-on's warm zone flakes fade out; refreshed every fourth tick per flake.
      if (!Addons.none()) {
        if ((ticks + i & 3) == 0) f.warm = Addons.warmth(level, at.set(f.x, f.y, f.z));
        target *= 1 - f.warm;
      }
      f.alpha += Math.clamp(target - f.alpha, -.1f, .1f);
    }
    count = limit;
    while (count > wanted && flakes[count - 1].alpha <= 0) count--;
  }

  private static int cell(double x, double z, int minX, int minZ) {
    int col = (int) Math.floor(x) - minX, row = (int) Math.floor(z) - minZ;
    return col < 0 || col > WIDTH || row < 0 || row > WIDTH ? -1 : row * (WIDTH + 1) + col;
  }

  private static boolean crossesCorner(int from, int to, double y) {
    int step = WIDTH + 1;
    if (from / step == to / step || from % step == to % step) return false;
    return y < surface[from / step * step + to % step]
        || y < surface[to / step * step + from % step];
  }

  public static void render(
      ParticlesRenderState state, Frustum frustum, Camera camera, float partial) {
    if (world == null || world != Minecraft.getInstance().level) return;
    var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES);
    var crystal = atlas.getSprite(SPRITE);
    var ice = atlas.getSprite(ICE);
    var powder = atlas.getSprite(POWDER);
    var eye = camera.position();
    var q = camera.rotation();
    batch.clear();
    for (int i = 0; i < count; i++) {
      var f = flakes[i];
      if (f.alpha <= 0 || !frustum.pointInFrustum(f.x, f.y, f.z)) continue;
      float x = (float) (f.x - eye.x) - f.dx * (1 - partial);
      float y = (float) (f.y - eye.y) - f.dy * (1 - partial);
      float z = (float) (f.z - eye.z) - f.dz * (1 - partial);
      float d2 = x * x + y * y + z * z;
      float far = (f.radius - 1) * (f.radius - 1);
      if (d2 >= far || d2 < .16f) continue;
      float fade = Math.min(1, Math.min((far - d2) / (far * .44f), (d2 - .16f) * .8f));
      float opacity =
          (f.lastAlpha + (f.alpha - f.lastAlpha) * partial) * fade * (.72f + .27f * f.seed);
      boolean fine = f.spindrift || i % 5 < 2;
      var sprite = fine ? powder : i % 5 == 2 ? crystal : ice;
      float scale = f.size * (fine ? 2.75f : 1);
      float trail = Settings.reduced ? 0 : Math.max(0, (Flurries.wind - .5f) * 2);
      // Sample the recent path in world space for short streaks in high wind.
      int taps = trail > 0 && d2 < 42 ? 3 : 1;
      for (int tap = 0; tap < taps; tap++) {
        float weight = tap == 0 ? 1 : trail * (tap == 1 ? .48f : .22f);
        int color = ((int) (opacity * weight * 255) << 24) | 0xf3f9ff;
        batch.add(
            SingleQuadParticle.Layer.TRANSLUCENT,
            x,
            y,
            z,
            q.x,
            q.y,
            q.z,
            q.w,
            scale,
            sprite.getU0(),
            sprite.getU1(),
            sprite.getV0(),
            sprite.getV1(),
            color,
            LightCoordsUtil.pack(12, 15));
        x -= f.dx * .058f;
        y -= f.dy * .058f;
        z -= f.dz * .058f;
      }
    }
    if (!batch.isEmpty()) state.add(batch);
  }
}
