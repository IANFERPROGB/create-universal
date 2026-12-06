package dev.createuniversal.client;

import dev.createuniversal.registry.CUBlocks;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.galaxy.Planet;
import dev.createuniversal.space.galaxy.PlanetTiles;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * Color del suelo y la roca de los planetas generados (1.1.0-alpha.4): los bloques son grises y aquí se tiñen con los
 * colores del planeta donde están ({@link PlanetTiles}); las variantes oscuras, más oscuras. Fuera de la dimensión de los
 * planetas (o en el inventario), un gris pardo.
 */
public final class PlanetBlockColors {
    private static final int FALLBACK = 0x9A8F80;

    private PlanetBlockColors() {}

    public static void registerBlocks(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> color(pos, false, 1.0F), CUBlocks.PLANET_SOIL.get());
        event.register((state, level, pos, tint) -> color(pos, false, 0.72F), CUBlocks.PLANET_SOIL_DARK.get());
        event.register((state, level, pos, tint) -> color(pos, true, 1.0F), CUBlocks.PLANET_ROCK.get());
        event.register((state, level, pos, tint) -> color(pos, true, 0.62F), CUBlocks.PLANET_ROCK_DARK.get());
    }

    public static void registerItems(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> FALLBACK, CUBlocks.PLANET_SOIL.get(), CUBlocks.PLANET_SOIL_DARK.get(), CUBlocks.PLANET_ROCK.get(),
                CUBlocks.PLANET_ROCK_DARK.get());
    }

    private static int color(BlockPos pos, boolean rock, float shade) {
        Minecraft mc = Minecraft.getInstance();
        if (pos == null || mc.level == null || mc.level.dimension() != CUDimensions.PLANETS) {
            return scale(FALLBACK, shade);
        }
        Planet planet = PlanetTiles.planetAt(true, pos.getX(), pos.getZ());
        if (planet == null) {
            return scale(FALLBACK, shade);
        }
        return scale(rock ? planet.rockColor() : planet.soilColor(), shade);
    }

    private static int scale(int rgb, float k) {
        int r = Math.min(255, Math.round((rgb >> 16 & 255) * k));
        int g = Math.min(255, Math.round((rgb >> 8 & 255) * k));
        int b = Math.min(255, Math.round((rgb & 255) * k));
        return r << 16 | g << 8 | b;
    }
}
