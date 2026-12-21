package dev.legendaryspy.itscoldoutside;

import java.nio.file.Files;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

public final class Settings {
  private static final Properties values = new Properties();

  static {
    var file = FabricLoader.getInstance().getConfigDir().resolve("itscoldoutside.properties");
    try {
      if (Files.exists(file))
        try (var in = Files.newInputStream(file)) {
          values.load(in);
        }
      try (var in = Settings.class.getResourceAsStream("/itscoldoutside-defaults.properties")) {
        var defaults = new Properties();
        defaults.load(in);
        defaults.forEach(values::putIfAbsent);
        if (!Files.exists(file))
          try (var out = Files.newOutputStream(file)) {
            values.store(out, "It's Cold Outside");
          }
      }
    } catch (Exception e) {
      throw new IllegalStateException(file.toString(), e);
    }
  }

  static void initialize() {}

  static double number(String key, double min, double max) {
    double v = Double.parseDouble(values.getProperty(key));
    if (!(v >= min && v <= max))
      throw new IllegalArgumentException(key + " outside " + min + ".." + max);
    return v;
  }

  static boolean flag(String key) {
    return switch (values.getProperty(key)) {
      case "true" -> true;
      case "false" -> false;
      default -> throw new IllegalArgumentException(key);
    };
  }

  static int seconds(String key, int min) {
    return (int) number(key, min, 86400);
  }

  static final int intervalMin = seconds("intervalMin", 1),
      intervalMax = seconds("intervalMax", intervalMin),
      warning = seconds("warning", 30),
      durationMin = seconds("durationMin", 1),
      durationMax = seconds("durationMax", durationMin),
      grace = seconds("grace", 0),
      hit = seconds("hitInterval", 1);
  static final double cool = number("cool", 0, 100),
      cold = number("cold", 0, 100),
      storm = number("storm", 0, 100),
      recovery = number("recovery", 0, 100),
      fire = number("fire", 0, 100);
  public static final float exhaustion = (float) number("exhaustion", 0, 1),
      damage = (float) number("damage", 0, 20),
      floor = (float) number("floor", 0, 20);
  public static final boolean crops = flag("crops"),
      regen = flag("pauseHealing"),
      wear = flag("wear"),
      flames = flag("flames");
  static final int samples = (int) number("samples", 0, 32),
      edits = (int) number("edits", 0, 16),
      snowy = (int) number("snowy", 0, 4),
      coolForest = (int) number("taiga", 0, 4),
      mild = (int) number("temperate", 0, 4),
      blizzard = (int) number("blizzard", 0, 3),
      dry = (int) number("dry", 0, 1);

  static float frost = (float) number("frost", 0, 1);
  public static boolean reduced = flag("reducedMotion");

  static void saveVisuals() {
    values.setProperty("frost", Float.toString(frost));
    values.setProperty("reducedMotion", Boolean.toString(reduced));
    try (var out =
        Files.newOutputStream(
            FabricLoader.getInstance().getConfigDir().resolve("itscoldoutside.properties"))) {
      values.store(out, "It's Cold Outside");
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
