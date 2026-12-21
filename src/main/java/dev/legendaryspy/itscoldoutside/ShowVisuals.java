package dev.legendaryspy.itscoldoutside;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Asks the client to open its visual settings, sent by /winter visuals. */
record ShowVisuals() implements CustomPacketPayload {
  static final ShowVisuals INSTANCE = new ShowVisuals();
  static final Type<ShowVisuals> TYPE = new Type<>(Identifier.parse("itscoldoutside:show_visuals"));
  static final StreamCodec<io.netty.buffer.ByteBuf, ShowVisuals> CODEC = StreamCodec.unit(INSTANCE);

  public Type<ShowVisuals> type() {
    return TYPE;
  }
}
