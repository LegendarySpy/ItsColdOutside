package dev.legendaryspy.itscoldoutside;

import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Torches the blizzard blew out. They stay ordinary vanilla torches; only their positions are kept
 * in a per-chunk list, so they give no light and draw burnt out while this mod is installed, and
 * simply burn again if it is removed. Flint and steel, a fire charge or a torch relights one.
 */
public final class Embers {
  private static final int[] NONE = {};
  public static final AttachmentType<int[]> BURNT =
      AttachmentRegistry.<int[]>builder()
          .persistent(Codec.INT_STREAM.xmap(IntStream::toArray, Arrays::stream))
          .syncWith(
              StreamCodec.of((buf, a) -> buf.writeVarIntArray(a), FriendlyByteBuf::readVarIntArray),
              AttachmentSyncPredicate.all())
          .buildAndRegister(Identifier.parse("itscoldoutside:burnt_torches"));

  static void register() {
    // Saved light can predate a torch burning out; recheck it whenever the chunk comes back.
    ServerChunkEvents.CHUNK_LOAD.register(
        (level, chunk, generated) -> {
          for (int key : chunk.getAttachedOrElse(BURNT, NONE))
            level.getLightEngine().checkBlock(chunk.getPos().getBlockAt(key >> 4 & 15, key >> 12, key >> 8 & 15));
        });
    UseBlockCallback.EVENT.register(
        (player, level, hand, hit) -> {
          var pos = hit.getBlockPos();
          var stack = player.getItemInHand(hand);
          if (!(stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE) || stack.is(Items.TORCH))
              || !(level.getBlockState(pos).getBlock() instanceof TorchBlock)
              || !burnt(level, pos)) return InteractionResult.PASS;
          if (level instanceof ServerLevel server) {
            set(server.getChunkAt(pos), pos, false);
            server.getLightEngine().checkBlock(pos);
            server.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
            if (stack.is(Items.FLINT_AND_STEEL)) stack.hurtAndBreak(1, player, hand);
            else if (stack.is(Items.FIRE_CHARGE)) stack.consume(1, player);
          }
          return InteractionResult.SUCCESS;
        });
  }

  /** Puts a torch out where it stands. */
  static void burnOut(ServerLevel l, BlockPos pos) {
    set(l.getChunkAt(pos), pos, true);
    l.getLightEngine().checkBlock(pos);
    l.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .5f, 1.6f);
    l.sendParticles(
        ParticleTypes.SMOKE, pos.getX() + .5, pos.getY() + .7, pos.getZ() + .5, 4, .1, .1, .1, .01);
  }

  public static boolean burnt(LevelChunk chunk, BlockPos pos) {
    if (chunk == null) return false;
    var data = chunk.getAttachedOrElse(BURNT, NONE);
    return data.length > 0 && Arrays.binarySearch(data, Deposits.key(pos)) >= 0;
  }

  public static boolean burnt(BlockGetter level, BlockPos pos) {
    if (!(level instanceof Level l)) return false;
    return l.getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false)
            instanceof LevelChunk chunk
        && burnt(chunk, pos);
  }

  /** Forgets a burnt torch once it is broken or replaced, so a new torch there burns. */
  static void changed(LevelChunk chunk, BlockPos pos, BlockState next, BlockState old) {
    if (old.getBlock() instanceof TorchBlock && old.getBlock() != next.getBlock() && burnt(chunk, pos))
      set(chunk, pos, false);
  }

  private static void set(LevelChunk chunk, BlockPos pos, boolean burnt) {
    var data = chunk.getAttachedOrElse(BURNT, NONE);
    int key = Deposits.key(pos), at = Arrays.binarySearch(data, key);
    if (burnt == at >= 0) return;
    int[] next;
    if (burnt) {
      next = Arrays.copyOf(data, data.length + 1);
      next[data.length] = key;
      Arrays.sort(next);
    } else {
      next = new int[data.length - 1];
      System.arraycopy(data, 0, next, 0, at);
      System.arraycopy(data, at + 1, next, at, next.length - at);
    }
    if (next.length == 0) chunk.removeAttached(BURNT);
    else chunk.setAttached(BURNT, next);
  }
}
