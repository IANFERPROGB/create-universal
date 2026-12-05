package dev.createuniversal.space.galaxy;

import dev.createuniversal.space.SkySystem;
import dev.createuniversal.space.SolarSystem;
import dev.createuniversal.space.SolarSystem.Body;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Un sistema generado puesto en su casilla del espacio profundo: la estrella en el centro y sus planetas girando.
 *
 * <ul>
 *   <li>Órbitas comprimidas como las del sistema solar del mod (D73): radio = k·a<sup>0,45</sup> (a en UA), con k de
 *       hasta 60.000 bloques y la más lejana a 400.000 como mucho, dentro de la casilla de {@link StarCells#CELL_SIZE}.</li>
 *   <li>Tamaños a la escala del mod (la Tierra 1.056 bloques), sin que dos órbitas vecinas se toquen.</li>
 *   <li>Años: 100 días de Minecraft por año real, suavizado (×años<sup>0,7</sup>) para que los planetas pegados a una
 *       enana roja no den la vuelta en minutos.</li>
 * </ul>
 */
public final class GeneratedSystem implements SkySystem {
    private static final double EARTH_BLOCKS = 1056.0;
    private static final double SUN_BLOCKS = 6250.0;
    private static final double MAX_ORBIT = 400_000.0;
    private static final double EXPONENT = 0.45;
    private static final int SUN_COLOR = Galaxy.blackbody(5772.0);

    private final Star star;
    private final Vec3 center;
    private final Body sun;
    private final List<Body> bodies = new ArrayList<>();
    private final Map<String, Body> byId = new HashMap<>();
    private final Map<String, Planet> planets = new HashMap<>();
    private final double k;
    private final double shift;
    private final float[] tint;

    public GeneratedSystem(Galaxy galaxy, Star star, Vec3 cellCenter) {
        this.star = star;
        this.center = new Vec3(cellCenter.x, SolarSystem.ECLIPTIC_Y, cellCenter.z);
        Random r = new Random(star.id() * 31 + 7);
        double sunRadius = Math.max(500.0, SUN_BLOCKS * Math.sqrt(star.radius()));
        sun = new Body(starId(star), null, 0, 1, sunRadius, 20 + r.nextDouble() * 20, r.nextDouble() * 10, 0, 0, 0, 0,
                false, false, 0, 0);
        add(sun);

        List<Planet> list = galaxy.planets(star);
        double maxA = list.isEmpty() ? 1.0 : list.get(list.size() - 1).orbitAu();
        k = Math.min(60_000.0, MAX_ORBIT / Math.pow(maxA, EXPONENT));
        double first = list.isEmpty() ? 0.0 : k * Math.pow(list.get(0).orbitAu(), EXPONENT);
        shift = Math.max(0.0, sunRadius * 4.0 - first);

        double[] orbit = new double[list.size()];
        for (int i = 0; i < list.size(); i++) {
            orbit[i] = k * Math.pow(list.get(i).orbitAu(), EXPONENT) + shift;
        }
        for (int i = 0; i < list.size(); i++) {
            Planet p = list.get(i);
            double gap = Double.MAX_VALUE;
            if (i > 0) {
                gap = Math.min(gap, orbit[i] - orbit[i - 1]);
            }
            if (i + 1 < list.size()) {
                gap = Math.min(gap, orbit[i + 1] - orbit[i]);
            }
            gap = Math.min(gap, orbit[i] - sunRadius);
            double radius = Math.max(40.0, Math.min(p.radiusEarth() * EARTH_BLOCKS, gap * 0.15));
            double years = p.periodDays() / 365.25;
            double period = Math.max(0.5, 100.0 * Math.pow(years, 0.7));
            boolean giant = !p.landable();
            float ringInner = 0;
            float ringOuter = 0;
            if (p.kind() == Planet.Kind.GAS_GIANT && r.nextDouble() < 0.3) {
                ringInner = 1.25F + r.nextFloat() * 0.2F;
                ringOuter = ringInner + 0.5F + r.nextFloat() * 0.8F;
            }
            float atmoStrength = giant ? 0.3F : p.airless() ? 0.0F : (float) Math.min(0.9, 0.25 + 0.2 * Math.log10(1.0 + p.pressure() * 10.0));
            Body body = new Body(planetId(p), sun.id(), orbit[i], period, radius,
                    giant ? 0.4 + r.nextDouble() * 0.4 : 0.6 + r.nextDouble() * 3.0, r.nextDouble() * 35.0,
                    r.nextDouble() * 4.0, r.nextDouble() * Math.PI * 2.0, p.skyColor(), atmoStrength, false, false,
                    ringInner, ringOuter);
            add(body);
            planets.put(body.id(), p);
        }

        float[] c = rgb(star.color());
        float[] s = rgb(SUN_COLOR);
        tint = new float[] {c[0] / s[0], c[1] / s[1], c[2] / s[2]};
    }

    private void add(Body body) {
        bodies.add(body);
        byId.put(body.id(), body);
    }

    public static String starId(Star star) {
        return "g_" + star.key();
    }

    public static String planetId(Planet planet) {
        return "g_" + planet.star().key() + "_" + planet.index();
    }

    public Star star() {
        return star;
    }

    /** El centro de la casilla (donde está la estrella). */
    public Vec3 center() {
        return center;
    }

    /** El planeta generado de un astro de este sistema, o null (la estrella). */
    public Planet planet(Body body) {
        return planets.get(body.id());
    }

    /** Radio de la órbita más lejana (bloques): fuera de ahí empieza el espacio entre estrellas. */
    public double outerRadius() {
        double max = sun.radius() * 4.0;
        for (Body b : bodies) {
            max = Math.max(max, b.orbitRadius() + b.radius());
        }
        return max;
    }

    @Override
    public List<Body> bodies() {
        return Collections.unmodifiableList(bodies);
    }

    @Override
    public Body get(String id) {
        return byId.get(id);
    }

    @Override
    public Body sun() {
        return sun;
    }

    @Override
    public Vec3 position(Body body, double time) {
        if (body.parent() == null) {
            return center;
        }
        double angle = body.phase() + Math.PI * 2.0 * time / (body.periodDays() * 24000.0);
        double x = Math.cos(angle) * body.orbitRadius();
        double z = -Math.sin(angle) * body.orbitRadius();
        double tilt = Math.toRadians(body.orbitTiltDeg());
        double y = -z * Math.sin(tilt);
        z = z * Math.cos(tilt);
        return center.add(x, y, z);
    }

    @Override
    public float[] starTint() {
        return tint;
    }

    @Override
    public double au(double blocks) {
        double r = Math.max(1.0, blocks - shift);
        return Math.max(0.005, Math.pow(r / k, 1.0 / EXPONENT));
    }

    @Override
    public double luminosity() {
        return star.luminosity();
    }

    private static float[] rgb(int color) {
        return new float[] {Math.max(0.05F, (color >> 16 & 255) / 255.0F), Math.max(0.05F, (color >> 8 & 255) / 255.0F),
                Math.max(0.05F, (color & 255) / 255.0F)};
    }
}
