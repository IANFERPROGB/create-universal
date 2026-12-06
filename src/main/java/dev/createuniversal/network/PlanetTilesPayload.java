package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Servidor → cliente (1.1.0-alpha.4): qué planeta generado ocupa cada baldosa de la dimensión de los planetas (para el
 * color del suelo y el cielo). Sustituye lo anterior.
 */
public record PlanetTilesPayload(int[] tiles, String[] keys) implements CustomPacketPayload {
    public static final Type<PlanetTilesPayload> TYPE = new Type<>(CreateUniversal.id("planet_tiles"));
    public static final StreamCodec<ByteBuf, PlanetTilesPayload> STREAM_CODEC = StreamCodec.of(PlanetTilesPayload::write, PlanetTilesPayload::read);

    private static void write(ByteBuf buf, PlanetTilesPayload p) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        f.writeVarIntArray(p.tiles());
        f.writeVarInt(p.keys().length);
        for (String k : p.keys()) {
            f.writeUtf(k);
        }
    }

    private static PlanetTilesPayload read(ByteBuf buf) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        int[] tiles = f.readVarIntArray();
        String[] keys = new String[f.readVarInt()];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = f.readUtf();
        }
        return new PlanetTilesPayload(tiles, keys);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(PlanetTilesPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.createuniversal.space.galaxy.PlanetTiles.receive(payload.tiles(), payload.keys()));
    }
}
