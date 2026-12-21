package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.resources.model.sprite.MaterialBaker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MaterialBaker.class)
public interface BlockAtlas {
  @Accessor("blockAtlas")
  SpriteLoader.Preparations itscoldoutside$blockAtlas();
}
