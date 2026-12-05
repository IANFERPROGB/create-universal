package dev.createuniversal.space.galaxy;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.network.GalaxySyncPayload;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Las casillas del espacio profundo: cada sistema generado vive en una casilla de {@link #CELL_SIZE} bloques, asignada
 * la primera vez que alguien va (sección 10 del diseño). Se recorren en espiral desde el centro y nunca pasan de
 * ±{@link #MAX_INDEX} casillas, para no llegar a donde Sable guarda las naves (a partir de X o Z = 20.480.000): caben
 * 37 × 37 = 1.369 sistemas visitados.
 */
public final class StarCells extends SavedData {
    private static final String NAME = CreateUniversal.MOD_ID + "_star_cells";
    public static final double CELL_SIZE = 1_000_000.0;
    public static final int MAX_INDEX = 18;

    /** id de la estrella → casilla (número en espiral). */
    private final Map<Long, Integer> cells = new LinkedHashMap<>();
    private final Map<Integer, Long> stars = new HashMap<>();
    private int next;

    public static StarCells get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StarCells::new, StarCells::load, null), NAME);
    }

    public static Galaxy galaxy(MinecraftServer server) {
        return Galaxy.of(server.overworld().getSeed());
    }

    /** La casilla de la estrella, dándole una nueva si no tenía; −1 si ya no quedan. */
    public static int assign(MinecraftServer server, Star star) {
        StarCells data = get(server);
        Integer cell = data.cells.get(star.id());
        if (cell != null) {
            return cell;
        }
        while (data.next < (2 * MAX_INDEX + 1) * (2 * MAX_INDEX + 1) && data.stars.containsKey(data.next)) {
            data.next++;
        }
        if (data.next >= (2 * MAX_INDEX + 1) * (2 * MAX_INDEX + 1)) {
            return -1;
        }
        int c = data.next++;
        data.cells.put(star.id(), c);
        data.stars.put(c, star.id());
        data.setDirty();
        PacketDistributor.sendToAllPlayers(data.payload(server));
        return c;
    }

    /** El sistema generado que ocupa la casilla de ese punto del espacio profundo, o null. */
    public static GeneratedSystem systemAt(MinecraftServer server, double x, double z) {
        StarCells data = get(server);
        Long id = data.stars.get(cellAt(x, z));
        if (id == null) {
            return null;
        }
        Star star = galaxy(server).star(id);
        return star == null ? null : SystemCache.get(galaxy(server), star, cellAt(x, z));
    }

    /** Centro de la casilla número {@code cell} (espiral cuadrada desde 0,0). */
    public static Vec3 center(int cell) {
        int[] ij = spiral(cell);
        return new Vec3(ij[0] * CELL_SIZE, 0.0, ij[1] * CELL_SIZE);
    }

    /** La casilla de un punto, o −1 fuera de la rejilla. */
    public static int cellAt(double x, double z) {
        int i = (int) Math.round(x / CELL_SIZE);
        int j = (int) Math.round(z / CELL_SIZE);
        if (Math.abs(i) > MAX_INDEX || Math.abs(j) > MAX_INDEX) {
            return -1;
        }
        return unspiral(i, j);
    }

    /** Número de casilla → (i, j): 0 en el centro y luego anillos cuadrados hacia fuera. */
    static int[] spiral(int n) {
        if (n == 0) {
            return new int[] {0, 0};
        }
        int ring = (int) Math.ceil((Math.sqrt(n + 1) - 1) / 2);
        int side = 2 * ring;
        int start = (2 * ring - 1) * (2 * ring - 1);
        int t = n - start;
        if (t < side) {
            return new int[] {ring, -ring + 1 + t};
        }
        t -= side;
        if (t < side) {
            return new int[] {ring - 1 - t, ring};
        }
        t -= side;
        if (t < side) {
            return new int[] {-ring, ring - 1 - t};
        }
        t -= side;
        return new int[] {-ring + 1 + t, -ring};
    }

    static int unspiral(int i, int j) {
        int ring = Math.max(Math.abs(i), Math.abs(j));
        if (ring == 0) {
            return 0;
        }
        int side = 2 * ring;
        int start = (2 * ring - 1) * (2 * ring - 1);
        if (i == ring && j > -ring) {
            return start + (j + ring - 1);
        }
        if (j == ring) {
            return start + side + (ring - 1 - i);
        }
        if (i == -ring) {
            return start + 2 * side + (ring - 1 - j);
        }
        return start + 3 * side + (i + ring - 1);
    }

    GalaxySyncPayload payload(MinecraftServer server) {
        long[] ids = new long[cells.size()];
        int[] cs = new int[cells.size()];
        int n = 0;
        for (Map.Entry<Long, Integer> e : cells.entrySet()) {
            ids[n] = e.getKey();
            cs[n++] = e.getValue();
        }
        return new GalaxySyncPayload(server.overworld().getSeed(), ids, cs);
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            PacketDistributor.sendToPlayer(p, get(p.getServer()).payload(p.getServer()));
        }
    }

    private static StarCells load(CompoundTag tag, HolderLookup.Provider registries) {
        StarCells data = new StarCells();
        long[] ids = tag.getLongArray("stars");
        int[] cs = tag.getIntArray("cells");
        for (int i = 0; i < Math.min(ids.length, cs.length); i++) {
            data.cells.put(ids[i], cs[i]);
            data.stars.put(cs[i], ids[i]);
        }
        data.next = tag.getInt("next");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] ids = new long[cells.size()];
        int[] cs = new int[cells.size()];
        int n = 0;
        for (Map.Entry<Long, Integer> e : cells.entrySet()) {
            ids[n] = e.getKey();
            cs[n++] = e.getValue();
        }
        tag.putLongArray("stars", ids);
        tag.putIntArray("cells", cs);
        tag.putInt("next", next);
        return tag;
    }
}
