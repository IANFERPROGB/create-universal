package dev.createuniversal.client.sky;

import com.mojang.blaze3d.platform.NativeImage;
import dev.createuniversal.CreateUniversal;
import dev.createuniversal.space.SolarSystem.Body;
import dev.createuniversal.space.galaxy.GeneratedSystem;
import dev.createuniversal.space.galaxy.Planet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Mapas de los planetas generados, pintados en el momento a partir de sus rasgos (no hay fotos de la NASA de ellos):
 * suelo y roca con su color mezclados con ruido, mares y continentes en los oceánicos, grietas brillantes en los de
 * lava, casquetes en los helados y franjas en los gigantes. Se hacen una vez por planeta al entrar en su sistema.
 */
public final class GeneratedLooks {
    private static final int WIDTH = 512;
    private static final int HEIGHT = 256;

    private GeneratedLooks() {}

    /** Prepara los astros del sistema que aún no tengan mapa. */
    public static void ensure(GeneratedSystem system) {
        for (Body body : system.bodies()) {
            Planet p = system.planet(body);
            if (p == null || PlanetRenderer.hasGenerated(body.id())) {
                continue;
            }
            long start = System.nanoTime();
            NativeImage img = paint(p);
            float[] dot = average(img);
            ResourceLocation id = CreateUniversal.id("generated/" + body.id());
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(img));
            boolean giant = !p.landable();
            float top = giant ? 1.025F : 1.02F + 0.07F * (float) Math.min(1.0, Math.log10(1.0 + p.pressure()));
            float density = giant ? 0.3F : (float) Math.min(1.0, p.pressure() / 2.0);
            PlanetRenderer.registerGenerated(body.id(), id, dot, giant, p.airless() && !giant ? 0 : p.skyColor(), top, density);
            CreateUniversal.LOGGER.debug("Mapa de {} pintado en {} ms", p.name(), (System.nanoTime() - start) / 1_000_000);
        }
    }

    private static NativeImage paint(Planet p) {
        NativeImage img = new NativeImage(WIDTH, HEIGHT, false);
        long seed = p.seed();
        int soil = p.soilColor();
        int rock = p.rockColor();
        for (int y = 0; y < HEIGHT; y++) {
            double lat = Math.PI * (0.5 - (y + 0.5) / HEIGHT);
            double cl = Math.cos(lat);
            for (int x = 0; x < WIDTH; x++) {
                double lon = Math.PI * 2.0 * (x + 0.5) / WIDTH;
                double px = cl * Math.cos(lon);
                double py = Math.sin(lat);
                double pz = cl * Math.sin(lon);
                int color = switch (p.kind()) {
                    case GAS_GIANT, ICE_GIANT -> giant(p, lat, px, py, pz, seed);
                    case OCEAN -> ocean(soil, rock, lat, px, py, pz, seed);
                    case LAVA -> lava(soil, rock, px, py, pz, seed);
                    case ICE -> ice(soil, rock, px, py, pz, seed);
                    default -> rocky(soil, rock, lat, p, px, py, pz, seed);
                };
                img.setPixelRGBA(x, y, abgr(color));
            }
        }
        return img;
    }

    private static int rocky(int soil, int rock, double lat, Planet p, double x, double y, double z, long seed) {
        double n = fbm(x * 3.0, y * 3.0, z * 3.0, 5, seed);
        double fine = fbm(x * 18.0, y * 18.0, z * 18.0, 3, seed + 7);
        double t = smooth(0.38, 0.62, n);
        int c = mix(soil, rock, t);
        c = shade(c, 0.85 + 0.3 * fine);
        // Escarcha en los polos si hace frío pero hay algo de aire.
        if (p.hazards().contains(Planet.Hazard.COLD) && !p.airless() && Math.abs(lat) > 1.2 - 0.2 * n) {
            c = mix(c, 0xEEF2F5, 0.8);
        }
        return c;
    }

    private static int ocean(int soil, int rock, double lat, double x, double y, double z, long seed) {
        double n = fbm(x * 2.2, y * 2.2, z * 2.2, 6, seed);
        double fine = fbm(x * 14.0, y * 14.0, z * 14.0, 3, seed + 3);
        int c;
        if (n < 0.52) {
            double depth = smooth(0.25, 0.52, n);
            c = mix(0x0B2346, 0x1F5E8C, depth);
        } else {
            double high = smooth(0.52, 0.8, n);
            c = shade(mix(soil, rock, high), 0.85 + 0.3 * fine);
        }
        if (Math.abs(lat) > 1.25 + 0.15 * (fine - 0.5)) {
            c = 0xF2F6FA;
        }
        return c;
    }

    private static int lava(int soil, int rock, double x, double y, double z, long seed) {
        double n = fbm(x * 4.0, y * 4.0, z * 4.0, 5, seed);
        double cracks = 1.0 - Math.abs(fbm(x * 9.0, y * 9.0, z * 9.0, 4, seed + 11) * 2.0 - 1.0);
        int c = mix(rock, soil, smooth(0.4, 0.7, n));
        double glow = smooth(0.82, 0.97, cracks);
        return mix(c, 0xFF6A14, glow * 0.9);
    }

    private static int ice(int soil, int rock, double x, double y, double z, long seed) {
        double n = fbm(x * 3.0, y * 3.0, z * 3.0, 5, seed);
        double streak = 1.0 - Math.abs(fbm(x * 7.0, y * 2.0, z * 7.0, 4, seed + 5) * 2.0 - 1.0);
        int c = mix(soil, rock, smooth(0.45, 0.75, n));
        return mix(c, shade(rock, 0.7), smooth(0.85, 0.98, streak) * 0.6);
    }

    private static int giant(Planet p, double lat, double x, double y, double z, long seed) {
        int base = p.soilColor();
        double warp = fbm(x * 4.0, y * 4.0, z * 4.0, 4, seed) - 0.5;
        double bands = Math.sin((lat + warp * 0.12) * (p.kind() == Planet.Kind.GAS_GIANT ? 14.0 : 6.0) + seed % 7);
        double amount = p.kind() == Planet.Kind.GAS_GIANT ? 0.22 : 0.08;
        int c = shade(base, 1.0 + bands * amount);
        double spots = fbm(x * 10.0, y * 3.0, z * 10.0, 3, seed + 9);
        return shade(c, 0.92 + 0.16 * spots);
    }

    // ---------------------------------------------------------------- ruido y color

    private static double fbm(double x, double y, double z, int octaves, long seed) {
        double sum = 0.0;
        double amp = 0.5;
        double norm = 0.0;
        for (int o = 0; o < octaves; o++) {
            sum += amp * noise(x, y, z, seed + o * 1013L);
            norm += amp;
            amp *= 0.5;
            x *= 2.03;
            y *= 2.03;
            z *= 2.03;
        }
        return sum / norm;
    }

    private static double noise(double x, double y, double z, long seed) {
        long xi = (long) Math.floor(x);
        long yi = (long) Math.floor(y);
        long zi = (long) Math.floor(z);
        double fx = fade(x - xi);
        double fy = fade(y - yi);
        double fz = fade(z - zi);
        double c000 = hash(xi, yi, zi, seed);
        double c100 = hash(xi + 1, yi, zi, seed);
        double c010 = hash(xi, yi + 1, zi, seed);
        double c110 = hash(xi + 1, yi + 1, zi, seed);
        double c001 = hash(xi, yi, zi + 1, seed);
        double c101 = hash(xi + 1, yi, zi + 1, seed);
        double c011 = hash(xi, yi + 1, zi + 1, seed);
        double c111 = hash(xi + 1, yi + 1, zi + 1, seed);
        double a = lerp(lerp(c000, c100, fx), lerp(c010, c110, fx), fy);
        double b = lerp(lerp(c001, c101, fx), lerp(c011, c111, fx), fy);
        return lerp(a, b, fz);
    }

    private static double fade(double t) {
        return t * t * (3.0 - 2.0 * t);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double hash(long x, long y, long z, long seed) {
        long h = seed ^ x * 0x632BE59BD9B4E019L ^ y * 0x85157AF5L ^ z * 0x1B873593L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 32;
        return (h >>> 11) * 0x1.0p-53;
    }

    private static double smooth(double e0, double e1, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - e0) / (e1 - e0)));
        return t * t * (3.0 - 2.0 * t);
    }

    private static int mix(int a, int b, double t) {
        int r = (int) lerp(a >> 16 & 255, b >> 16 & 255, t);
        int g = (int) lerp(a >> 8 & 255, b >> 8 & 255, t);
        int bl = (int) lerp(a & 255, b & 255, t);
        return r << 16 | g << 8 | bl;
    }

    private static int shade(int c, double k) {
        int r = (int) Math.max(0, Math.min(255, (c >> 16 & 255) * k));
        int g = (int) Math.max(0, Math.min(255, (c >> 8 & 255) * k));
        int b = (int) Math.max(0, Math.min(255, (c & 255) * k));
        return r << 16 | g << 8 | b;
    }

    private static int abgr(int rgb) {
        return 0xFF000000 | (rgb & 255) << 16 | (rgb & 0xFF00) | (rgb >> 16 & 255);
    }

    /** Color medio, a pleno brillo (el brillo del punto de luz lo pone su tamaño), como los mapas de la NASA. */
    private static float[] average(NativeImage img) {
        double r = 0;
        double g = 0;
        double b = 0;
        int n = 0;
        for (int y = 0; y < img.getHeight(); y += 4) {
            for (int x = 0; x < img.getWidth(); x += 4) {
                int abgr = img.getPixelRGBA(x, y);
                r += abgr & 255;
                g += abgr >> 8 & 255;
                b += abgr >> 16 & 255;
                n++;
            }
        }
        float[] c = {(float) (r / n / 255.0), (float) (g / n / 255.0), (float) (b / n / 255.0)};
        float max = Math.max(c[0], Math.max(c[1], c[2]));
        if (max > 0.0F) {
            for (int i = 0; i < 3; i++) {
                c[i] /= max;
            }
        }
        return c;
    }
}
