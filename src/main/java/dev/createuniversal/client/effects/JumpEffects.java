package dev.createuniversal.client.effects;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

import java.util.Random;

/**
 * Lo que ve quien va a bordo durante un salto interestelar (1.1.0-alpha.3.3):
 *
 * <ol>
 *   <li><b>Carga</b> (20 s): la imagen tiembla cada vez más, los bordes se tiñen de violeta y laten, y en los últimos
 *       segundos empiezan a pasar estelas de estrellas.</li>
 *   <li><b>Arranque</b> (1 s): las estrellas se estiran desde el centro, el campo de visión se estira y todo vibra.</li>
 *   <li><b>Hiperespacio</b> (1.1.0-alpha.3.6): destello azul y se abre el túnel en 3D ({@code HyperspaceSky}, {@link
 *       HyperspaceView}), por el que se puede andar por la nave.</li>
 *   <li><b>Llegada:</b> destello blanco violáceo, sacudida fuerte que se calma y las estelas frenan hasta pararse.</li>
 * </ol>
 * La carga la manda el servidor ({@code JumpChargePayload}); la entrada y la llegada, los efectos de transición
 * {@code HYPER_ENTER} y {@code JUMP}. Lo que ven los de fuera lo pinta {@link JumpTrails}.
 */
public final class JumpEffects {
    private static final int STREAKS = 90;
    private static final Random RANDOM = new Random();
    private static final float[] ANGLE = new float[STREAKS];
    private static final float[] DIST = new float[STREAKS];
    private static final float[] SPEED = new float[STREAKS];
    private static final int[] COLOR = new int[STREAKS];

    /** 0 a 1 mientras carga; 0 sin carga. */
    private static float charge;
    private static float shownCharge;
    private static long chargeUpdated;
    /** Ticks de túnel que quedan (salto en marcha), y cuánto queda de frenada tras llegar. */
    private static int tunnel;
    private static int arrival;
    private static float flash;
    private static float shake;
    private static float fovPunch;
    private static int ticks;

    static {
        for (int i = 0; i < STREAKS; i++) {
            respawn(i, true);
        }
    }

    private JumpEffects() {}

    private static void respawn(int i, boolean anywhere) {
        ANGLE[i] = RANDOM.nextFloat() * Mth.TWO_PI;
        DIST[i] = anywhere ? RANDOM.nextFloat() : RANDOM.nextFloat() * 0.08F;
        SPEED[i] = 0.6F + RANDOM.nextFloat() * 1.4F;
        int pick = RANDOM.nextInt(10);
        COLOR[i] = pick < 6 ? 0xF4F0FF : pick < 8 ? 0xB8A2FF : 0x9FE8FF;
    }

    /** Llega del servidor: progreso de la carga (0–1), 2 = sale el salto ahora, −1 = cancelado. */
    public static void onCharge(float progress) {
        Minecraft mc = Minecraft.getInstance();
        if (progress < 0.0F) {
            charge = 0.0F;
            return;
        }
        if (progress >= 2.0F) {
            // Arranque (1.1.0-alpha.3.6): un segundo de estrellas estirándose antes de entrar en el hiperespacio.
            charge = 0.0F;
            tunnel = dev.createuniversal.space.galaxy.StarJump.LAUNCH_TICKS + 4;
            fovPunch = 1.0F;
            shake = 2.2F;
            for (int i = 0; i < STREAKS; i++) {
                respawn(i, true);
            }
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.5F, 1.0F));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_SONIC_BOOM, 0.6F, 1.2F));
            return;
        }
        charge = progress;
        chargeUpdated = System.currentTimeMillis();
    }

    /** La nave acaba de entrar en el hiperespacio: destello azul, sacudida y el túnel (HyperspaceSky) se abre. */
    public static void enterHyperspace() {
        tunnel = 0;
        arrival = 0;
        flash = 0.9F;
        shake = Math.max(shake, 2.0F);
        fovPunch = Math.max(fovPunch, 1.0F);
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_SONIC_BOOM, 0.6F, 0.8F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ILLUSIONER_CAST_SPELL, 0.8F, 0.6F));
    }

    /** La nave ya está en el otro sistema. */
    public static void arrive() {
        tunnel = 0;
        arrival = 40;
        flash = 1.0F;
        shake = Math.max(shake, 2.6F);
        fovPunch = Math.max(fovPunch, 0.6F);
        Minecraft mc = Minecraft.getInstance();
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BEACON_DEACTIVATE, 0.8F, 1.0F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.GENERIC_EXPLODE.value(), 0.4F, 0.5F));
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0F, 0.6F));
    }

    private static boolean active() {
        return shownCharge > 0.001F || tunnel > 0 || arrival > 0 || flash > 0.0F || shake > 0.01F;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ticks++;
        if (charge > 0.0F && System.currentTimeMillis() - chargeUpdated > 2000) {
            charge = 0.0F; // el servidor ha dejado de avisar: se ha cancelado o se ha bajado de la nave
        }
        shownCharge += (charge - shownCharge) * 0.2F;
        if (tunnel > 0) {
            tunnel--;
            if (tunnel == 0 && arrival == 0) {
                arrival = 30; // por si la llegada tarda: se va frenando solo
            }
        } else if (arrival > 0) {
            arrival--;
        }
        flash = Math.max(0.0F, flash - 0.05F);
        shake *= 0.93F;
        fovPunch *= 0.9F;
        // Las estelas avanzan hacia fuera: deprisa en el túnel, cada vez más despacio al llegar.
        float advance = tunnel > 0 ? 0.06F : arrival > 0 ? 0.05F * arrival / 40.0F : shownCharge > 0.75F ? 0.02F * (shownCharge - 0.75F) * 4.0F : 0.0F;
        for (int i = 0; i < STREAKS; i++) {
            DIST[i] += advance * SPEED[i] * (0.3F + DIST[i]);
            if (DIST[i] > 1.2F) {
                respawn(i, false);
            }
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!active()) {
            return;
        }
        float t = ticks + (float) event.getPartialTick();
        float amp = shownCharge * shownCharge * 1.6F + shake + (tunnel > 0 ? 0.8F : 0.0F);
        if (amp <= 0.001F) {
            return;
        }
        event.setYaw(event.getYaw() + amp * (Mth.sin(t * 1.9F) * 0.6F + Mth.sin(t * 4.3F) * 0.4F));
        event.setPitch(event.getPitch() + amp * (Mth.cos(t * 2.3F) * 0.6F + Mth.sin(t * 5.1F) * 0.3F));
        event.setRoll(event.getRoll() + amp * 0.8F * Mth.sin(t * 1.3F));
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!active()) {
            return;
        }
        double stretch = 1.0 + 0.05 * shownCharge * shownCharge + (tunnel > 0 ? 0.35 : 0.0) * Math.min(1.0, tunnel / 10.0) + 0.25 * fovPunch;
        event.setFOV(event.getFOV() * stretch);
    }

    /** Capa de la interfaz: bordes violetas, estelas y destello. */
    public static void render(GuiGraphics g, DeltaTracker delta) {
        if (!active()) {
            return;
        }
        int w = g.guiWidth();
        int h = g.guiHeight();
        float t = ticks + delta.getGameTimeDeltaPartialTick(false);
        // Bordes violetas que laten al ritmo de la carga.
        float edge = Math.max(shownCharge * (0.55F + 0.15F * Mth.sin(t * (0.2F + shownCharge * 0.6F))), tunnel > 0 ? 0.7F : 0.0F);
        if (edge > 0.01F) {
            int a = (int) (edge * 200);
            int band = (int) (Math.min(w, h) * (0.12F + 0.1F * edge));
            g.fillGradient(0, 0, w, band, a << 24 | 0x2A0F4A, 0x002A0F4A);
            g.fillGradient(0, h - band, w, h, 0x002A0F4A, a << 24 | 0x2A0F4A);
            sideGradient(g, 0, 0, band, h, a, true);
            sideGradient(g, w - band, 0, w, h, a, false);
        }
        float streaks = tunnel > 0 ? 1.0F : arrival > 0 ? arrival / 40.0F : Math.max(0.0F, (shownCharge - 0.75F) * 4.0F) * 0.6F;
        if (streaks > 0.01F) {
            drawStreaks(g, w, h, streaks, tunnel > 0);
        }
        if (flash > 0.0F) {
            int a = (int) (Math.min(1.0F, flash) * 235);
            g.fill(0, 0, w, h, a << 24 | 0xF3ECFF);
        }
    }

    private static void sideGradient(GuiGraphics g, int x0, int y0, int x1, int y1, int alpha, boolean left) {
        // fillGradient solo va de arriba abajo: el lateral se hace por columnas.
        int width = x1 - x0;
        for (int i = 0; i < width; i += 2) {
            float f = left ? 1.0F - i / (float) width : i / (float) width;
            int a = (int) (alpha * f * f);
            g.fill(x0 + i, y0, x0 + i + 2, y1, a << 24 | 0x2A0F4A);
        }
    }

    private static void drawStreaks(GuiGraphics g, int w, int h, float strength, boolean warp) {
        float cx = w * 0.5F;
        float cy = h * 0.5F;
        float reach = (float) Math.hypot(cx, cy);
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < STREAKS; i++) {
            float d = DIST[i];
            float len = (warp ? 0.25F : 0.1F) * SPEED[i] * (0.2F + d) * strength;
            float r0 = reach * d;
            float r1 = reach * (d + len);
            float ca = Mth.cos(ANGLE[i]);
            float sa = Mth.sin(ANGLE[i]);
            float thick = 0.6F + 1.4F * d;
            float px = -sa * thick;
            float py = ca * thick;
            int c = COLOR[i];
            int aHead = (int) (Math.min(1.0F, d * 2.0F) * 230 * strength);
            buf.addVertex(m, cx + ca * r0, cy + sa * r0, 0).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, 0);
            buf.addVertex(m, cx + ca * r1 + px, cy + sa * r1 + py, 0).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, aHead);
            buf.addVertex(m, cx + ca * r1 - px, cy + sa * r1 - py, 0).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, aHead);
            buf.addVertex(m, cx + ca * r0, cy + sa * r0, 0).setColor(c >> 16 & 255, c >> 8 & 255, c & 255, 0);
        }
        BufferUploader.drawWithShader(buf.buildOrThrow());
        RenderSystem.disableBlend();
    }
}
