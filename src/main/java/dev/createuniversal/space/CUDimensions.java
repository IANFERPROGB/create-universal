package dev.createuniversal.space;

import dev.createuniversal.CreateUniversal;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class CUDimensions {
    public static final ResourceKey<Level> SPACE = ResourceKey.create(Registries.DIMENSION, CreateUniversal.id("space"));
    /** Los demás sistemas estelares, cada uno en su casilla (sección 10 del diseño, alpha.2). */
    public static final ResourceKey<Level> DEEP_SPACE = ResourceKey.create(Registries.DIMENSION, CreateUniversal.id("deep_space"));

    /** El túnel del salto interestelar (1.1.0-alpha.3.6): la nave pasa aquí unos segundos entre una estrella y otra. */
    public static final ResourceKey<Level> HYPERSPACE = ResourceKey.create(Registries.DIMENSION, CreateUniversal.id("hyperspace"));

    /** Las superficies de los planetas generados, cada uno en su baldosa (1.1.0-alpha.4, {@code PlanetTiles}). */
    public static final ResourceKey<Level> PLANETS = ResourceKey.create(Registries.DIMENSION, CreateUniversal.id("planets"));

    private CUDimensions() {}

    /** ¿Es vacío (el sistema solar, el espacio profundo o el hiperespacio)? Sin gravedad, sin aire, sin tiempo atmosférico. */
    public static boolean isSpace(ResourceKey<Level> dimension) {
        return dimension == SPACE || dimension == DEEP_SPACE || dimension == HYPERSPACE;
    }

    public static boolean isSpace(Level level) {
        return level != null && isSpace(level.dimension());
    }
}
