package dev.legendaryspy.itscoldoutside;

import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.*;

final class WindSound extends AbstractTickableSoundInstance {
  private static final SplittableRandom rolls = new SplittableRandom();
  private static final Accent sweep = new Accent("sweep", 3, 77, 139);
  private static final Accent whistle = new Accent("whistle", 4, 185, 345);
  private static WindSound bed;
  private float target;
  private int age;

  private WindSound(String name, boolean repeat) {
    super(
        SoundEvent.createVariableRangeEvent(Identifier.parse("itscoldoutside:" + name)),
        SoundSource.WEATHER,
        SoundInstance.createUnseededRandom());
    looping = repeat;
    relative = true;
    attenuation = SoundInstance.Attenuation.NONE;
    volume = .001f;
    if (!repeat) pitch = .94f + rolls.nextFloat() * .12f;
  }

  private static final class Accent {
    final String prefix;
    final int variants, minGap, maxGap;
    int wait, last = -1;
    WindSound sound;

    Accent(String prefix, int variants, int minGap, int maxGap) {
      this.prefix = prefix;
      this.variants = variants;
      this.minGap = minGap;
      this.maxGap = maxGap;
      wait = minGap / 4;
    }

    void update(float level) {
      if (sound != null) sound.target = level;
      if (level < .01f || --wait > 0 || SnowField.gust < .56f) return;
      last = (last + 1 + rolls.nextInt(last < 0 ? variants : variants - 1)) % variants;
      sound = play(prefix + last, false, level);
      wait = rolls.nextInt(minGap, maxGap);
    }

    void reset() {
      if (sound != null) sound.stop();
      sound = null;
      wait = minGap / 4;
    }
  }

  private static WindSound play(String name, boolean repeat, float level) {
    var sound = new WindSound(name, repeat);
    sound.target = level;
    Minecraft.getInstance().getSoundManager().play(sound);
    return sound;
  }

  static void update(float intensity, float shelter, float lee) {
    float low = intensity * (.155f - .095f * shelter - .025f * lee);
    if (bed != null) bed.target = low;
    if (low > .002f
        && (bed == null
            || bed.isStopped()
            || (bed.age > 30 && !Minecraft.getInstance().getSoundManager().isActive(bed))))
      bed = play("wind", true, low);
    float open = intensity * intensity * (1 - .86f * shelter) * (1 - .66f * lee);
    sweep.update(open * (.09f + .075f * SnowField.gust));
    whistle.update(open * (.15f + .045f * SnowField.gust));
  }

  public boolean canStartSilent() {
    return true;
  }

  public void tick() {
    age++;
    if (!Flurries.active()) {
      stop();
      return;
    }
    volume += (target - volume) * .12f;
    if (target < .002f && volume < .002f) stop();
  }

  static void reset() {
    if (bed != null) bed.stop();
    bed = null;
    sweep.reset();
    whistle.reset();
  }
}
