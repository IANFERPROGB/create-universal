package dev.createuniversal.space.galaxy;

import java.util.HashMap;
import java.util.Map;

/**
 * Lo que el cliente sabe de la galaxia: la semilla del mundo (para generar igual que el servidor) y qué estrella ocupa
 * cada casilla del espacio profundo. Llega con {@code GalaxySyncPayload}.
 */
public final class ClientGalaxy {
    private static long seed;
    private static boolean known;
    private static final Map<Integer, Long> STARS = new HashMap<>();

    private ClientGalaxy() {}

    public static synchronized void receive(long worldSeed, long[] ids, int[] cells) {
        seed = worldSeed;
        known = true;
        STARS.clear();
        for (int i = 0; i < Math.min(ids.length, cells.length); i++) {
            STARS.put(cells[i], ids[i]);
        }
    }

    public static synchronized void clear() {
        known = false;
        STARS.clear();
    }

    /** La galaxia del mundo donde se juega, o null si aún no ha llegado. */
    public static synchronized Galaxy galaxy() {
        return known ? Galaxy.of(seed) : null;
    }

    /** El sistema de una estrella si ya tiene casilla (1.1.0-alpha.4: el cielo desde sus planetas), o null. */
    public static synchronized GeneratedSystem systemOf(Star star) {
        if (!known) {
            return null;
        }
        for (Map.Entry<Integer, Long> e : STARS.entrySet()) {
            if (e.getValue() == star.id()) {
                return SystemCache.client(Galaxy.of(seed), star, e.getKey());
            }
        }
        return null;
    }

    /** El sistema de la casilla de ese punto del espacio profundo, o null. */
    public static synchronized GeneratedSystem systemAt(double x, double z) {
        if (!known) {
            return null;
        }
        int cell = StarCells.cellAt(x, z);
        Long id = STARS.get(cell);
        if (id == null) {
            return null;
        }
        Galaxy galaxy = Galaxy.of(seed);
        Star star = galaxy.star(id);
        return star == null ? null : SystemCache.client(galaxy, star, cell);
    }
}
