package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Servidor → cliente (1.1.0-alpha.3.6): una nave sale o llega de un salto interestelar en {@code (x, y, z)}, yendo hacia
 * {@code (dx, dy, dz)}. Todos los que están cerca ven la estela de luz ({@code JumpTrails}): al salir, la nave se carga de
 * luz y sale disparada dejando un rayo; al llegar, el rayo entra de lejos y se para donde aparece la nave.
 */
public record JumpTrailPayload(double x, double y, double z, float dx, float dy, float dz, float size, int kind)
        implements CustomPacketPayload {
    public static final int DEPART = 0;
    public static final int ARRIVE = 1;

    public static final Type<JumpTrailPayload> TYPE = new Type<>(CreateUniversal.id("jump_trail"));
    public static final StreamCodec<ByteBuf, JumpTrailPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeFloat(p.dx);
                buf.writeFloat(p.dy);
                buf.writeFloat(p.dz);
                buf.writeFloat(p.size);
                buf.writeByte(p.kind);
            },
            buf -> new JumpTrailPayload(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
                    buf.readFloat(), buf.readFloat(), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(JumpTrailPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.createuniversal.client.effects.JumpTrails.add(payload));
    }
}
