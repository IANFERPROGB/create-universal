package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Servidor → cliente (1.1.0-alpha.3.3): cómo va la carga del salto de la nave en la que vas (0 a 1), 2 cuando sale el
 * salto y −1 si se cancela. Lo usa {@code JumpEffects} para los temblores, los bordes violetas y el túnel de estrellas.
 */
public record JumpChargePayload(float progress) implements CustomPacketPayload {
    public static final Type<JumpChargePayload> TYPE = new Type<>(CreateUniversal.id("jump_charge"));
    public static final StreamCodec<ByteBuf, JumpChargePayload> STREAM_CODEC =
            ByteBufCodecs.FLOAT.map(JumpChargePayload::new, JumpChargePayload::progress);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(JumpChargePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.createuniversal.client.effects.JumpEffects.onCharge(payload.progress()));
    }
}
