package dev.createuniversal.space.galaxy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * La galaxia generada alrededor del Sol (F2, F4): no se acaba, se calcula por sectores cúbicos de {@link #SECTOR_LY} años
 * luz según la semilla del mundo, con la densidad de estrellas de la vecindad solar (unas 3,5 por cada 1.000 años luz
 * cúbicos: unas 1.800 a menos de 50 años luz). Nada se guarda: el mismo id da siempre la misma estrella y los mismos
 * planetas, en el servidor y en el cliente.
 *
 * <p>El Sol no está en la lista (es el sistema solar del mod, en el centro). Alrededor de él, hasta {@link #RESERVED_LY},
 * no se generan estrellas: ahí irán los sistemas reales (Alfa Centauri, F3).
 */
public final class Galaxy {
    public static final double SECTOR_LY = 10.0;
    /** Sistemas por año luz cúbico. */
    private static final double DENSITY = 0.0035;
    public static final double RESERVED_LY = 4.5;
    private static final int SECTOR_BITS = 17;
    private static final int SECTOR_OFFSET = 1 << (SECTOR_BITS - 1);
    private static final long SECTOR_MASK = (1L << SECTOR_BITS) - 1;

    private static final Map<Long, Galaxy> CACHE = new LinkedHashMap<>();

    private final long seed;
    private final Map<Long, List<Star>> sectors = Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, List<Star>> eldest) {
            return size() > 4096;
        }
    });
    private final Map<Long, List<Planet>> systems = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, List<Planet>> eldest) {
            return size() > 512;
        }
    });

    private Galaxy(long seed) {
        this.seed = seed;
    }

    /** La galaxia de un mundo (semilla del mundo). */
    public static synchronized Galaxy of(long worldSeed) {
        return CACHE.computeIfAbsent(worldSeed, Galaxy::new);
    }

    public long seed() {
        return seed;
    }

    // ---------------------------------------------------------------- ids

    private static long sectorKey(int sx, int sy, int sz) {
        return ((sx + SECTOR_OFFSET) & SECTOR_MASK) << (2 * SECTOR_BITS)
                | ((sy + SECTOR_OFFSET) & SECTOR_MASK) << SECTOR_BITS
                | ((sz + SECTOR_OFFSET) & SECTOR_MASK);
    }

    /** id = sector (51 bits) y número dentro del sector (8 bits). */
    private static long starId(long sector, int index) {
        return sector << 8 | index;
    }

    public static String key(long id) {
        return "s" + Long.toString(id, 36);
    }

    /** El id de una clave, o −1 si no es válida. */
    public static long parseKey(String key) {
        if (key == null || key.length() < 2 || key.charAt(0) != 's') {
            return -1;
        }
        try {
            return Long.parseLong(key.substring(1), 36);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ---------------------------------------------------------------- estrellas

    /** La estrella con ese id, o null si no existe. */
    public Star star(long id) {
        if (id < 0) {
            return null;
        }
        long sector = id >>> 8;
        int index = (int) (id & 0xFF);
        int sx = (int) ((sector >>> (2 * SECTOR_BITS)) & SECTOR_MASK) - SECTOR_OFFSET;
        int sy = (int) ((sector >>> SECTOR_BITS) & SECTOR_MASK) - SECTOR_OFFSET;
        int sz = (int) (sector & SECTOR_MASK) - SECTOR_OFFSET;
        for (Star s : sector(sx, sy, sz)) {
            if ((s.id() & 0xFF) == index) {
                return s;
            }
        }
        return null;
    }

    public Star star(String key) {
        return star(parseKey(key));
    }

    /** Estrellas a menos de {@code radiusLy} del punto (años luz), de la más cercana a la más lejana. */
    public List<Star> starsNear(double x, double y, double z, double radiusLy) {
        List<Star> out = new ArrayList<>();
        int x0 = (int) Math.floor((x - radiusLy) / SECTOR_LY);
        int x1 = (int) Math.floor((x + radiusLy) / SECTOR_LY);
        int y0 = (int) Math.floor((y - radiusLy) / SECTOR_LY);
        int y1 = (int) Math.floor((y + radiusLy) / SECTOR_LY);
        int z0 = (int) Math.floor((z - radiusLy) / SECTOR_LY);
        int z1 = (int) Math.floor((z + radiusLy) / SECTOR_LY);
        double r2 = radiusLy * radiusLy;
        for (int sx = x0; sx <= x1; sx++) {
            for (int sy = y0; sy <= y1; sy++) {
                for (int sz = z0; sz <= z1; sz++) {
                    for (Star s : sector(sx, sy, sz)) {
                        double dx = s.x() - x;
                        double dy = s.y() - y;
                        double dz = s.z() - z;
                        if (dx * dx + dy * dy + dz * dz <= r2) {
                            out.add(s);
                        }
                    }
                }
            }
        }
        out.sort(Comparator.comparingDouble(s -> {
            double dx = s.x() - x;
            double dy = s.y() - y;
            double dz = s.z() - z;
            return dx * dx + dy * dy + dz * dz;
        }));
        return out;
    }

    private List<Star> sector(int sx, int sy, int sz) {
        long key = sectorKey(sx, sy, sz);
        List<Star> cached = sectors.get(key);
        if (cached != null) {
            return cached;
        }
        List<Star> stars = generateSector(sx, sy, sz, key);
        sectors.put(key, stars);
        return stars;
    }

    private List<Star> generateSector(int sx, int sy, int sz, long key) {
        Random r = new Random(mix(seed, key, 0x5EC7));
        int count = poisson(r, DENSITY * SECTOR_LY * SECTOR_LY * SECTOR_LY);
        List<Star> stars = new ArrayList<>(count);
        for (int i = 0; i < count && i < 256; i++) {
            double x = (sx + r.nextDouble()) * SECTOR_LY;
            double y = (sy + r.nextDouble()) * SECTOR_LY;
            double z = (sz + r.nextDouble()) * SECTOR_LY;
            // Cada estrella con su propio azar, para que añadir rasgos nuevos no cambie la posición de las demás.
            Random sr = new Random(mix(seed, key, i + 1));
            if (x * x + y * y + z * z < RESERVED_LY * RESERVED_LY) {
                continue;
            }
            stars.add(makeStar(starId(key, i), x, y, z, sr));
        }
        return Collections.unmodifiableList(stars);
    }

    private static Star makeStar(long id, double x, double y, double z, Random r) {
        StarType type = StarType.pick(r.nextDouble());
        // Dentro de su clase: 0 la más caliente y grande, 9 la más fría y pequeña.
        double f = r.nextDouble();
        int subclass = Math.min(9, (int) (f * 10.0));
        double temperature = lerp(type.maxTemp, type.minTemp, f);
        double mass = lerp(type.maxMass, type.minMass, f);
        double radius = lerp(type.maxRadius, type.minRadius, f);
        double luminosity = radius * radius * Math.pow(temperature / 5772.0, 4.0);
        String name = Names.star(type, r);
        String proper = (type == StarType.O || type == StarType.B || type == StarType.A) && r.nextBoolean()
                ? Names.proper(r) : null;
        return new Star(id, name, proper, type, subclass, x, y, z, temperature, mass, radius, luminosity,
                blackbody(temperature));
    }

    // ---------------------------------------------------------------- planetas

    /** Los planetas de la estrella, del más cercano al más lejano. */
    public List<Planet> planets(Star star) {
        List<Planet> cached = systems.get(star.id());
        if (cached != null) {
            return cached;
        }
        List<Planet> planets = generatePlanets(star);
        systems.put(star.id(), planets);
        return planets;
    }

    /** El planeta de una clave ("s1x9k2a.3"), o null. */
    public Planet planet(String key) {
        int dot = key == null ? -1 : key.indexOf('.');
        if (dot < 0) {
            return null;
        }
        Star star = star(key.substring(0, dot));
        if (star == null) {
            return null;
        }
        try {
            int index = Integer.parseInt(key.substring(dot + 1));
            List<Planet> planets = planets(star);
            return index >= 0 && index < planets.size() ? planets.get(index) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<Planet> generatePlanets(Star star) {
        Random r = new Random(mix(seed, star.id(), 0x91A7));
        if (r.nextDouble() < 0.2) {
            return List.of();
        }
        int count = Math.max(1, Math.min(9, poisson(r, star.type().planets)));
        double snow = star.snowLine();
        // La primera órbita, cerca de la estrella (más lejos en las grandes); las siguientes, cada vez más separadas.
        double a = Math.max(0.01, (0.02 + r.nextDouble() * 0.35) * Math.sqrt(Math.max(0.05, star.luminosity())) * 1.5);
        if (star.type().dwarf()) {
            a = 0.005 + r.nextDouble() * 0.02;
        }
        List<Planet> planets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            planets.add(makePlanet(star, i, a, snow, new Random(mix(seed, star.id(), 100 + i))));
            a *= 1.4 + r.nextDouble() * 0.8;
        }
        return Collections.unmodifiableList(planets);
    }

    private static Planet makePlanet(Star star, int index, double a, double snow, Random r) {
        double period = 365.25 * Math.sqrt(a * a * a / star.mass());
        boolean beyondSnow = a > snow;
        double u = r.nextDouble();
        Planet.Kind giant = null;
        double radius;
        if (!beyondSnow && a < 0.1 && u < 0.04 && !star.type().dwarf()) {
            giant = Planet.Kind.GAS_GIANT; // un "Júpiter caliente"
            radius = 9.0 + r.nextDouble() * 7.0;
        } else if (beyondSnow && u < 0.4) {
            giant = Planet.Kind.GAS_GIANT;
            radius = 8.0 + r.nextDouble() * 5.0;
        } else if (beyondSnow && u < 0.65) {
            giant = Planet.Kind.ICE_GIANT;
            radius = 3.3 + r.nextDouble() * 1.4;
        } else {
            // Rocosos: la mayoría entre Mercurio y la Tierra, algunos "supertierras".
            radius = r.nextDouble() < 0.8 ? 0.3 + r.nextDouble() * 0.9 : 1.2 + r.nextDouble() * 0.6;
        }
        // Relación masa–radio medida en exoplanetas (Chen y Kipping 2017): rocosos hasta ~1,23 radios, después ya no.
        double rocky = radius <= 1.23 ? Math.pow(radius, 3.58) : 2.1 * Math.pow(radius / 1.23, 1.7);
        double mass = giant == null ? rocky : giant == Planet.Kind.GAS_GIANT
                ? 95.0 + r.nextDouble() * 400.0 : 14.0 + r.nextDouble() * 4.0;
        double gravity = mass / (radius * radius);
        // Temperatura de equilibrio con albedo 0,3 (la Tierra: 255 K) y el calor que guarda el aire.
        double equilibrium = 278.6 * Math.pow(star.luminosity(), 0.25) / Math.sqrt(a) * Math.pow(0.7, 0.25);

        String name = Names.planet(star.name(), index);
        long seed = r.nextLong();
        if (giant != null) {
            Planet.Atmosphere atm = Planet.Atmosphere.HYDROGEN;
            int color = giant == Planet.Kind.GAS_GIANT ? hsl(20 + r.nextDouble() * 30, 0.35, 0.6)
                    : hsl(180 + r.nextDouble() * 40, 0.45, 0.6);
            return new Planet(star, index, name, null, a, period, radius, mass, gravity, giant, atm, 1000.0, equilibrium,
                    Set.of(), color, color, color, 0.0, seed);
        }

        // ¿Conserva el aire? Poca gravedad o muy cerca de una enana roja (sus llamaradas lo arrancan): no.
        boolean flareStripped = star.type() == StarType.M && a < 0.08 && r.nextDouble() < 0.6;
        double keep = gravity < 0.2 ? 0.0 : gravity < 0.45 ? 0.35 : 0.9;
        if (flareStripped || equilibrium > 1000.0) {
            keep *= 0.2;
        }
        Planet.Atmosphere atm = Planet.Atmosphere.NONE;
        double pressure = 0.0;
        double greenhouse = 0.0;
        if (r.nextDouble() < keep) {
            double thickness = r.nextDouble();
            if (thickness < 0.35) {
                pressure = 0.005 + r.nextDouble() * 0.1;
                greenhouse = 2.0 + r.nextDouble() * 6.0;
            } else if (thickness < 0.85 || gravity < 0.6) {
                pressure = 0.3 + r.nextDouble() * 2.2;
                greenhouse = 10.0 + r.nextDouble() * 35.0;
            } else {
                pressure = 5.0 + r.nextDouble() * 90.0;
                greenhouse = 120.0 + pressure * (2.0 + r.nextDouble() * 3.0);
            }
            double surfaceGuess = equilibrium + greenhouse;
            if (pressure >= 5.0 && surfaceGuess > 400.0) {
                atm = r.nextDouble() < 0.6 ? Planet.Atmosphere.SULFURIC : Planet.Atmosphere.CARBON_DIOXIDE;
            } else if (surfaceGuess < 150.0) {
                atm = Planet.Atmosphere.NITROGEN_METHANE;
            } else if (pressure >= 0.3 && pressure < 3.0 && surfaceGuess > 250.0 && surfaceGuess < 320.0
                    && star.type() != StarType.O && star.type() != StarType.B && !star.type().dwarf()) {
                // Mundos con vida: pocos, en la zona templada.
                double life = r.nextDouble();
                atm = life < 0.3 ? Planet.Atmosphere.BREATHABLE : life < 0.55 ? Planet.Atmosphere.NITROGEN
                        : Planet.Atmosphere.CARBON_DIOXIDE;
            } else {
                atm = r.nextDouble() < 0.7 ? Planet.Atmosphere.CARBON_DIOXIDE : Planet.Atmosphere.NITROGEN;
            }
        }
        double temperature = equilibrium + greenhouse;

        // Calor de marea: muy cerca de una estrella pequeña, el planeta se estira y se calienta por dentro.
        boolean tidal = a < 0.05 && star.mass() < 0.6 && r.nextDouble() < 0.5;
        Planet.Kind kind;
        if (temperature > 900.0) {
            kind = Planet.Kind.LAVA;
        } else if (pressure >= 5.0 && temperature > 400.0) {
            kind = Planet.Kind.SCORCHED;
        } else if (tidal || (temperature > 350.0 && r.nextDouble() < 0.35)) {
            kind = Planet.Kind.VOLCANIC;
        } else if (temperature < 200.0) {
            kind = Planet.Kind.ICE;
        } else if (pressure >= 0.3 && temperature > 273.0 && temperature < 340.0 && r.nextDouble() < 0.55) {
            kind = Planet.Kind.OCEAN;
        } else if (pressure > 0.0 && temperature > 230.0) {
            kind = r.nextDouble() < 0.7 ? Planet.Kind.DESERT : Planet.Kind.ROCKY;
        } else {
            kind = r.nextDouble() < 0.75 ? Planet.Kind.ROCKY : Planet.Kind.DESERT;
        }
        if (atm.breathable && kind != Planet.Kind.OCEAN && kind != Planet.Kind.DESERT && kind != Planet.Kind.ROCKY) {
            atm = Planet.Atmosphere.NITROGEN;
        }

        Set<Planet.Hazard> hazards = EnumSet.noneOf(Planet.Hazard.class);
        if (temperature < 220.0) {
            hazards.add(Planet.Hazard.COLD);
        }
        if (temperature > 330.0) {
            hazards.add(Planet.Hazard.HEAT);
        }
        boolean harshStar = star.type() == StarType.O || star.type() == StarType.B || star.type() == StarType.A
                || (star.type() == StarType.M && a < 0.1) || star.type().dwarf();
        if (pressure < 0.3 && (harshStar || r.nextDouble() < 0.3)) {
            hazards.add(Planet.Hazard.RADIATION);
        }
        if (atm == Planet.Atmosphere.SULFURIC || pressure > 20.0) {
            hazards.add(Planet.Hazard.CORROSIVE);
        }

        int[] colors = colors(kind, atm, r);
        String proper = atm.breathable || kind == Planet.Kind.OCEAN || r.nextDouble() < 0.12 ? Names.proper(r) : null;
        // Mapa de la superficie: 100 a 400 km de radio según su tamaño real (D: más pequeños que los reales).
        double surfaceRadius = 100_000.0 + Math.min(1.0, Math.max(0.0, (radius - 0.3) / 1.5)) * 300_000.0;
        return new Planet(star, index, name, proper, a, period, radius, mass, gravity, kind, atm, pressure, temperature,
                Collections.unmodifiableSet(hazards), colors[0], colors[1], colors[2], Math.round(surfaceRadius), seed);
    }

    /** Suelo, roca y cielo: al azar pero según el tipo de mundo (helado tira a azules y blancos, volcánico a rojos y negros). */
    private static int[] colors(Planet.Kind kind, Planet.Atmosphere atm, Random r) {
        double h;
        int soil;
        int rock;
        switch (kind) {
            case ICE -> {
                h = 185 + r.nextDouble() * 50;
                soil = hsl(h, 0.1 + r.nextDouble() * 0.25, 0.78 + r.nextDouble() * 0.15);
                rock = hsl(h + 10, 0.15 + r.nextDouble() * 0.2, 0.55 + r.nextDouble() * 0.15);
            }
            case VOLCANIC -> {
                h = r.nextDouble() * 25;
                soil = hsl(h, 0.35 + r.nextDouble() * 0.3, 0.25 + r.nextDouble() * 0.15);
                rock = hsl(h, 0.1 + r.nextDouble() * 0.1, 0.1 + r.nextDouble() * 0.1);
            }
            case LAVA -> {
                h = r.nextDouble() * 15;
                soil = hsl(h, 0.5, 0.12 + r.nextDouble() * 0.08);
                rock = hsl(h, 0.2, 0.06 + r.nextDouble() * 0.06);
            }
            case DESERT -> {
                h = 15 + r.nextDouble() * 35;
                soil = hsl(h, 0.4 + r.nextDouble() * 0.3, 0.45 + r.nextDouble() * 0.2);
                rock = hsl(h - 5, 0.3 + r.nextDouble() * 0.2, 0.3 + r.nextDouble() * 0.15);
            }
            case SCORCHED -> {
                h = 15 + r.nextDouble() * 30;
                soil = hsl(h, 0.3 + r.nextDouble() * 0.2, 0.35 + r.nextDouble() * 0.15);
                rock = hsl(h, 0.2, 0.22 + r.nextDouble() * 0.1);
            }
            case OCEAN -> {
                // Orillas con "vegetación": verdes y azulados casi siempre, a veces rojizos o morados.
                h = r.nextDouble() < 0.75 ? 80 + r.nextDouble() * 90 : 280 + r.nextDouble() * 70;
                soil = hsl(h, 0.35 + r.nextDouble() * 0.3, 0.35 + r.nextDouble() * 0.15);
                rock = hsl(r.nextDouble() * 360, 0.05 + r.nextDouble() * 0.1, 0.4 + r.nextDouble() * 0.15);
            }
            default -> {
                // Roca gris o parda; de vez en cuando un tono raro.
                h = r.nextDouble() * 360;
                double sat = r.nextDouble() < 0.12 ? 0.3 + r.nextDouble() * 0.25 : 0.03 + r.nextDouble() * 0.15;
                soil = hsl(h, sat, 0.45 + r.nextDouble() * 0.2);
                rock = hsl(h, sat * 0.8, 0.3 + r.nextDouble() * 0.15);
            }
        }
        int sky = switch (atm) {
            case NONE -> 0;
            case BREATHABLE, NITROGEN -> hsl(200 + r.nextDouble() * 25, 0.55, 0.65);
            case CARBON_DIOXIDE -> hsl(20 + r.nextDouble() * 20, 0.4, 0.6);
            case SULFURIC -> hsl(45 + r.nextDouble() * 10, 0.55, 0.55);
            case NITROGEN_METHANE -> hsl(28 + r.nextDouble() * 12, 0.6, 0.45);
            case HYDROGEN -> hsl(190, 0.4, 0.6);
        };
        return new int[] {soil, rock, sky};
    }

    // ---------------------------------------------------------------- utilidades

    private static long mix(long a, long b, long c) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return h;
    }

    private static int poisson(Random r, double mean) {
        double l = Math.exp(-mean);
        int k = 0;
        double p = 1.0;
        do {
            k++;
            p *= r.nextDouble();
        } while (p > l);
        return k - 1;
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** Color de un cuerpo negro a esa temperatura (aproximación de Tanner Helland). */
    public static int blackbody(double kelvin) {
        double t = kelvin / 100.0;
        double red;
        double green;
        double blue;
        if (t <= 66) {
            red = 255;
            green = 99.4708025861 * Math.log(t) - 161.1195681661;
            blue = t <= 19 ? 0 : 138.5177312231 * Math.log(t - 10) - 305.0447927307;
        } else {
            red = 329.698727446 * Math.pow(t - 60, -0.1332047592);
            green = 288.1221695283 * Math.pow(t - 60, -0.0755148492);
            blue = 255;
        }
        return rgb(red, green, blue);
    }

    /** Matiz en grados, saturación y luz de 0 a 1. */
    static int hsl(double hue, double sat, double light) {
        double h = ((hue % 360) + 360) % 360 / 360.0;
        double q = light < 0.5 ? light * (1 + sat) : light + sat - light * sat;
        double p = 2 * light - q;
        return rgb(255 * channel(p, q, h + 1.0 / 3), 255 * channel(p, q, h), 255 * channel(p, q, h - 1.0 / 3));
    }

    private static double channel(double p, double q, double t) {
        if (t < 0) {
            t += 1;
        }
        if (t > 1) {
            t -= 1;
        }
        if (t < 1.0 / 6) {
            return p + (q - p) * 6 * t;
        }
        if (t < 0.5) {
            return q;
        }
        if (t < 2.0 / 3) {
            return p + (q - p) * (2.0 / 3 - t) * 6;
        }
        return p;
    }

    private static int rgb(double r, double g, double b) {
        int ri = (int) Math.max(0, Math.min(255, Math.round(r)));
        int gi = (int) Math.max(0, Math.min(255, Math.round(g)));
        int bi = (int) Math.max(0, Math.min(255, Math.round(b)));
        return ri << 16 | gi << 8 | bi;
    }
}
