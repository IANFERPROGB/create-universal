package dev.createuniversal.client.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.createuniversal.space.SolarSystem;
import dev.createuniversal.space.galaxy.ClientGalaxy;
import dev.createuniversal.space.galaxy.GeneratedSystem;
import dev.createuniversal.space.galaxy.Planet;
import dev.createuniversal.space.galaxy.PlanetTiles;
import dev.createuniversal.space.surface.PlanetSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3d;

/**
 * El cielo desde la superficie de un planeta generado (1.1.0-alpha.4), como {@link SurfaceSky} desde los astros del
 * sistema solar pero con el sistema de su estrella: la estrella con su color, los otros planetas, las estrellas del fondo
 * y, si tiene aire, su atmósfera vista desde dentro. Días y noches según gira el planeta.
 */
public final class GeneratedSurfaceSky {
    private GeneratedSurfaceSky() {}

    /** Lo que hace falta para dibujar desde un punto del mapa: el planeta, su sistema, su astro y la latitud y longitud. */
    record Where(Planet planet, PlanetSurface surface, GeneratedSystem system, SolarSystem.Body body, double lat, double lon) {}

    static Where where(double x, double z) {
        Planet planet = PlanetTiles.planetAt(true, x, z);
        if (planet == null) {
            return null;
        }
        GeneratedSystem system = ClientGalaxy.systemOf(planet.star());
        SolarSystem.Body body = system != null ? system.get(GeneratedSystem.planetId(planet)) : null;
        if (body == null) {
            return null;
        }
        int tile = PlanetTiles.tileAt(x, z);
        PlanetSurface surface = PlanetTiles.surface(planet);
        return new Where(planet, surface, system, body, surface.latitude(z - PlanetTiles.centerZ(tile)),
                surface.longitude(x - PlanetTiles.centerX(tile)));
    }

    /** Cuánto de día es ahí: 0 de noche, 1 con la estrella alta. */
    static float daylight(Where w, double time) {
        Vector3d up = SolarSystem.horizonAxes(w.body(), time, w.lat(), w.lon())[1];
        Vec3 sun = w.system().position(w.system().sun(), time).subtract(w.system().position(w.body(), time)).normalize();
        double altitude = sun.x * up.x + sun.y * up.y + sun.z * up.z;
        return (float) Mth.clamp((altitude + 0.06) / 0.2, 0.0, 1.0);
    }

    /** Luz del día en ese punto del mapa de los planetas (0 a 1), o −1 si ahí no hay planeta conocido. */
    public static float daylightAt(double x, double z, double time) {
        Where w = where(x, z);
        return w == null ? -1.0F : daylight(w, time);
    }

    public static void paint(Matrix4f frustumMatrix, Matrix4f projection, Vec3 camPos, float partialTick, boolean farDepth) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || PlanetRenderer.shader() == null) {
            return;
        }
        Where w = where(camPos.x, camPos.z);
        if (w == null) {
            if (farDepth) {
                SpaceSky.paintBlack();
            }
            SpaceSky.drawBackdrop(frustumMatrix, projection, 1.0F, farDepth);
            return;
        }
        double time = SpaceClock.renderTime(partialTick);
        Vector3d[] axes = SolarSystem.horizonAxes(w.body(), time, w.lat(), w.lon());
        Vector3d e = axes[0];
        Vector3d u = axes[1];
        Vector3d s = axes[2];
        Vec3 up = new Vec3(u.x, u.y, u.z);
        Vec3 cam = w.system().position(w.body(), time).add(up.scale(w.body().radius() * 1.0002 + 0.3));
        Matrix3f toLocal = new Matrix3f((float) e.x, (float) u.x, (float) s.x, (float) e.y, (float) u.y, (float) s.y,
                (float) e.z, (float) u.z, (float) s.z);
        Matrix4f view = new Matrix4f(frustumMatrix).mul(new Matrix4f().set(toLocal));

        boolean airless = w.surface().airless();
        float day = daylight(w, time);
        float stars = airless ? 1.0F - 0.35F * day : (1.0F - day) * (float) (1.0 - w.surface().haze());
        float seconds = (float) ((level.getGameTime() + partialTick) / 20.0 % 100000.0);

        GeneratedLooks.ensure(w.system());
        PlanetRenderer.useSystem(w.system());
        try {
            PlanetRenderer.commonUniforms(seconds, farDepth);
            if (farDepth) {
                SpaceSky.paintBlack();
            }
            SpaceSky.drawBackdrop(view, projection, stars, farDepth);
            PlanetRenderer.setGroundObserver(w.body().id(), up, airless ? 0.0F : day, !airless);
            try {
                PlanetRenderer.render(view, projection, cam, time, seconds, farDepth);
                if (!airless) {
                    PlanetRenderer.drawHomeAtmosphere(view, projection, w.body(), cam, time, seconds);
                }
            } finally {
                PlanetRenderer.clearGroundObserver();
            }
        } finally {
            PlanetRenderer.useSystem(SolarSystem.SOL);
        }
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }
}
