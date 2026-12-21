package dev.legendaryspy.itscoldoutside.mixin;

import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LightEngine.class)
interface LightSource {
  @Accessor("chunkSource")
  LightChunkGetter itscoldoutside$chunks();
}
