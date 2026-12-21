package dev.legendaryspy.itscoldoutside;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

final class Breath extends SingleQuadParticle {
  private static final Identifier VAPOR = Identifier.withDefaultNamespace("generic_7");

  Breath(ClientLevel level, Vec3 mouth, Vec3 velocity, int duration) {
    super(
        level,
        mouth.x,
        mouth.y,
        mouth.z,
        Minecraft.getInstance()
            .getAtlasManager()
            .getAtlasOrThrow(AtlasIds.PARTICLES)
            .getSprite(VAPOR));
    setParticleSpeed(velocity.x, velocity.y, velocity.z);
    setColor(.88f, .95f, 1);
    lifetime = duration;
    friction = .95f;
    quadSize = .016f;
    alpha = 0;
    oRoll = roll = random.nextFloat() * 6.28f;
  }

  protected Layer getLayer() {
    return Layer.TRANSLUCENT;
  }

  public void tick() {
    super.tick();
    float progress = (float) age / lifetime;
    quadSize = .016f + .068f * progress;
    alpha = .32f * Math.min(1, age * .35f) * (1 - progress);
  }
}
