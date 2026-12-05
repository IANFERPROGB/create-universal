package dev.createuniversal.network;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.registry.CruiseDriveBlockEntity;
import dev.createuniversal.space.galaxy.StarJump;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Cliente → servidor (1.1.0-alpha.3): saltar con el Motor de crucero de {@code pos} a {@code target}. */
public record JumpRequestPayload(BlockPos pos, String target) implements CustomPacketPayload {
    public static final Type<JumpRequestPayload> TYPE = new Type<>(CreateUniversal.id("jump_request"));
    public static final StreamCodec<ByteBuf, JumpRequestPayload> STREAM_CODEC = StreamCodec.of(JumpRequestPayload::write, JumpRequestPayload::read);

    private static void write(ByteBuf buf, JumpRequestPayload p) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        f.writeBlockPos(p.pos());
        f.writeUtf(p.target(), 64);
    }

    private static JumpRequestPayload read(ByteBuf buf) {
        FriendlyByteBuf f = new FriendlyByteBuf(buf);
        return new JumpRequestPayload(f.readBlockPos(), f.readUtf(64));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(JumpRequestPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            // El bloque está en la zona interna de la nave: se mide desde donde está de verdad en el mundo.
            var ship = dev.ryanhcode.sable.Sable.HELPER.getContaining(player.level(), payload.pos());
            Vec3 where = ship != null ? ship.logicalPose().transformPosition(Vec3.atCenterOf(payload.pos())) : Vec3.atCenterOf(payload.pos());
            if (where.distanceTo(player.position()) > 12.0) {
                return;
            }
            if (player.level().getBlockEntity(payload.pos()) instanceof CruiseDriveBlockEntity drive && !drive.charging()) {
                StarJump.request(player, drive, payload.target());
            }
        });
    }
}
