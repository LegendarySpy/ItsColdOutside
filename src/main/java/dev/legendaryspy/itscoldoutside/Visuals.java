package dev.legendaryspy.itscoldoutside;

import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class Visuals extends Screen {
  Visuals() {
    super(Component.literal("Winter visuals"));
  }

  private Component motion() {
    return Component.literal("Reduced motion: " + (Settings.reduced ? "On" : "Off"));
  }

  protected void init() {
    int x = width / 2 - 100, y = height / 2 - 34;
    addRenderableWidget(
        new AbstractSliderButton(x, y, 200, 20, Component.empty(), Settings.frost) {
          {
            updateMessage();
          }

          protected void updateMessage() {
            setMessage(Component.literal("Frost border: " + Math.round(value * 100) + "%"));
          }

          protected void applyValue() {
            Settings.frost = (float) value;
          }
        });
    addRenderableWidget(
        Button.builder(
                motion(),
                button -> {
                  Settings.reduced = !Settings.reduced;
                  button.setMessage(motion());
                })
            .bounds(x, y + 24, 200, 20)
            .build());
    addRenderableWidget(
        Button.builder(Component.translatable("gui.done"), button -> onClose())
            .bounds(x, y + 52, 200, 20)
            .build());
  }

  public void removed() {
    Settings.saveVisuals();
    super.removed();
  }
}
