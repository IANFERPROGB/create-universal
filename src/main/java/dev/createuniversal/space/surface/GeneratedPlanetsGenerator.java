package dev.createuniversal.space.surface;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.createuniversal.CreateUniversal;
import dev.createuniversal.space.galaxy.Planet;
import dev.createuniversal.space.galaxy.PlanetTiles;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Las superficies de los planetas generados (1.1.0-alpha.4), todas en una dimensión: cada chunk mira de qué baldosa es,
 * qué planeta tiene ({@link PlanetTiles}) y lo hace como {@link PlanetChunkGenerator} hace los astros del sistema solar,
 * con el mapa del planeta centrado en su baldosa: suelo y roca teñidos (claros u oscuros), mares de agua en los océanos
 * y de lava en los mundos de lava. Una baldosa sin planeta se queda vacía.
 */
public final class GeneratedPlanetsGenerator extends ChunkGenerator {
    public static final MapCodec<GeneratedPlanetsGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource)
    ).apply(i, GeneratedPlanetsGenerator::new));

    private static final int MIN_Y = -1280;
    private static final int HEIGHT = 2816;
    private static final int SOIL_DEPTH = 4;
    private static final int CRUST = 24;

    private volatile BlockState[] palette;

    public GeneratedPlanetsGenerator(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    private BlockState[] palette() {
        BlockState[] p = palette;
        if (p == null) {
            PlanetSurface.Palette n = PlanetTiles.PALETTE;
            p = new BlockState[] {block(n.soil()), block(n.darkSoil()), block(n.rock()), block(n.darkRock())};
            palette = p;
        }
        return p;
    }

    private static BlockState block(String name) {
        Block b = BuiltInRegistries.BLOCK.get(CreateUniversal.id(name));
        if (b == Blocks.AIR) {
            CreateUniversal.LOGGER.error("Falta el bloque {} del suelo de los planetas: se usa piedra", name);
            b = Blocks.STONE;
        }
        return b.defaultBlockState();
    }

    /** Como {@code PlanetChunkGenerator.darkAt}, en coordenadas del mapa del planeta. */
    private static boolean darkAt(PlanetSurface surface, PlanetTerrain terrain, double x, double z) {
        double dk = terrain.darknessSmooth(surface.longitude(x + 0.5), surface.latitude(z + 0.5));
        if (dk < 0.2 || dk > 0.8) {
            return dk > 0.5;
        }
        double n = 0.65 * PlanetChunkGenerator.valueNoise(x / 48.0, z / 48.0, 7) + 0.35 * PlanetChunkGenerator.valueNoise(x / 11.0, z / 11.0, 13);
        return dk + (n - 0.5) * 0.45 > 0.5;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        int x0 = chunk.getPos().getMinBlockX();
        int z0 = chunk.getPos().getMinBlockZ();
        Planet planet = PlanetTiles.planetAt(false, x0 + 8, z0 + 8);
        if (planet == null) {
            return CompletableFuture.completedFuture(chunk);
        }
        int tile = PlanetTiles.tileAt(x0 + 8, z0 + 8);
        double cx = PlanetTiles.centerX(tile);
        double cz = PlanetTiles.centerZ(tile);
        PlanetSurface surface = PlanetTiles.surface(planet);
        PlanetTerrain terrain = PlanetTiles.terrain(planet);
        int minY = chunk.getMinBuildHeight();
        int maxY = chunk.getMaxBuildHeight() - 1;
        double sea = PlanetTiles.seaLevel(planet);
        int seaY = Double.isNaN(sea) ? Integer.MIN_VALUE : (int) Math.floor(sea);
        BlockState fluid = planet.kind() == Planet.Kind.LAVA ? Blocks.LAVA.defaultBlockState() : Blocks.WATER.defaultBlockState();

        int[] h = new int[18 * 18];
        int lowest = Integer.MAX_VALUE;
        for (int dz = -1; dz <= 16; dz++) {
            for (int dx = -1; dx <= 16; dx++) {
                int y = (int) Math.floor(terrain.surfaceY(x0 + dx + 0.5 - cx, z0 + dz + 0.5 - cz));
                y = Math.max(minY + 1, Math.min(maxY - 1, y));
                h[(dz + 1) * 18 + dx + 1] = y;
                lowest = Math.min(lowest, y);
            }
        }
        BlockState[] pal = palette();
        BlockState deepRock = pal[terrain.darkness(surface.longitude(x0 + 8 - cx), surface.latitude(z0 + 8 - cz)) > 0.5 ? 3 : 2];
        int crustBottom = Math.max(minY + 1, lowest - CRUST);

        LevelChunkSection[] sections = chunk.getSections();
        int fullSectionsTop = Math.floorDiv(crustBottom - minY, 16);
        for (int i = 0; i < Math.min(fullSectionsTop, sections.length); i++) {
            PalettedContainer<BlockState> states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, deepRock, PalettedContainer.Strategy.SECTION_STATES);
            sections[i] = new LevelChunkSection(states, sections[i].getBiomes());
        }
        int filledTop = minY + fullSectionsTop * 16;

        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        for (int dz = 0; dz < 16; dz++) {
            for (int dx = 0; dx < 16; dx++) {
                int top = h[(dz + 1) * 18 + dx + 1];
                boolean dark = darkAt(surface, terrain, x0 + dx - cx, z0 + dz - cz);
                // Bajo el mar el fondo es siempre de roca (no polvo seco).
                BlockState soil = top < seaY ? pal[dark ? 3 : 2] : pal[dark ? 1 : 0];
                BlockState rock = pal[dark ? 3 : 2];
                for (int y = filledTop; y <= top; y++) {
                    BlockState state = y > top - SOIL_DEPTH ? soil : rock;
                    chunk.getSection(chunk.getSectionIndex(y)).setBlockState(dx, y & 15, dz, state, false);
                }
                for (int y = Math.max(top + 1, minY); y <= Math.min(seaY, maxY); y++) {
                    chunk.getSection(chunk.getSectionIndex(y)).setBlockState(dx, y & 15, dz, fluid, false);
                }
                if (fullSectionsTop == 0) {
                    chunk.getSection(0).setBlockState(dx, minY & 15, dz, bedrock, false);
                }
            }
        }
        if (fullSectionsTop > 0) {
            for (int dz = 0; dz < 16; dz++) {
                for (int dx = 0; dx < 16; dx++) {
                    sections[0].setBlockState(dx, 0, dz, bedrock, false);
                }
            }
        }
        Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG));
        return CompletableFuture.completedFuture(chunk);
    }

    /** Altura del suelo (y) en una columna de la dimensión, o NaN si ahí no hay planeta. */
    public static double groundY(double x, double z) {
        Planet planet = PlanetTiles.planetAt(false, x, z);
        if (planet == null) {
            return Double.NaN;
        }
        int tile = PlanetTiles.tileAt(x, z);
        double y = PlanetTiles.terrain(planet).surfaceY(x - PlanetTiles.centerX(tile), z - PlanetTiles.centerZ(tile));
        double sea = PlanetTiles.seaLevel(planet);
        return Double.isNaN(sea) ? y : Math.max(y, sea);
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager, StructureManager structureManager,
                             ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public int getGenDepth() {
        return HEIGHT;
    }

    @Override
    public int getSeaLevel() {
        return MIN_Y;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        double y = groundY(x + 0.5, z + 0.5);
        return Double.isNaN(y) ? MIN_Y : (int) Math.floor(y) + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
        int top = getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, height, random) - 1;
        BlockState[] states = new BlockState[height.getHeight()];
        BlockState rock = palette()[2];
        for (int i = 0; i < states.length; i++) {
            int y = height.getMinBuildHeight() + i;
            states[i] = y > top ? Blocks.AIR.defaultBlockState() : rock;
        }
        return new NoiseColumn(height.getMinBuildHeight(), states);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        Planet planet = PlanetTiles.planetAt(false, pos.getX(), pos.getZ());
        if (planet == null) {
            info.add("Create Universal: baldosa sin planeta");
            return;
        }
        int tile = PlanetTiles.tileAt(pos.getX(), pos.getZ());
        PlanetSurface s = PlanetTiles.surface(planet);
        info.add(String.format(java.util.Locale.ROOT, "Create Universal: %s (%s), lat %.3f°, lon %.3f°", planet.displayName(), planet.kind(),
                Math.toDegrees(s.latitude(pos.getZ() - PlanetTiles.centerZ(tile))), Math.toDegrees(s.longitude(pos.getX() - PlanetTiles.centerX(tile)))));
    }
}
