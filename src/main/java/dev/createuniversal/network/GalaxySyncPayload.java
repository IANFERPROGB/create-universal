package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.space.galaxy.ClientGalaxy;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Servidor → cliente (1.1.0-alpha.2): la semilla de la galaxia y qué estrella ocupa cada casilla del espacio profundo.
 * Sustituye lo anterior.
 */
public record GalaxySyncPayload(long seed, long[] stars, int[] cells) implements CustomPacketPayload {
    public static final Type<GalaxySyncPayload> TYPE = new Type<>(CreateUniversal.id("galaxy_sync"));
    public static final StreamCodec<ByteBuf, GalaxySyncPayload> STREAM_CODEC = StreamCodec.of(GalaxySyncPayload::write, GalaxySyncPayload::read);

    private static void write(ByteBuf buf, GalaxySyncPayload p) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        f.writeLong(p.seed());
        f.writeLongArray(p.stars());
        f.writeVarIntArray(p.cells());
    }

    private static GalaxySyncPayload read(ByteBuf buf) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        return new GalaxySyncPayload(f.readLong(), f.readLongArray(), f.readVarIntArray());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(GalaxySyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> ClientGalaxy.receive(payload.seed(), payload.stars(), payload.cells()));
    }
}
