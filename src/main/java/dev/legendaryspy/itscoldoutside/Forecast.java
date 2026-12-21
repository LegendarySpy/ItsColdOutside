package dev.legendaryspy.itscoldoutside;

import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record Forecast(int phase, int seconds, float heading, float temperature, boolean cue)
    implements CustomPacketPayload {
  static final Type<Forecast> TYPE = new Type<>(Identifier.parse("itscoldoutside:forecast_v1"));
  static final StreamCodec<io.netty.buffer.ByteBuf, Forecast> CODEC =
      StreamCodec.composite(
          ByteBufCodecs.VAR_INT,
          Forecast::phase,
          ByteBufCodecs.VAR_INT,
          Forecast::seconds,
          ByteBufCodecs.FLOAT,
          Forecast::heading,
          ByteBufCodecs.FLOAT,
          Forecast::temperature,
          ByteBufCodecs.BOOL,
          Forecast::cue,
          Forecast::new);

  public Type<Forecast> type() {
    return TYPE;
  }
}
