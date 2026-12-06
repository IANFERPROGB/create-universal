package dev.createuniversal.space.galaxy;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.network.PlanetTilesPayload;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.surface.PlanetSurface;
import dev.createuniversal.space.surface.PlanetTerrain;
import dev.createuniversal.space.surface.ProceduralRelief;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Las superficies de los planetas generados (1.1.0-alpha.4, D99): todas en la dimensión {@link CUDimensions#PLANETS}, cada
 * planeta en su baldosa, asignada la primera vez que alguien baja a él y guardada con el mundo.
 *
 * <ul>
 *   <li>Baldosas de {@link #TILE_W} × {@link #TILE_H} bloques (el mapa más grande, de 400 km de radio, mide 2,51 × 1,26
 *       millones), {@link #COLS} × {@link #ROWS} = 45, todo dentro de ±6,8 millones de bloques, a la escala de los mapas
 *       de la Luna y Marte (1.1.0-alpha.5; antes 351 hasta ±19 millones, sin probar si la física aguanta tan lejos).</li>
 *   <li>Cada planeta es un {@link PlanetSurface} hecho a partir de sus datos (radio del mapa, gravedad, aire, color del
 *       cielo) y un {@link PlanetTerrain} con el relieve del estilo de su tipo; el mapa va centrado en su baldosa.</li>
 *   <li>Qué planeta hay en cada baldosa lo necesitan el generador de chunks (en sus propios hilos) y el cliente (colores
 *       del suelo y cielo): se guarda aparte en mapas compartidos, uno de cada lado.</li>
 * </ul>
 */
public final class PlanetTiles extends SavedData {
    private static final String NAME = CreateUniversal.MOD_ID + "_planet_tiles";
    public static final double TILE_W = 2_700_000.0;
    public static final double TILE_H = 1_400_000.0;
    public static final int COLS = 5;
    public static final int ROWS = 9;
    /** Nombres de los bloques teñidos del suelo de los planetas generados. */
    public static final PlanetSurface.Palette PALETTE = new PlanetSurface.Palette("planet_soil", "planet_soil_dark", "planet_rock",
            "planet_rock_dark");

    private final Map<String, Integer> byPlanet = new HashMap<>();
    private int next;

    /** Baldosa → clave del planeta, para el generador de chunks (servidor). */
    private static volatile Map<Integer, String> serverView = Map.of();
    /** Lo mismo en el cliente, recibido del servidor. */
    private static volatile Map<Integer, String> clientView = Map.of();
    private static volatile Galaxy serverGalaxy;
    private static final Map<String, PlanetSurface> SURFACES = new ConcurrentHashMap<>();

    private PlanetTiles() {}

    private static PlanetTiles get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(PlanetTiles::new, PlanetTiles::load, null), NAME);
    }

    // ---------------------------------------------------------------- baldosas

    /** La baldosa de un punto de la dimensión de los planetas, o −1 fuera de todas. */
    public static int tileAt(double x, double z) {
        int col = (int) Math.floor(x / TILE_W + COLS * 0.5);
        int row = (int) Math.floor(z / TILE_H + ROWS * 0.5);
        if (col < 0 || col >= COLS || row < 0 || row >= ROWS) {
            return -1;
        }
        return row * COLS + col;
    }

    public static double centerX(int tile) {
        return ((tile % COLS) - COLS * 0.5 + 0.5) * TILE_W;
    }

    public static double centerZ(int tile) {
        return ((tile / COLS) - ROWS * 0.5 + 0.5) * TILE_H;
    }

    /** La baldosa de un planeta (la reserva si es la primera vez), o −1 si ya no quedan. */
    public static int assign(MinecraftServer server, Planet planet) {
        PlanetTiles data = get(server);
        Integer tile = data.byPlanet.get(planet.key());
        if (tile != null) {
            return tile;
        }
        if (data.next >= COLS * ROWS) {
            CreateUniversal.LOGGER.warn("No quedan baldosas para la superficie de {}", planet.displayName());
            return -1;
        }
        int t = data.next++;
        data.byPlanet.put(planet.key(), t);
        data.setDirty();
        serverView = data.view();
        CreateUniversal.LOGGER.info("Superficie de {} ({}) en la baldosa {}: centro ({}, {})", planet.displayName(), planet.kind(), t,
                (long) centerX(t), (long) centerZ(t));
        PacketDistributor.sendToAllPlayers(data.payload());
        return t;
    }

    /** La baldosa ya asignada a un planeta, o −1. */
    public static int tileOf(MinecraftServer server, Planet planet) {
        Integer t = get(server).byPlanet.get(planet.key());
        return t == null ? -1 : t;
    }

    /** El planeta de un punto de la dimensión de los planetas (en el servidor o en el cliente), o null. */
    public static Planet planetAt(boolean client, double x, double z) {
        int tile = tileAt(x, z);
        if (tile < 0) {
            return null;
        }
        String key = (client ? clientView : serverView).get(tile);
        if (key == null) {
            return null;
        }
        Galaxy galaxy = client ? ClientGalaxy.galaxy() : serverGalaxy;
        return galaxy == null ? null : galaxy.planet(key);
    }

    /** El planeta en un punto de un mundo (solo en la dimensión de los planetas), o null. */
    public static Planet planetAt(net.minecraft.world.level.Level level, double x, double z) {
        return level.dimension() == CUDimensions.PLANETS ? planetAt(level.isClientSide, x, z) : null;
    }

    /** El sistema de la estrella de un planeta, en el servidor o en el cliente, o null. */
    public static GeneratedSystem systemOf(net.minecraft.world.level.Level level, Planet p) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            int cell = StarCells.assign(server.getServer(), p.star());
            if (cell < 0) {
                return null;
            }
            net.minecraft.world.phys.Vec3 c = StarCells.center(cell);
            return StarCells.systemAt(server.getServer(), c.x, c.z);
        }
        return ClientGalaxy.systemOf(p.star());
    }

    // ---------------------------------------------------------------- superficie de cada planeta

    /** La superficie de un planeta generado: su mapa (centrado en el origen; se le suma el centro de su baldosa), aire y cielo. */
    public static PlanetSurface surface(Planet p) {
        return SURFACES.computeIfAbsent(p.key(), k -> new PlanetSurface(bodyId(p), CUDimensions.PLANETS, p.surfaceRadius(), -1280,
                2816, 1500, 0.0, 0.15, 4000.0, 0.04, p.gravity(), p.pressure(), 60.0, craters(p.kind()), PALETTE, p.skyColor(),
                Math.min(0.9, p.pressure() * 0.08)));
    }

    public static PlanetTerrain terrain(Planet p) {
        return PlanetTerrain.generated(surface(p), ProceduralRelief.styleFor(p.kind()), p.seed());
    }

    /** Id del planeta como "astro" (sin puntos): para cachés y registros. */
    public static String bodyId(Planet p) {
        return "gp_" + p.key().replace('.', '_');
    }

    /** Altura del mar (agua en los océanos, lava en los mundos de lava), o NaN si no tiene. */
    public static double seaLevel(Planet p) {
        return switch (p.kind()) {
            case OCEAN -> 0.0;
            case LAVA -> -60.0;
            default -> Double.NaN;
        };
    }

    private static double craters(Planet.Kind kind) {
        return switch (kind) {
            case ROCKY -> 1.2;
            case DESERT -> 0.3;
            case ICE -> 0.6;
            case OCEAN -> 0.1;
            default -> 0.04;
        };
    }

    // ---------------------------------------------------------------- servidor y cliente

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        serverGalaxy = Galaxy.of(server.overworld().getSeed());
        serverView = get(server).view();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        serverView = Map.of();
        serverGalaxy = null;
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            PacketDistributor.sendToPlayer(p, get(p.getServer()).payload());
        }
    }

    /** En el cliente: lo que manda el servidor. */
    public static void receive(int[] tiles, String[] keys) {
        Map<Integer, String> view = new HashMap<>();
        for (int i = 0; i < Math.min(tiles.length, keys.length); i++) {
            view.put(tiles[i], keys[i]);
        }
        clientView = Map.copyOf(view);
    }

    private Map<Integer, String> view() {
        Map<Integer, String> view = new HashMap<>();
        byPlanet.forEach((k, t) -> view.put(t, k));
        return Map.copyOf(view);
    }

    private PlanetTilesPayload payload() {
        int[] tiles = new int[byPlanet.size()];
        String[] keys = new String[byPlanet.size()];
        int i = 0;
        for (Map.Entry<String, Integer> e : byPlanet.entrySet()) {
            tiles[i] = e.getValue();
            keys[i++] = e.getKey();
        }
        return new PlanetTilesPayload(tiles, keys);
    }

    // ---------------------------------------------------------------- guardado

    private static PlanetTiles load(CompoundTag tag, HolderLookup.Provider registries) {
        PlanetTiles data = new PlanetTiles();
        ListTag keys = tag.getList("planets", Tag.TAG_STRING);
        int[] tiles = tag.getIntArray("tiles");
        for (int i = 0; i < Math.min(keys.size(), tiles.length); i++) {
            data.byPlanet.put(keys.getString(i), tiles[i]);
        }
        data.next = tag.getInt("next");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag keys = new ListTag();
        int[] tiles = new int[byPlanet.size()];
        int i = 0;
        for (Map.Entry<String, Integer> e : byPlanet.entrySet()) {
            keys.add(StringTag.valueOf(e.getKey()));
            tiles[i++] = e.getValue();
        }
        tag.put("planets", keys);
        tag.putIntArray("tiles", tiles);
        tag.putInt("next", next);
        return tag;
    }
}
