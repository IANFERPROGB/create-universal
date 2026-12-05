package dev.createuniversal.space;

import dev.createuniversal.CreateUniversal;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class CUDimensions {
    public static final ResourceKey<Level> SPACE = ResourceKey.create(Registries.DIMENSION, CreateUniversal.id("space"));
    /** Los demás sistemas estelares, cada uno en su casilla (sección 10 del diseño, alpha.2). */
    public static final ResourceKey<Level> DEEP_SPACE = ResourceKey.create(Registries.DIMENSION, CreateUniversal.id("deep_space"));

    private CUDimensions() {}

    /** ¿Es vacío (el sistema solar o el espacio profundo)? Sin gravedad, sin aire, sin tiempo atmosférico. */
    public static boolean isSpace(ResourceKey<Level> dimension) {
        return dimension == SPACE || dimension == DEEP_SPACE;
    }

    public static boolean isSpace(Level level) {
        return level != null && isSpace(level.dimension());
    }
}
