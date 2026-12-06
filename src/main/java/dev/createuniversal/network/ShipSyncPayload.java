package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/**
 * Servidor → cliente (1.1.0-alpha.3.9): dónde está de verdad una nave recién llegada de otra dimensión (posición y giro),
 * al terminar su espera de llegada. Con Immersive Portals el cliente mezcla a veces la nave del mundo de origen con la del
 * destino (misma UUID) y la deja a medio camino; {@code ShipResync} lo corrige con esto.
 */
public record ShipSyncPayload(UUID ship, double x, double y, double z, double qx, double qy, double qz, double qw)
        implements CustomPacketPayload {
    public static final Type<ShipSyncPayload> TYPE = new Type<>(CreateUniversal.id("ship_sync"));
    public static final StreamCodec<ByteBuf, ShipSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, p) -> {
                UUIDUtil.STREAM_CODEC.encode(buf, p.ship);
                buf.writeDouble(p.x);
                buf.writeDouble(p.y);
                buf.writeDouble(p.z);
                buf.writeDouble(p.qx);
                buf.writeDouble(p.qy);
                buf.writeDouble(p.qz);
                buf.writeDouble(p.qw);
            },
            buf -> new ShipSyncPayload(UUIDUtil.STREAM_CODEC.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ShipSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.createuniversal.client.ShipResync.onSync(payload));
    }
}
