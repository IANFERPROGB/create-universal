package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Servidor → cliente (1.1.0-alpha.3.6), cada segundo a los que van en una nave por el hiperespacio: hacia dónde va el
 * túnel, dónde está la nave (para su estela), cuánto mide y cuántos ticks quedan de los que dura el viaje.
 */
public record HyperspacePayload(double x, double y, double z, float dx, float dy, float dz, float size, int ticksLeft, int total)
        implements CustomPacketPayload {
    public static final Type<HyperspacePayload> TYPE = new Type<>(CreateUniversal.id("hyperspace"));
    public static final StreamCodec<ByteBuf, HyperspacePayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeFloat(p.dx);
                buf.writeFloat(p.dy);
                buf.writeFloat(p.dz);
                buf.writeFloat(p.size);
                buf.writeInt(p.ticksLeft);
                buf.writeInt(p.total);
            },
            buf -> new HyperspacePayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(HyperspacePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.createuniversal.client.effects.HyperspaceView.onInfo(payload));
    }
}
