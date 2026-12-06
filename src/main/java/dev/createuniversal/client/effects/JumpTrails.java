package dev.createuniversal.client.effects;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.createuniversal.network.JumpTrailPayload;
import dev.createuniversal.space.CUDimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Las estelas de luz del salto vistas desde fuera (1.1.0-alpha.3.6). Las ve cualquiera que esté cerca, y también quien va
 * a bordo en tercera persona:
 *
 * <ul>
 *   <li><b>Salida:</b> durante el segundo de arranque la nave se carga de luz y le crece una estela por detrás; luego sale
 *       disparada: la punta de un rayo se aleja en un instante y deja un trazo de luz que se va apagando.</li>
 *   <li><b>Llegada:</b> el rayo entra de lejos, se para donde aparece la nave y estalla en un destello.</li>
 *   <li><b>En el hiperespacio:</b> la nave lleva siempre una estela larga detrás y un brillo delante.</li>
 * </ul>
 */
public final class JumpTrails {
    private static final int LAUNCH = dev.createuniversal.space.galaxy.StarJump.LAUNCH_TICKS;
    private static final float REACH = 4000.0F;
    private static final int CORE = 0xF4F8FF;
    private static final int GLOW = 0x7FB8FF;
    private static final int VIOLET = 0xA27BFF;

    /** {@code dimension} null: la de la llegada, la primera que no sea el hiperespacio. */
    private record Trail(ResourceKey<Level> dimension, Vec3 pos, Vector3f dir, float size, int kind, int start) {}

    private static final List<Trail> TRAILS = new ArrayList<>();
    private static int ticks;

    private JumpTrails() {}

    public static void add(JumpTrailPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Vector3f dir = new Vector3f(p.dx(), p.dy(), p.dz());
        if (dir.lengthSquared() < 1e-6F) {
            dir.set(1, 0, 0);
        }
        dir.normalize();
        ResourceKey<Level> dim = mc.level.dimension();
        if (p.kind() == JumpTrailPayload.ARRIVE && dim == CUDimensions.HYPERSPACE) {
            dim = null; // todavía no ha llegado el cambio de dimensión
        }
        TRAILS.add(new Trail(dim, new Vec3(p.x(), p.y(), p.z()), dir, Math.max(3.0F, p.size()), p.kind(), ticks));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ticks++;
        TRAILS.removeIf(t -> ticks - t.start > (t.kind == JumpTrailPayload.DEPART ? LAUNCH + 90 : 80));
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        boolean hyper = HyperspaceView.inHyperspace();
        if (TRAILS.isEmpty() && !(hyper && HyperspaceView.shipCenter() != null)) {
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (Trail t : TRAILS) {
            boolean here = t.dimension != null ? t.dimension == mc.level.dimension() : !hyper;
            if (!here) {
                continue;
            }
            float age = ticks - t.start + partial;
            if (t.kind == JumpTrailPayload.DEPART) {
                departure(buf, cam, t, age);
            } else {
                arrival(buf, cam, t, age);
            }
        }
        if (hyper && HyperspaceView.shipCenter() != null) {
            wake(buf, cam, ticks + partial);
        }
        MeshData mesh = buf.build();
        if (mesh == null) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void departure(BufferBuilder buf, Vec3 cam, Trail t, float age) {
        float s = t.size;
        Vec3 d = new Vec3(t.dir);
        if (age < LAUNCH) {
            // Arranque: la luz se acumula en la nave y le crece la estela.
            float k = age / LAUNCH;
            orb(buf, cam, t.pos, s * (0.4F + 0.9F * k), GLOW, 0.25F + 0.5F * k);
            orb(buf, cam, t.pos, s * (0.2F + 0.4F * k), CORE, 0.3F + 0.6F * k);
            Vec3 from = t.pos.subtract(d.scale(s * 0.4));
            Vec3 to = t.pos.subtract(d.scale(s * (0.4F + 7.0F * k * k)));
            beam(buf, cam, from, to, s * 0.18F, CORE, 0.9F * k, 0.0F);
            beam(buf, cam, from, to, s * 0.6F, VIOLET, 0.35F * k, 0.0F);
            return;
        }
        float after = age - LAUNCH;
        // La punta sale disparada (en ~8 ticks llega lejísimos) y la cola la sigue más despacio mientras se apaga.
        float headK = Mth.clamp(after / 8.0F, 0.0F, 1.0F);
        float head = REACH * headK * headK;
        float tailK = Mth.clamp((after - 6.0F) / 55.0F, 0.0F, 1.0F);
        float tail = REACH * tailK * tailK;
        float fade = 1.0F - Mth.clamp((after - 8.0F) / 70.0F, 0.0F, 1.0F);
        Vec3 from = t.pos.add(d.scale(tail));
        Vec3 to = t.pos.add(d.scale(Math.max(head, tail + 1.0F)));
        beam(buf, cam, from, to, s * 0.22F, CORE, 0.6F * fade, fade);
        beam(buf, cam, from, to, s * 0.9F, GLOW, 0.22F * fade, 0.45F * fade);
        beam(buf, cam, from, to, s * 2.0F, VIOLET, 0.06F * fade, 0.15F * fade);
        // La estela que tenía detrás se queda un momento donde estaba la nave.
        float behind = Math.max(0.0F, 1.0F - after / 15.0F);
        if (behind > 0.0F) {
            beam(buf, cam, t.pos, t.pos.subtract(d.scale(s * 7.4F)), s * 0.18F, CORE, 0.9F * behind, 0.0F);
        }
        // Destello en el punto de partida.
        float flash = Math.max(0.0F, 1.0F - after / 14.0F);
        if (flash > 0.0F) {
            orb(buf, cam, t.pos, s * (1.2F + 1.8F * (1.0F - flash)), CORE, flash);
            orb(buf, cam, t.pos, s * (2.5F + 3.0F * (1.0F - flash)), GLOW, 0.5F * flash);
        }
    }

    private static void arrival(BufferBuilder buf, Vec3 cam, Trail t, float age) {
        float s = t.size;
        Vec3 d = new Vec3(t.dir);
        // El rayo entra de lejos (por detrás de la nave) y su punta se para en ella.
        float headK = Mth.clamp(age / 5.0F, 0.0F, 1.0F);
        float head = REACH * (1.0F - headK) * (1.0F - headK);
        float tailK = Mth.clamp((age - 4.0F) / 45.0F, 0.0F, 1.0F);
        float tail = REACH * (1.0F - (float) Math.sqrt(tailK));
        float fade = 1.0F - Mth.clamp((age - 8.0F) / 55.0F, 0.0F, 1.0F);
        Vec3 from = t.pos.subtract(d.scale(Math.max(tail, head + 1.0F)));
        Vec3 to = t.pos.subtract(d.scale(head));
        beam(buf, cam, from, to, s * 0.22F, CORE, 0.1F * fade, fade);
        beam(buf, cam, from, to, s * 0.9F, GLOW, 0.05F * fade, 0.45F * fade);
        float flash = age < 4.0F ? 0.0F : Math.max(0.0F, 1.0F - (age - 4.0F) / 16.0F);
        if (flash > 0.0F) {
            orb(buf, cam, t.pos, s * (1.0F + 2.0F * (1.0F - flash)), CORE, flash);
            orb(buf, cam, t.pos, s * (2.5F + 4.0F * (1.0F - flash)), GLOW, 0.5F * flash);
        }
    }

    /** La estela de la nave en el hiperespacio. */
    private static void wake(BufferBuilder buf, Vec3 cam, float time) {
        Vec3 c = HyperspaceView.shipCenter();
        float s = HyperspaceView.shipSize();
        Vec3 d = new Vec3(HyperspaceView.direction());
        float open = HyperspaceView.open(0.0F);
        float flicker = 0.85F + 0.15F * Mth.sin(time * 1.7F) * Mth.sin(time * 0.53F);
        Vec3 from = c.subtract(d.scale(s * 0.45));
        Vec3 to = c.subtract(d.scale(s * 0.45 + 260.0));
        beam(buf, cam, from, to, s * 0.16F, CORE, 0.85F * flicker * open, 0.0F);
        beam(buf, cam, from, to, s * 0.55F, GLOW, 0.3F * flicker * open, 0.0F);
        beam(buf, cam, from, to, s * 1.3F, VIOLET, 0.08F * open, 0.0F);
        orb(buf, cam, c.add(d.scale(s * 0.6)), s * 0.8F, GLOW, 0.18F * open);
        flyby(buf, cam, d, time, open);
    }

    private static final int FLY = 160;
    private static final float FLY_SPAN = 220.0F;
    private static final float[] F_ANGLE = new float[FLY];
    private static final float[] F_RADIUS = new float[FLY];
    private static final float[] F_PHASE = new float[FLY];
    private static final float[] F_SPEED = new float[FLY];
    private static final int[] F_COLOR = new int[FLY];

    static {
        java.util.Random r = new java.util.Random(91);
        for (int i = 0; i < FLY; i++) {
            F_ANGLE[i] = r.nextFloat() * Mth.TWO_PI;
            F_RADIUS[i] = 2.5F + 26.0F * r.nextFloat() * r.nextFloat();
            F_PHASE[i] = r.nextFloat();
            F_SPEED[i] = 0.7F + r.nextFloat() * 0.8F;
            int pick = r.nextInt(10);
            F_COLOR[i] = pick < 6 ? CORE : pick < 9 ? GLOW : VIOLET;
        }
    }

    /**
     * Trazos de luz que pasan rozando la nave hacia atrás, a su alrededor (centrados en la cámara pero dibujados en el
     * mundo: los tapan las paredes de la nave y se ven moverse al andar o girar la cabeza).
     */
    private static void flyby(BufferBuilder buf, Vec3 cam, Vec3 d, float time, float open) {
        Vector3f dir = new Vector3f((float) d.x, (float) d.y, (float) d.z);
        Vector3f a = HyperspaceView.perpendicular(dir);
        Vector3f b = new Vector3f(dir).cross(a);
        for (int i = 0; i < FLY; i++) {
            float travel = (F_PHASE[i] * FLY_SPAN + time * 6.0F * F_SPEED[i]) % FLY_SPAN;
            float z = FLY_SPAN * 0.5F - travel;
            float len = 6.0F + 14.0F * F_SPEED[i];
            float ang = F_ANGLE[i];
            float r = F_RADIUS[i];
            Vec3 head = cam.add(d.scale(z)).add(a.x * Mth.cos(ang) * r + b.x * Mth.sin(ang) * r,
                    a.y * Mth.cos(ang) * r + b.y * Mth.sin(ang) * r, a.z * Mth.cos(ang) * r + b.z * Mth.sin(ang) * r);
            Vec3 tail = head.add(d.scale(len));
            float edge = Math.abs(z) / (FLY_SPAN * 0.5F);
            float alpha = open * (1.0F - edge * edge) * 0.9F;
            beam(buf, cam, head, tail, 0.12F + 0.04F * r * 0.1F, F_COLOR[i], alpha, 0.0F);
        }
    }

    // ---------------------------------------------------------------- figuras

    /** Rayo de {@code a} a {@code b}, siempre de cara a la cámara, con el brillo de cada punta. */
    private static void beam(BufferBuilder buf, Vec3 cam, Vec3 a, Vec3 b, float width, int rgb, float alphaA, float alphaB) {
        if (alphaA <= 0.001F && alphaB <= 0.001F) {
            return;
        }
        Vector3f pa = rel(a, cam);
        Vector3f pb = rel(b, cam);
        Vector3f axis = new Vector3f(pb).sub(pa);
        if (axis.lengthSquared() < 1e-6F) {
            return;
        }
        Vector3f mid = new Vector3f(pa).add(pb).mul(0.5F);
        Vector3f side = new Vector3f(axis).cross(mid);
        if (side.lengthSquared() < 1e-6F) {
            side = HyperspaceView.perpendicular(axis.normalize(new Vector3f()));
        }
        side.normalize().mul(width * 0.5F);
        // Dos tiras: el centro opaco y los bordes que se desvanecen.
        strip(buf, pa, pb, new Vector3f(), side, rgb, alphaA, alphaB, 1.0F, 0.0F);
        strip(buf, pa, pb, new Vector3f(), new Vector3f(side).mul(-1.0F), rgb, alphaA, alphaB, 1.0F, 0.0F);
    }

    private static void strip(BufferBuilder buf, Vector3f pa, Vector3f pb, Vector3f in, Vector3f out, int rgb, float alphaA, float alphaB,
                              float inner, float outer) {
        Vector3f a0 = new Vector3f(pa).add(in);
        Vector3f a1 = new Vector3f(pa).add(out);
        Vector3f b0 = new Vector3f(pb).add(in);
        Vector3f b1 = new Vector3f(pb).add(out);
        vertex(buf, a0, rgb, alphaA * inner);
        vertex(buf, b0, rgb, alphaB * inner);
        vertex(buf, b1, rgb, alphaB * outer);
        vertex(buf, a0, rgb, alphaA * inner);
        vertex(buf, b1, rgb, alphaB * outer);
        vertex(buf, a1, rgb, alphaA * outer);
    }

    /** Bola de luz de cara a la cámara: brillante en el centro y transparente en el borde. */
    private static void orb(BufferBuilder buf, Vec3 cam, Vec3 center, float radius, int rgb, float alpha) {
        if (alpha <= 0.001F) {
            return;
        }
        Vector3f c = rel(center, cam);
        Vector3f view = new Vector3f(c);
        if (view.lengthSquared() < 1e-6F) {
            view.set(0, 0, 1);
        }
        view.normalize();
        Vector3f a = HyperspaceView.perpendicular(view);
        Vector3f b = new Vector3f(view).cross(a);
        int n = 24;
        for (int i = 0; i < n; i++) {
            float t0 = i * Mth.TWO_PI / n;
            float t1 = (i + 1) * Mth.TWO_PI / n;
            vertex(buf, c, rgb, alpha);
            vertex(buf, new Vector3f(c).add(new Vector3f(a).mul(Mth.cos(t0) * radius)).add(new Vector3f(b).mul(Mth.sin(t0) * radius)), rgb, 0.0F);
            vertex(buf, new Vector3f(c).add(new Vector3f(a).mul(Mth.cos(t1) * radius)).add(new Vector3f(b).mul(Mth.sin(t1) * radius)), rgb, 0.0F);
        }
    }

    private static Vector3f rel(Vec3 p, Vec3 cam) {
        return new Vector3f((float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z));
    }

    private static void vertex(BufferBuilder buf, Vector3f p, int rgb, float alpha) {
        buf.addVertex(p.x, p.y, p.z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255));
    }
}
