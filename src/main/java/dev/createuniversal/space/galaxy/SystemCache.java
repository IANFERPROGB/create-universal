package dev.createuniversal.space.galaxy;

import java.util.LinkedHashMap;
import java.util.Map;

/** Los sistemas generados ya montados (servidor y cliente por separado, son pocos). */
final class SystemCache {
    private static final Map<Long, GeneratedSystem> SERVER = cache();
    private static final Map<Long, GeneratedSystem> CLIENT = cache();

    private SystemCache() {}

    private static Map<Long, GeneratedSystem> cache() {
        return new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, GeneratedSystem> eldest) {
                return size() > 32;
            }
        };
    }

    static synchronized GeneratedSystem get(Galaxy galaxy, Star star, int cell) {
        return lookup(SERVER, galaxy, star, cell);
    }

    static synchronized GeneratedSystem client(Galaxy galaxy, Star star, int cell) {
        return lookup(CLIENT, galaxy, star, cell);
    }

    private static GeneratedSystem lookup(Map<Long, GeneratedSystem> map, Galaxy galaxy, Star star, int cell) {
        long key = star.id() * 4099L + cell;
        GeneratedSystem system = map.get(key);
        if (system == null || system.star().id() != star.id()) {
            system = new GeneratedSystem(galaxy, star, StarCells.center(cell));
            map.put(key, system);
        }
        return system;
    }
}
