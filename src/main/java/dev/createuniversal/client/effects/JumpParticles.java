package dev.createuniversal.client.effects;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Cómo se ven y se mueven las partículas del salto ({@code CUParticles}). Todas brillan solas (sin sombra). */
public final class JumpParticles {
    private JumpParticles() {}

    /** Chispa de salto: va hacia donde se la lanza, frenando, de cian a violeta y cada vez más pequeña. */
    public static class WarpSpark extends TextureSheetParticle {
        private final SpriteSet sprites;

        WarpSpark(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz);
            this.sprites = sprites;
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.friction = 0.94F;
            this.hasPhysics = false;
            this.gravity = 0.0F;
            this.lifetime = 16 + random.nextInt(10);
            this.quadSize = 0.12F + random.nextFloat() * 0.08F;
            setSpriteFromAge(sprites);
            tint(0.0F);
        }

        private void tint(float f) {
            // Cian → violeta según envejece.
            setColor(Mth.lerp(f, 0.35F, 0.78F), Mth.lerp(f, 0.95F, 0.42F), 1.0F);
            setAlpha(1.0F - f * f);
        }

        @Override
        public void tick() {
            super.tick();
            float f = age / (float) lifetime;
            tint(f);
            quadSize *= 0.97F;
            setSpriteFromAge(sprites);
        }

        @Override
        protected int getLightColor(float partialTick) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Onda de choque: crece hasta su tamaño y se apaga. */
    public static class JumpRing extends TextureSheetParticle {
        private final float maxSize;

        JumpRing(ClientLevel level, double x, double y, double z, double size, SpriteSet sprites) {
            super(level, x, y, z);
            this.maxSize = (float) (size > 0.0 ? size : 4.0);
            this.xd = 0;
            this.yd = 0;
            this.zd = 0;
            this.hasPhysics = false;
            this.gravity = 0.0F;
            this.lifetime = 18 + (int) Math.min(20, maxSize);
            this.quadSize = 0.2F;
            pickSprite(sprites);
            setColor(0.85F, 0.7F, 1.0F);
        }

        @Override
        public void tick() {
            super.tick();
            float f = age / (float) lifetime;
            float ease = 1.0F - (1.0F - f) * (1.0F - f) * (1.0F - f);
            quadSize = 0.2F + maxSize * ease;
            setAlpha((1.0F - f) * 0.9F);
            setColor(Mth.lerp(f, 0.95F, 0.55F), Mth.lerp(f, 0.85F, 0.35F), 1.0F);
        }

        @Override
        protected int getLightColor(float partialTick) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    /** Estela de luz: un trazo estirado en la dirección del movimiento, como las estrellas al saltar. */
    public static class StarStreak extends TextureSheetParticle {
        StarStreak(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites) {
            super(level, x, y, z, vx, vy, vz);
            this.xd = vx;
            this.yd = vy;
            this.zd = vz;
            this.friction = 0.985F;
            this.hasPhysics = false;
            this.gravity = 0.0F;
            this.lifetime = 14 + random.nextInt(12);
            this.quadSize = 0.06F + random.nextFloat() * 0.05F;
            pickSprite(sprites);
            float warm = random.nextFloat();
            setColor(0.75F + 0.25F * warm, 0.8F + 0.1F * warm, 1.0F);
        }

        @Override
        public void tick() {
            super.tick();
            setAlpha(1.0F - age / (float) lifetime);
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partialTick) {
            Vec3 cam = camera.getPosition();
            float hx = (float) (Mth.lerp(partialTick, xo, x) - cam.x);
            float hy = (float) (Mth.lerp(partialTick, yo, y) - cam.y);
            float hz = (float) (Mth.lerp(partialTick, zo, z) - cam.z);
            Vector3f dir = new Vector3f((float) xd, (float) yd, (float) zd);
            float speed = dir.length();
            if (speed < 1e-4F) {
                super.render(buffer, camera, partialTick);
                return;
            }
            dir.div(speed);
            float length = Math.min(6.0F, speed * 5.0F);
            Vector3f tail = new Vector3f(hx, hy, hz).sub(new Vector3f(dir).mul(length));
            Vector3f toCam = new Vector3f(-hx, -hy, -hz).normalize();
            Vector3f side = new Vector3f(dir).cross(toCam);
            if (side.lengthSquared() < 1e-6F) {
                return;
            }
            side.normalize().mul(quadSize);
            float u0 = getU0();
            float u1 = getU1();
            float v0 = getV0();
            float v1 = getV1();
            int light = LightTexture.FULL_BRIGHT;
            vertex(buffer, hx + side.x, hy + side.y, hz + side.z, u1, v1, light, alpha);
            vertex(buffer, hx - side.x, hy - side.y, hz - side.z, u1, v0, light, alpha);
            vertex(buffer, tail.x - side.x * 0.3F, tail.y - side.y * 0.3F, tail.z - side.z * 0.3F, u0, v0, light, 0.0F);
            vertex(buffer, tail.x + side.x * 0.3F, tail.y + side.y * 0.3F, tail.z + side.z * 0.3F, u0, v1, light, 0.0F);
        }

        private void vertex(VertexConsumer buffer, float x, float y, float z, float u, float v, int light, float a) {
            buffer.addVertex(x, y, z).setUv(u, v).setColor(rCol, gCol, bCol, a).setLight(light);
        }

        @Override
        protected int getLightColor(float partialTick) {
            return LightTexture.FULL_BRIGHT;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }

    public record SparkProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new WarpSpark(level, x, y, z, vx, vy, vz, sprites);
        }
    }

    public record RingProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new JumpRing(level, x, y, z, vx, sprites);
        }
    }

    public record StreakProvider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new StarStreak(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
