package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Servidor → cliente (1.1.0-alpha.3): abre el mapa de la galaxia del Motor de crucero en {@code pos}, con su núcleo, su
 * combustible de salto (mB) y dónde está la nave ({@code origin} = "sol", la clave de una estrella o vacío si no está en el espacio; la
 * posición en años luz).
 */
public record OpenJumpScreenPayload(BlockPos pos, int tier, int fuel, String origin, double x, double y, double z)
        implements CustomPacketPayload {
    public static final Type<OpenJumpScreenPayload> TYPE = new Type<>(CreateUniversal.id("open_jump_screen"));
    public static final StreamCodec<ByteBuf, OpenJumpScreenPayload> STREAM_CODEC = StreamCodec.of(OpenJumpScreenPayload::write, OpenJumpScreenPayload::read);

    private static void write(ByteBuf buf, OpenJumpScreenPayload p) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        f.writeBlockPos(p.pos());
        f.writeVarInt(p.tier());
        f.writeVarInt(p.fuel());
        f.writeUtf(p.origin(), 64);
        f.writeDouble(p.x()).writeDouble(p.y()).writeDouble(p.z());
    }

    private static OpenJumpScreenPayload read(ByteBuf buf) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        return new OpenJumpScreenPayload(f.readBlockPos(), f.readVarInt(), f.readVarInt(), f.readUtf(64), f.readDouble(),
                f.readDouble(), f.readDouble());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(OpenJumpScreenPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.createuniversal.client.galaxy.GalaxyScreen.open(payload));
    }
}
