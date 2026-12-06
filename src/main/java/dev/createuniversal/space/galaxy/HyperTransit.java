package dev.createuniversal.space.galaxy;

import com.mojang.serialization.Codec;
import dev.createuniversal.CreateUniversal;
import dev.createuniversal.network.HyperspacePayload;
import dev.createuniversal.network.JumpTrailPayload;
import dev.createuniversal.network.TransitionEffectPayload;
import dev.createuniversal.registry.CUParticles;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.ShipTransfer;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Unit;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * El viaje por el hiperespacio (1.1.0-alpha.3.6). Al saltar, la nave no llega directamente a su destino: pasa unos
 * segundos ({@link #duration}) en la dimensión {@link CUDimensions#HYPERSPACE}, quieta, mientras los de a bordo ven el
 * túnel de luz a su alrededor y pueden andar por ella. Luego sale al sistema de destino.
 *
 * <ul>
 *   <li>Cada nave va por su propio carril, lejos de las demás ({@link #lane}).</li>
 *   <li>Los viajes se guardan con el mundo y la nave lleva un ticket de Sable mientras dura: si se cierra el juego a
 *       mitad, al volver sigue el viaje donde estaba.</li>
 *   <li>Un jugador que se queda en el hiperespacio sin nave (se desconectó a bordo y la nave ya llegó) vuelve a la
 *       Tierra.</li>
 * </ul>
 */
public final class HyperTransit extends SavedData {
    private static final String NAME = CreateUniversal.MOD_ID + "_hyper_transits";
    private static final SubLevelLoadingTicketType<Unit> TICKET = SubLevelLoadingTicketType.create(CreateUniversal.id("hyperspace"),
            Codec.unit(Unit.INSTANCE));
    /** Los carriles: lejos de los astros del sistema solar y de las zonas internas de las naves de Sable. */
    private static final double LANE_Z = -25_000_000.0;
    private static final double LANE_SPACING = 8192.0;
    private static final int LANES = 900;
    private static final int GIVE_UP_TICKS = 20 * 60;

    /** Una nave en el túnel. */
    static final class Transit {
        final UUID ship;
        final ResourceKey<Level> destination;
        final Vec3 arrival;
        final Vec3 dir;
        final String target;
        final double ly;
        final int total;
        int ticksLeft;
        int waiting;

        Transit(UUID ship, ResourceKey<Level> destination, Vec3 arrival, Vec3 dir, String target, double ly, int total, int ticksLeft) {
            this.ship = ship;
            this.destination = destination;
            this.arrival = arrival;
            this.dir = dir;
            this.target = target;
            this.ly = ly;
            this.total = total;
            this.ticksLeft = ticksLeft;
        }
    }

    private final Map<UUID, Transit> transits = new HashMap<>();

    private HyperTransit() {}

    private static HyperTransit get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(HyperTransit::new, HyperTransit::load, null), NAME);
    }

    /** Cuánto dura el viaje: de 9 s (cerca) a 14 s (50 años luz). */
    public static int duration(double ly) {
        return (int) (20 * Math.min(14.0, 8.0 + 0.12 * ly));
    }

    /** Dónde se pone la nave en el hiperespacio: su propio carril. */
    public static Vec3 lane(UUID ship) {
        int slot = Math.floorMod(ship.hashCode(), LANES);
        return new Vec3((slot - LANES / 2) * LANE_SPACING, 100.0, LANE_Z);
    }

    /**
     * Mete la nave en el túnel. La llamada a {@link ShipTransfer} la hace quien salta; aquí se apunta el viaje y se pone el
     * ticket para que la nave no se descargue.
     */
    public static void begin(MinecraftServer server, ServerSubLevel shipInHyperspace, ResourceKey<Level> destination, Vec3 arrival, Vec3 dir,
                             String target, double ly) {
        int total = duration(ly);
        HyperTransit data = get(server);
        data.transits.put(shipInHyperspace.getUniqueId(),
                new Transit(shipInHyperspace.getUniqueId(), destination, arrival, dir, target, ly, total, total));
        data.setDirty();
        ServerSubLevelContainer container = SubLevelContainer.getContainer(shipInHyperspace.getLevel());
        if (container != null) {
            container.addForceLoadTicket(shipInHyperspace, TICKET, Unit.INSTANCE);
        }
        tellAboard(shipInHyperspace, data.transits.get(shipInHyperspace.getUniqueId()));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        StarJump.tickPending(server);
        ServerLevel hyper = server.getLevel(CUDimensions.HYPERSPACE);
        if (hyper == null) {
            return;
        }
        HyperTransit data = get(server);
        ServerSubLevelContainer container = SubLevelContainer.getContainer(hyper);
        if (!data.transits.isEmpty()) {
            for (Iterator<Transit> it = data.transits.values().iterator(); it.hasNext(); ) {
                Transit t = it.next();
                SubLevel found = container != null ? container.getSubLevel(t.ship) : null;
                ServerSubLevel ship = found instanceof ServerSubLevel s && !s.isRemoved() ? s : null;
                if (ship == null) {
                    // Todavía cargando (al abrir el mundo, por ejemplo). Si no aparece nunca, se olvida el viaje.
                    if (++t.waiting > GIVE_UP_TICKS) {
                        CreateUniversal.LOGGER.warn("La nave {} del hiperespacio no aparece: se deja su viaje", t.ship);
                        it.remove();
                        data.setDirty();
                    }
                    continue;
                }
                t.waiting = 0;
                t.ticksLeft--;
                if (t.ticksLeft % 20 == 0) {
                    data.setDirty();
                    tellAboard(ship, t);
                }
                if (t.ticksLeft <= 0) {
                    if (exit(server, container, ship, t)) {
                        it.remove();
                        data.setDirty();
                    } else {
                        t.ticksLeft = 20; // se vuelve a intentar dentro de un segundo
                    }
                }
            }
        }
        if (server.getTickCount() % 40 == 0) {
            rescueStranded(server, hyper, data, container);
        }
    }

    /** Más que esto (bloques por tick) no lo alcanza nadie a propósito en el espacio: 4000 b/s. */
    private static final double MAX_PLAYER_SPEED = 200.0;

    /**
     * Freno de seguridad (1.1.0-alpha.3.6; en todas las dimensiones desde la 1.1.0-alpha.5, también pasaba al bajar a un
     * planeta generado): en el espacio no hay rozamiento, así que un jugador al que un error le da una
     * velocidad absurda sigue así para siempre (pasó al llegar de pie de un salto: cientos de miles de bloques por tick,
     * hasta el borde del mundo, y la velocidad quedaba guardada en el mundo). Se para en seco y se avisa en el registro.
     */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Vec3 v = player.getDeltaMovement();
        if (v.lengthSqr() > MAX_PLAYER_SPEED * MAX_PLAYER_SPEED) {
            CreateUniversal.LOGGER.warn("{} iba a {} bloques por tick en {}: se le para", player.getScoreboardName(), Math.round(v.length()),
                    player.level().dimension().location());
            player.setDeltaMovement(Vec3.ZERO);
            player.hurtMarked = true;
        }
    }

    /** Sale del túnel: la nave aparece en el sistema de destino. */
    private static boolean exit(MinecraftServer server, ServerSubLevelContainer container, ServerSubLevel ship, Transit t) {
        ServerLevel destination = server.getLevel(t.destination);
        if (destination == null) {
            return false;
        }
        if (container != null) {
            container.removeForceLoadTicket(ship, TICKET, Unit.INSTANCE);
        }
        float size = size(ship);
        boolean moved = ShipTransfer.transfer(ship, destination, t.arrival, new CompoundTag(), TransitionEffectPayload.JUMP, true);
        CreateUniversal.LOGGER.info("Nave {} sale del hiperespacio en {} ({}): {}", t.ship, t.target, destination.dimension().location(),
                moved ? "hecho" : "fallido");
        if (!moved) {
            if (container != null) {
                container.addForceLoadTicket(ship, TICKET, Unit.INSTANCE);
            }
            return false;
        }
        // Para todos los que miran: el rayo de luz entra de lejos y se para donde aparece la nave.
        JumpTrailPayload trail = new JumpTrailPayload(t.arrival.x, t.arrival.y, t.arrival.z, (float) t.dir.x, (float) t.dir.y,
                (float) t.dir.z, size, JumpTrailPayload.ARRIVE);
        PacketDistributor.sendToPlayersNear(destination, null, t.arrival.x, t.arrival.y, t.arrival.z, 3000.0, trail);
        StarJump.burst(destination, t.arrival, 4.0, 90);
        destination.sendParticles(CUParticles.JUMP_RING.get(), t.arrival.x, t.arrival.y, t.arrival.z, 0, 18.0, 0, 0, 1.0);
        destination.sendParticles(CUParticles.JUMP_RING.get(), t.arrival.x, t.arrival.y, t.arrival.z, 0, 9.0, 0, 0, 1.0);
        destination.playSound(null, BlockPos.containing(t.arrival), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0F, 0.6F);
        Component msg = Component.translatable("create_universal.jump.arrived", StarJump.name(server, t.target), StarJump.fmt(t.ly))
                .withStyle(ChatFormatting.AQUA);
        for (ServerPlayer p : destination.players()) {
            if (p.position().distanceTo(t.arrival) < 200.0) {
                p.displayClientMessage(msg, false);
                p.displayClientMessage(Component.empty(), true); // fuera la cuenta atrás del hiperespacio
            }
        }
        return true;
    }

    /** A los de a bordo: hacia dónde va el túnel (para dibujarlo) y cuánto falta. */
    private static void tellAboard(ServerSubLevel ship, Transit t) {
        Vec3 c = StarJump.center(ship);
        HyperspacePayload info = new HyperspacePayload(c.x, c.y, c.z, (float) t.dir.x, (float) t.dir.y, (float) t.dir.z, size(ship),
                t.ticksLeft, t.total);
        Component left = Component.translatable("create_universal.jump.hyperspace", StarJump.name(ship.getLevel().getServer(), t.target),
                Math.max(0, (t.ticksLeft + 19) / 20)).withStyle(ChatFormatting.AQUA);
        for (ServerPlayer p : ship.getLevel().players()) {
            if (p.position().distanceTo(c) < 160.0) {
                PacketDistributor.sendToPlayer(p, info);
                p.displayClientMessage(left, true);
            }
        }
    }

    /** Jugadores en el hiperespacio sin ninguna nave de viaje cerca: a su cama o al punto de aparición de la Tierra. */
    private static void rescueStranded(MinecraftServer server, ServerLevel hyper, HyperTransit data, ServerSubLevelContainer container) {
        for (ServerPlayer p : hyper.players().toArray(new ServerPlayer[0])) {
            boolean near = false;
            for (Transit t : data.transits.values()) {
                SubLevel s = container != null ? container.getSubLevel(t.ship) : null;
                if (s == null || p.position().distanceTo(StarJump.center(s)) < 300.0) {
                    near = true; // si la nave aún no ha cargado, se espera
                    break;
                }
            }
            if (near) {
                continue;
            }
            ServerLevel earth = server.overworld();
            BlockPos spawn = earth.getSharedSpawnPos();
            int y = earth.getHeight(Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());
            CreateUniversal.LOGGER.info("{} estaba en el hiperespacio sin nave: vuelve a la Tierra", p.getScoreboardName());
            p.teleportTo(earth, spawn.getX() + 0.5, y + 1.0, spawn.getZ() + 0.5, p.getYRot(), p.getXRot());
        }
    }

    static float size(SubLevel ship) {
        var b = ship.boundingBox();
        return (float) Math.max(b.maxX() - b.minX(), Math.max(b.maxY() - b.minY(), b.maxZ() - b.minZ()));
    }

    // ---------------------------------------------------------------- guardado

    private static HyperTransit load(CompoundTag tag, HolderLookup.Provider registries) {
        HyperTransit data = new HyperTransit();
        for (Tag e : tag.getList("transits", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) e;
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("destination"));
            if (dim == null || !c.hasUUID("ship")) {
                continue;
            }
            Transit t = new Transit(c.getUUID("ship"), ResourceKey.create(Registries.DIMENSION, dim),
                    new Vec3(c.getDouble("ax"), c.getDouble("ay"), c.getDouble("az")),
                    new Vec3(c.getDouble("dx"), c.getDouble("dy"), c.getDouble("dz")),
                    c.getString("target"), c.getDouble("ly"), c.getInt("total"), c.getInt("left"));
            data.transits.put(t.ship, t);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Transit t : transits.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("ship", t.ship);
            c.putString("destination", t.destination.location().toString());
            c.putDouble("ax", t.arrival.x);
            c.putDouble("ay", t.arrival.y);
            c.putDouble("az", t.arrival.z);
            c.putDouble("dx", t.dir.x);
            c.putDouble("dy", t.dir.y);
            c.putDouble("dz", t.dir.z);
            c.putString("target", t.target);
            c.putDouble("ly", t.ly);
            c.putInt("total", t.total);
            c.putInt("left", t.ticksLeft);
            list.add(c);
        }
        tag.put("transits", list);
        return tag;
    }
}
