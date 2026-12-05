package dev.createuniversal.client.machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import dev.createuniversal.registry.CruiseDriveBlockEntity;
import dev.createuniversal.registry.GravityStabilizerBlockEntity;
import dev.createuniversal.registry.OrbitalStabilizerBlockEntity;
import dev.createuniversal.registry.ShipAssistantBlockEntity;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Lo que se mueve dentro de los bloques de nave (1.1.0-alpha.3.3), visto por sus ventanas:
 *
 * <ul>
 *   <li><b>Motor de crucero:</b> una turbina que gira con el eje, un aro que da vueltas despacio y el núcleo encendido
 *       con el color del núcleo interestelar (gris sin núcleo; cian, violeta u oro). Al cargar un salto, todo se acelera
 *       y el núcleo crece y brilla más.</li>
 *   <li><b>Estabilizador de gravedad:</b> un orbe violeta que flota arriba y abajo y gira, con dos aros que lo rodean
 *       en planos distintos; apagado, se queda quieto y oscuro.</li>
 *   <li><b>Estabilizador orbital:</b> un giroscopio de tres aros, cada uno en su eje, y un punto de luz cian en el
 *       centro cuando sujeta la nave.</li>
 *   <li><b>Asistente de nave:</b> un astrolabio inclinado con su aguja y un "ojo" verde que mira alrededor.</li>
 * </ul>
 */
public final class MachineRenderers {
    private MachineRenderers() {}

    // ---------------------------------------------------------------- utilidades

    private static float time(KineticBlockEntity be, float partialTick) {
        return be.getLevel() == null ? 0.0F : (be.getLevel().getGameTime() % 240_000L) + partialTick;
    }

    /** Ángulo de un eje de Create a esa velocidad (grados), como los de sus máquinas. */
    private static float spin(float time, float rpm, float factor) {
        return (time * rpm * 0.3F * factor) % 360.0F;
    }

    /** Pone el eje de la pieza (su Y) a lo largo del eje del bloque. */
    private static SuperByteBuffer alongAxis(SuperByteBuffer b, Direction.Axis axis) {
        b.center();
        if (axis == Direction.Axis.X) {
            b.rotateZDegrees(90.0F);
        } else if (axis == Direction.Axis.Z) {
            b.rotateXDegrees(90.0F);
        }
        return b;
    }

    private static void part(PartialModel model, BlockState state, Direction.Axis axis, PoseStack ms, VertexConsumer vc,
                             int light, java.util.function.Consumer<SuperByteBuffer> transform, int r, int g, int b, int a) {
        SuperByteBuffer buf = CachedBuffers.partial(model, state);
        alongAxis(buf, axis);
        transform.accept(buf);
        buf.uncenter().light(light).color(r, g, b, a).renderInto(ms, vc);
    }

    private static void glowingOrb(BlockState state, Direction.Axis axis, PoseStack ms, MultiBufferSource buffers, float scale,
                                   float glowScale, int rgb, int glowAlpha, float yOffset, float turn) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        part(CUPartials.ORB, state, axis, ms, buffers.getBuffer(RenderType.cutout()), LightTexture.FULL_BRIGHT,
                t -> t.translate(0.0F, yOffset, 0.0F).rotateYDegrees(turn).rotateXDegrees(turn * 0.6F).scale(scale), r, g, b, 255);
        if (glowAlpha > 0) {
            part(CUPartials.ORB_GLOW, state, axis, ms, buffers.getBuffer(RenderType.translucent()), LightTexture.FULL_BRIGHT,
                    t -> t.translate(0.0F, yOffset, 0.0F).rotateYDegrees(-turn * 0.5F).scale(glowScale), r, g, b, glowAlpha);
        }
    }

    // ---------------------------------------------------------------- Motor de crucero

    public static class CruiseDrive extends ShaftRenderer<CruiseDriveBlockEntity> {
        public CruiseDrive(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected void renderSafe(CruiseDriveBlockEntity be, float pt, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
            super.renderSafe(be, pt, ms, buffers, light, overlay);
            BlockState state = be.getBlockState();
            Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
            float t = time(be, pt);
            float charge = be.chargeProgress();
            float rpm = Math.abs(be.getSpeed());
            float rotor = spin(t, rpm, 1.6F) + charge * charge * t * 40.0F;
            VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
            part(CUPartials.ROTOR, state, axis, ms, solid, light, b -> b.rotateYDegrees(rotor), 255, 255, 255, 255);
            float ring = t * (0.6F + 6.0F * charge) % 360.0F;
            part(CUPartials.RING_LARGE, state, axis, ms, solid, light, b -> b.rotateXDegrees(90.0F).rotateYDegrees(ring), 255, 255, 255, 255);
            int color = switch (be.coreTier()) {
                case 1 -> 0x50DCFF;
                case 2 -> 0xBE6EFF;
                case 3 -> 0xFFCD5A;
                default -> 0x50505A;
            };
            float pulse = 0.85F + 0.1F * Mth.sin(t * (0.15F + charge * 0.8F));
            float scale = (be.coreTier() > 0 ? pulse : 0.7F) * (1.0F + 0.45F * charge);
            int glow = be.coreTier() > 0 ? (int) (70 + 150 * charge) : 0;
            glowingOrb(state, axis, ms, buffers, scale * 0.55F, scale * 0.85F + charge * 0.45F, color, glow, 0.0F, t * 2.0F);
        }
    }

    // ---------------------------------------------------------------- Estabilizador de gravedad

    public static class GravityStabilizer extends KineticBlockEntityRenderer<GravityStabilizerBlockEntity> {
        public GravityStabilizer(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected SuperByteBuffer getRotatedModel(GravityStabilizerBlockEntity be, BlockState state) {
            return CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state);
        }

        @Override
        protected void renderSafe(GravityStabilizerBlockEntity be, float pt, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
            super.renderSafe(be, pt, ms, buffers, light, overlay);
            BlockState state = be.getBlockState();
            Direction.Axis axis = Direction.Axis.Y;
            float t = time(be, pt);
            boolean on = be.status() == GravityStabilizerBlockEntity.Status.ACTIVE;
            float speed = on ? 1.0F : 0.12F;
            float bob = on ? 0.06F * Mth.sin(t * 0.09F) : -0.08F;
            VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
            part(CUPartials.RING_MEDIUM, state, axis, ms, solid, light,
                    b -> b.translate(0.0F, bob, 0.0F).rotateXDegrees(25.0F).rotateYDegrees(t * 3.0F * speed), 255, 255, 255, 255);
            part(CUPartials.RING_SMALL, state, axis, ms, solid, light,
                    b -> b.translate(0.0F, bob, 0.0F).rotateZDegrees(70.0F).rotateYDegrees(-t * 5.0F * speed), 255, 255, 255, 255);
            int color = on ? 0xB45AFF : 0x5A4670;
            float pulse = on ? 0.9F + 0.1F * Mth.sin(t * 0.2F) : 0.8F;
            glowingOrb(state, axis, ms, buffers, 0.5F * pulse, 0.85F * pulse, color, on ? 100 : 0, bob, t * 2.5F * speed);
        }
    }

    // ---------------------------------------------------------------- Estabilizador orbital

    public static class OrbitalStabilizer extends ShaftRenderer<OrbitalStabilizerBlockEntity> {
        public OrbitalStabilizer(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected void renderSafe(OrbitalStabilizerBlockEntity be, float pt, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
            super.renderSafe(be, pt, ms, buffers, light, overlay);
            BlockState state = be.getBlockState();
            Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
            float t = time(be, pt);
            float rpm = Math.abs(be.getSpeed());
            boolean on = be.status() == OrbitalStabilizerBlockEntity.Status.ACTIVE;
            float a = spin(t, rpm, 0.5F);
            VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
            part(CUPartials.RING_LARGE, state, axis, ms, solid, light, b -> b.rotateYDegrees(a), 255, 255, 255, 255);
            part(CUPartials.RING_MEDIUM, state, axis, ms, solid, light, b -> b.rotateYDegrees(a).rotateXDegrees(a * 1.3F), 255, 255, 255, 255);
            part(CUPartials.RING_SMALL, state, axis, ms, solid, light,
                    b -> b.rotateYDegrees(a).rotateXDegrees(a * 1.3F).rotateZDegrees(a * 1.7F), 255, 255, 255, 255);
            glowingOrb(state, axis, ms, buffers, on ? 0.35F : 0.25F, 0.65F, on ? 0x5AE6FF : 0x3C505A, on ? 110 : 0, 0.0F, t * 4.0F);
        }
    }

    // ---------------------------------------------------------------- Asistente de nave

    public static class ShipAssistant extends ShaftRenderer<ShipAssistantBlockEntity> {
        public ShipAssistant(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected void renderSafe(ShipAssistantBlockEntity be, float pt, PoseStack ms, MultiBufferSource buffers, int light, int overlay) {
            super.renderSafe(be, pt, ms, buffers, light, overlay);
            BlockState state = be.getBlockState();
            Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
            float t = time(be, pt);
            boolean ready = be.status() == ShipAssistantBlockEntity.Status.READY;
            float speed = ready ? 1.0F : 0.15F;
            VertexConsumer solid = buffers.getBuffer(RenderType.cutout());
            part(CUPartials.RING_MEDIUM, state, axis, ms, solid, light,
                    b -> b.rotateZDegrees(30.0F).rotateYDegrees(t * 1.5F * speed), 255, 255, 255, 255);
            part(CUPartials.NEEDLE, state, axis, ms, solid, light,
                    b -> b.rotateZDegrees(30.0F).rotateYDegrees(t * 4.0F * speed), 255, 255, 255, 255);
            // El "ojo" mira a un lado y a otro.
            float look = 25.0F * Mth.sin(t * 0.05F);
            float bob = 0.04F * Mth.sin(t * 0.11F);
            glowingOrb(state, axis, ms, buffers, ready ? 0.38F : 0.3F, 0.7F, ready ? 0x6EE0B4 : 0x3C5A50, ready ? 100 : 0, bob, look);
        }
    }
}
