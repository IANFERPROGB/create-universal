package dev.createuniversal.client.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Efectos de la dimensión de los planetas generados (1.1.0-alpha.4): el cielo de {@link GeneratedSurfaceSky}, sin nubes
 * ni lluvia, y la niebla del color del cielo del planeta donde está la cámara (negra sin aire).
 */
public final class GeneratedSurfaceSkyEffects extends DimensionSpecialEffects {
    public GeneratedSurfaceSkyEffects() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        GeneratedSurfaceSky.Where w = GeneratedSurfaceSky.where(cam.x, cam.z);
        if (w == null || w.surface().airless()) {
            return Vec3.ZERO;
        }
        int c = w.planet().skyColor();
        float day = GeneratedSurfaceSky.daylight(w, SpaceClock.renderTime(1.0F));
        return new Vec3((c >> 16 & 255) / 255.0, (c >> 8 & 255) / 255.0, (c & 255) / 255.0).scale(0.04 + 0.96 * day);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix, Camera camera,
                             Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        FogRenderer.setupNoFog();
        SpaceSky.renderSkyPass(modelViewMatrix, projectionMatrix, camera, partialTick, GeneratedSurfaceSky::paint);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        setupFog.run();
        return true;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY, double camZ,
                                Matrix4f modelViewMatrix, Matrix4f projectionMatrix) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, LightTexture lightTexture, double camX, double camY, double camZ) {
        return true;
    }
}
