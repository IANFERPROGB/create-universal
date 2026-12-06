package dev.createuniversal.client.sky;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.createuniversal.CreateUniversal;
import dev.createuniversal.client.effects.HyperspaceView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * El túnel del hiperespacio (1.1.0-alpha.3.6), dibujado como cielo alrededor de la cámara: vayas donde vayas por la nave,
 * estás dentro de él.
 *
 * <ul>
 *   <li><b>Paredes:</b> un cilindro largo en la dirección del viaje con vetas de luz que corren hacia atrás y giran
 *       despacio (textura hecha al vuelo: {@link #tunnelTexture()}).</li>
 *   <li><b>Estelas:</b> cientos de trazos de luz dentro del túnel que pasan de delante hacia atrás a distintas
 *       velocidades.</li>
 *   <li><b>Bocas:</b> delante, un resplandor azul blanco hacia el que se va (al final del viaje crece hasta llenarlo
 *       todo); detrás, uno violeta y tenue.</li>
 * </ul>
 */
public final class HyperspaceSky {
    private static final ResourceLocation TEXTURE = CreateUniversal.id("dynamic/hyperspace_tunnel");
    private static final float LENGTH = 260.0F;
    private static final float RADIUS = 38.0F;
    private static final int RINGS = 28;
    private static final int SIDES = 48;
    private static final int STREAKS = 540;
    private static final float STREAK_SPEED = 190.0F;

    private static final float[] S_ANGLE = new float[STREAKS];
    private static final float[] S_RADIUS = new float[STREAKS];
    private static final float[] S_PHASE = new float[STREAKS];
    private static final float[] S_SPEED = new float[STREAKS];
    private static final float[] S_WIDTH = new float[STREAKS];
    private static final int[] S_COLOR = new int[STREAKS];
    private static boolean textureReady;

    static {
        Random r = new Random(7341);
        for (int i = 0; i < STREAKS; i++) {
            S_ANGLE[i] = r.nextFloat() * Mth.TWO_PI;
            S_RADIUS[i] = 5.0F + (RADIUS - 6.0F) * (float) Math.sqrt(r.nextFloat());
            S_PHASE[i] = r.nextFloat();
            S_SPEED[i] = 0.7F + r.nextFloat() * 0.9F;
            S_WIDTH[i] = 0.12F + r.nextFloat() * r.nextFloat() * 0.5F;
            int pick = r.nextInt(10);
            S_COLOR[i] = pick < 5 ? 0xF2F6FF : pick < 8 ? 0x8FD8FF : 0xB59CFF;
        }
    }

    private HyperspaceSky() {}

    /** Pintor del cielo ({@link SpaceSky#renderSkyPass}). */
    static void paint(Matrix4f view, Matrix4f projection, Vec3 cam, float partialTick, boolean farDepth) {
        if (farDepth && PlanetRenderer.shader() != null) {
            SpaceSky.paintBlack();
        }
        float t = HyperspaceView.seconds(partialTick);
        float open = HyperspaceView.open(partialTick);
        float exit = HyperspaceView.exitGlow(partialTick);
        Vector3f u = HyperspaceView.direction();
        Vector3f a = HyperspaceView.perpendicular(u);
        Vector3f b = new Vector3f(u).cross(a);

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        drawMouths(view, projection, u, a, b, t, open, exit);
        drawWalls(view, projection, u, a, b, t, open, exit);
        drawStreaks(view, projection, u, a, b, t, open);

        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // ---------------------------------------------------------------- bocas

    private static void drawMouths(Matrix4f view, Matrix4f projection, Vector3f u, Vector3f a, Vector3f b, float t, float open, float exit) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float pulse = 0.85F + 0.15F * Mth.sin(t * 5.0F);
        // Delante: la luz hacia la que se va. Al final crece hasta tapar la vista.
        Vector3f front = new Vector3f(u).mul(LENGTH - 10.0F);
        disk(buf, front, a, b, 60.0F + 380.0F * exit * exit, 0xEAF4FF, Math.min(1.0F, (0.75F * pulse + exit) * open), 0x5FA8FF);
        disk(buf, front, a, b, 150.0F + 300.0F * exit, 0x6FB6FF, 0.35F * open + 0.5F * exit, 0x1A2A6A);
        // Detrás: de donde se viene, violeta y tenue.
        Vector3f back = new Vector3f(u).mul(-(LENGTH - 10.0F));
        disk(buf, back, a, b, 80.0F, 0x9B6BFF, 0.35F * open, 0x2A1050);
        draw(buf, GameRenderer.getPositionColorShader(), view, projection);
    }

    /** Disco de luz perpendicular al túnel: brillante en el centro y transparente en el borde. */
    private static void disk(BufferBuilder buf, Vector3f c, Vector3f a, Vector3f b, float radius, int inner, float alpha, int outer) {
        int n = 32;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n;
            float a1 = (i + 1) * Mth.TWO_PI / n;
            vertex(buf, c.x, c.y, c.z, inner, alpha);
            vertex(buf, c.x + (a.x * Mth.cos(a0) + b.x * Mth.sin(a0)) * radius, c.y + (a.y * Mth.cos(a0) + b.y * Mth.sin(a0)) * radius,
                    c.z + (a.z * Mth.cos(a0) + b.z * Mth.sin(a0)) * radius, outer, 0.0F);
            vertex(buf, c.x + (a.x * Mth.cos(a1) + b.x * Mth.sin(a1)) * radius, c.y + (a.y * Mth.cos(a1) + b.y * Mth.sin(a1)) * radius,
                    c.z + (a.z * Mth.cos(a1) + b.z * Mth.sin(a1)) * radius, outer, 0.0F);
        }
    }

    // ---------------------------------------------------------------- paredes

    private static void drawWalls(Matrix4f view, Matrix4f projection, Vector3f u, Vector3f a, Vector3f b, float t, float open, float exit) {
        if (!textureReady) {
            DynamicTexture texture = new DynamicTexture(tunnelTexture());
            texture.setFilter(true, false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
            textureReady = true;
        }
        RenderSystem.setShaderTexture(0, TEXTURE);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR);
        float scroll = t * 1.6F;
        float twist = t * 0.035F;
        for (int k = 0; k < RINGS; k++) {
            float z0 = -LENGTH + 2.0F * LENGTH * k / RINGS;
            float z1 = -LENGTH + 2.0F * LENGTH * (k + 1) / RINGS;
            for (int s = 0; s < SIDES; s++) {
                float th0 = s * Mth.TWO_PI / SIDES;
                float th1 = (s + 1) * Mth.TWO_PI / SIDES;
                wall(buf, u, a, b, z0, th0, t, scroll, twist, open, exit);
                wall(buf, u, a, b, z0, th1, t, scroll, twist, open, exit);
                wall(buf, u, a, b, z1, th1, t, scroll, twist, open, exit);
                wall(buf, u, a, b, z0, th0, t, scroll, twist, open, exit);
                wall(buf, u, a, b, z1, th1, t, scroll, twist, open, exit);
                wall(buf, u, a, b, z1, th0, t, scroll, twist, open, exit);
            }
        }
        draw(buf, GameRenderer.getPositionTexColorShader(), view, projection);
    }

    private static void wall(BufferBuilder buf, Vector3f u, Vector3f a, Vector3f b, float z, float th, float t, float scroll, float twist,
                             float open, float exit) {
        // El túnel "respira" un poco y se abre al principio (empieza ancho y se cierra alrededor de la nave).
        float wobble = 1.0F + 0.05F * Mth.sin(th * 3.0F + t * 2.0F + z * 0.03F);
        float r = RADIUS * wobble * (1.0F + 2.5F * (1.0F - open));
        float c = Mth.cos(th);
        float s = Mth.sin(th);
        float x = u.x * z + (a.x * c + b.x * s) * r;
        float y = u.y * z + (a.y * c + b.y * s) * r;
        float w = u.z * z + (a.z * c + b.z * s) * r;
        float along = z / LENGTH; // -1 detrás, 1 delante
        float fade = 1.0F - along * along * along * along;
        float front = (along + 1.0F) * 0.5F;
        int color = lerpColor(0x7A4CE0, 0x8CCBFF, front);
        float alpha = (0.55F + 0.35F * front) * fade * open * (1.0F + exit);
        buf.addVertex(x, y, w).setUv(th / Mth.TWO_PI * 3.0F + twist, along * 1.6F + scroll)
                .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255));
    }

    // ---------------------------------------------------------------- estelas

    private static void drawStreaks(Matrix4f view, Matrix4f projection, Vector3f u, Vector3f a, Vector3f b, float t, float open) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float span = 2.0F * LENGTH;
        float spin = t * 0.12F;
        Vector3f head = new Vector3f();
        Vector3f tail = new Vector3f();
        Vector3f side = new Vector3f();
        for (int i = 0; i < STREAKS; i++) {
            float travel = (S_PHASE[i] * span + t * STREAK_SPEED * S_SPEED[i]) % span;
            float z = LENGTH - travel; // de delante hacia atrás
            float len = 14.0F + 40.0F * S_SPEED[i];
            float ang = S_ANGLE[i] + spin;
            float r = S_RADIUS[i] * (1.0F + 2.5F * (1.0F - open));
            float c = Mth.cos(ang);
            float s = Mth.sin(ang);
            head.set(u.x * z + (a.x * c + b.x * s) * r, u.y * z + (a.y * c + b.y * s) * r, u.z * z + (a.z * c + b.z * s) * r);
            tail.set(head).add(u.x * len, u.y * len, u.z * len);
            side.set(u).cross(head);
            if (side.lengthSquared() < 1e-6F) {
                continue;
            }
            side.normalize().mul(S_WIDTH[i] * (1.0F + head.length() * 0.01F));
            float along = z / LENGTH;
            float alpha = open * (1.0F - along * along) * 0.95F;
            int col = S_COLOR[i];
            vertex(buf, head.x + side.x, head.y + side.y, head.z + side.z, col, alpha);
            vertex(buf, head.x - side.x, head.y - side.y, head.z - side.z, col, alpha);
            vertex(buf, tail.x - side.x * 0.3F, tail.y - side.y * 0.3F, tail.z - side.z * 0.3F, col, 0.0F);
            vertex(buf, head.x + side.x, head.y + side.y, head.z + side.z, col, alpha);
            vertex(buf, tail.x - side.x * 0.3F, tail.y - side.y * 0.3F, tail.z - side.z * 0.3F, col, 0.0F);
            vertex(buf, tail.x + side.x * 0.3F, tail.y + side.y * 0.3F, tail.z + side.z * 0.3F, col, 0.0F);
        }
        draw(buf, GameRenderer.getPositionColorShader(), view, projection);
    }

    // ---------------------------------------------------------------- ayudas

    private static void vertex(BufferBuilder buf, float x, float y, float z, int rgb, float alpha) {
        buf.addVertex(x, y, z).setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255));
    }

    private static int lerpColor(int c0, int c1, float f) {
        int r = (int) Mth.lerp(f, c0 >> 16 & 255, c1 >> 16 & 255);
        int g = (int) Mth.lerp(f, c0 >> 8 & 255, c1 >> 8 & 255);
        int b = (int) Mth.lerp(f, c0 & 255, c1 & 255);
        return r << 16 | g << 8 | b;
    }

    /** Dibuja con las matrices del cielo (no las de RenderSystem: con shaders de Iris se pinta después del mundo). */
    private static void draw(BufferBuilder buf, ShaderInstance shader, Matrix4f view, Matrix4f projection) {
        MeshData mesh = buf.build();
        if (mesh == null || shader == null) {
            if (mesh != null) {
                mesh.close();
            }
            return;
        }
        shader.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, view, projection, Minecraft.getInstance().getWindow());
        shader.apply();
        BufferUploader.draw(mesh);
        shader.clear();
    }

    /**
     * Las vetas de las paredes: blanco con transparencia, repetible por los cuatro lados. Alrededor (x) 256 columnas; a lo
     * largo (y) 512 filas con trazos largos de luz.
     */
    private static NativeImage tunnelTexture() {
        int w = 256;
        int h = 512;
        NativeImage img = new NativeImage(w, h, false);
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                float fine = noise(x / 3.0F, y / 40.0F, w / 3, h / 40, 11);
                float mid = noise(x / 9.0F, y / 96.0F, w / 9, h / 96, 23);
                float broad = noise(x / 32.0F, y / 128.0F, w / 32, h / 128, 37);
                float v = (float) Math.pow(fine, 3.0) * 1.3F + (float) Math.pow(mid, 2.0) * 0.55F + broad * 0.2F;
                int alpha = (int) (Mth.clamp(v, 0.0F, 1.0F) * 255);
                img.setPixelRGBA(x, y, alpha << 24 | 0xFFFFFF);
            }
        }
        return img;
    }

    /** Ruido suave que se repite cada {@code px} × {@code py} celdas. */
    private static float noise(float x, float y, int px, int py, int seed) {
        int x0 = Mth.floor(x);
        int y0 = Mth.floor(y);
        float fx = x - x0;
        float fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float v00 = hash(Math.floorMod(x0, px), Math.floorMod(y0, py), seed);
        float v10 = hash(Math.floorMod(x0 + 1, px), Math.floorMod(y0, py), seed);
        float v01 = hash(Math.floorMod(x0, px), Math.floorMod(y0 + 1, py), seed);
        float v11 = hash(Math.floorMod(x0 + 1, px), Math.floorMod(y0 + 1, py), seed);
        return Mth.lerp(fy, Mth.lerp(fx, v00, v10), Mth.lerp(fx, v01, v11));
    }

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 982451653;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
