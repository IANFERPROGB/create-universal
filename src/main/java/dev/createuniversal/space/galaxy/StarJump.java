package dev.createuniversal.space.galaxy;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.network.JumpChargePayload;
import dev.createuniversal.network.JumpTrailPayload;
import dev.createuniversal.network.TransitionEffectPayload;
import dev.createuniversal.registry.CUParticles;
import dev.createuniversal.registry.CruiseDriveBlockEntity;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.FastTravelChunks;
import dev.createuniversal.space.ShipTransfer;
import dev.createuniversal.space.SolarSystem;
import dev.createuniversal.space.SpaceLayout;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * El salto interestelar (1.1.0-alpha.3, D97, D98, D100). Lo hace el Motor de crucero con un núcleo interestelar:
 *
 * <ul>
 *   <li>Alcance según el núcleo: {@link #rangeLy} (10, 25 o 50 años luz).</li>
 *   <li>Gasta combustible de salto: {@link #MB_PER_LY} mB por año luz ({@link #fuelFor}).</li>
 *   <li>Solo en el espacio abierto: en el sistema solar o en la casilla de una estrella, lejos de cualquier astro o campo
 *       de rocas (la misma zona donde funciona el crucero), con el motor girando a 128 RPM o más.</li>
 *   <li>Carga {@link #CHARGE_TICKS} ticks (20 s) con efectos; si algo falla mientras, se cancela sin gastar nada.</li>
 *   <li>La nave entera llega parada al borde del sistema de destino, por el lado de donde venía.</li>
 * </ul>
 */
public final class StarJump {
    public static final int CHARGE_TICKS = 400;
    /** Tras la carga, un segundo de arranque antes de entrar en el hiperespacio (1.1.0-alpha.3.6). */
    public static final int LAUNCH_TICKS = 20;
    public static final String SOL = "sol";
    public static final int MB_PER_LY = 100;
    private static final double SOL_EDGE = 1_050_000.0;

    private StarJump() {}

    public static double rangeLy(int tier) {
        return switch (tier) {
            case 1 -> 10.0;
            case 2 -> 25.0;
            case 3 -> 50.0;
            default -> 0.0;
        };
    }

    /** Combustible de salto (mB) para {@code ly} años luz. */
    public static int fuelFor(double ly) {
        return Math.max(MB_PER_LY, (int) Math.ceil(ly * MB_PER_LY));
    }

    /** Dónde está la nave en la galaxia (años luz), o null si no está en el espacio. */
    public record Origin(String key, double x, double y, double z) {
        double distanceTo(double ox, double oy, double oz) {
            double dx = ox - x;
            double dy = oy - y;
            double dz = oz - z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    public static Origin origin(ServerLevel level, Vec3 pos) {
        if (level.dimension() == CUDimensions.SPACE) {
            return new Origin(SOL, 0.0, 0.0, 0.0);
        }
        if (level.dimension() == CUDimensions.DEEP_SPACE) {
            GeneratedSystem system = StarCells.systemAt(level.getServer(), pos.x, pos.z);
            if (system != null) {
                Star s = system.star();
                return new Origin(s.key(), s.x(), s.y(), s.z());
            }
        }
        return null;
    }

    /** Posición en años luz de un destino ("sol" o la clave de una estrella), o null si no existe. */
    static double[] place(MinecraftServer server, String key) {
        if (SOL.equals(key)) {
            return new double[] {0.0, 0.0, 0.0};
        }
        Star s = StarCells.galaxy(server).star(key);
        return s == null ? null : new double[] {s.x(), s.y(), s.z()};
    }

    /** Por qué no se puede saltar ahora mismo a {@code target}, o null si se puede. */
    public static Component problem(CruiseDriveBlockEntity drive, String target) {
        if (!(drive.getLevel() instanceof ServerLevel level)) {
            return Component.empty();
        }
        if (drive.coreTier() <= 0) {
            return Component.translatable("create_universal.jump.no_core");
        }
        SubLevel ship = Sable.HELPER.getContaining(level, drive.getBlockPos());
        if (ship == null) {
            return Component.translatable("create_universal.jump.not_on_ship");
        }
        Vec3 center = center(ship);
        Origin origin = origin(level, center);
        if (origin == null) {
            return Component.translatable("create_universal.jump.not_in_space");
        }
        if (FastTravelChunks.nearSomething(level, center, SpaceLayout.time(level))) {
            return Component.translatable("create_universal.jump.too_close");
        }
        if (Math.abs(drive.getSpeed()) < CruiseDriveBlockEntity.MIN_RPM || drive.isOverStressed()) {
            return Component.translatable("create_universal.jump.too_slow", (int) CruiseDriveBlockEntity.MIN_RPM);
        }
        double[] to = place(level.getServer(), target);
        if (to == null) {
            return Component.translatable("create_universal.galaxy.unknown_star", target);
        }
        if (target.equals(origin.key())) {
            return Component.translatable("create_universal.jump.already_here");
        }
        double ly = origin.distanceTo(to[0], to[1], to[2]);
        if (ly > rangeLy(drive.coreTier())) {
            return Component.translatable("create_universal.jump.out_of_range", fmt(ly), fmt(rangeLy(drive.coreTier())));
        }
        int fuel = fuelFor(ly);
        if (drive.fuel() < fuel) {
            return Component.translatable("create_universal.jump.no_fuel", fuel, drive.fuel());
        }
        return null;
    }

    /** Lo pide un jugador desde el mapa de la galaxia. */
    public static void request(ServerPlayer player, CruiseDriveBlockEntity drive, String target) {
        Component problem = problem(drive, target);
        if (problem != null) {
            player.displayClientMessage(problem.copy().withStyle(ChatFormatting.RED), true);
            return;
        }
        drive.startJump(target);
        ServerLevel level = (ServerLevel) drive.getLevel();
        level.playSound(null, drive.getBlockPos(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.0F, 0.6F);
        tell(level, drive, Component.translatable("create_universal.jump.charging", name(level.getServer(), target), CHARGE_TICKS / 20)
                .withStyle(ChatFormatting.AQUA));
    }

    /** Cómo va el salto tras un tick de carga. */
    public enum Result { CHARGING, CANCELLED, JUMPED }

    /**
     * Cada tick del motor mientras carga: chispas propias que caen en espiral al motor (más y más deprisa), ondas que
     * salen de él cada vez más seguidas, el sonido que sube y la carga mandada a los de a bordo para sus efectos.
     */
    public static Result tick(CruiseDriveBlockEntity drive, String target, int charge) {
        ServerLevel level = (ServerLevel) drive.getLevel();
        float progress = charge / (float) CHARGE_TICKS;
        if (charge % 20 == 0 && charge <= CHARGE_TICKS) {
            Component problem = problem(drive, target);
            if (problem != null) {
                tell(level, drive, Component.translatable("create_universal.jump.cancelled", problem).withStyle(ChatFormatting.RED));
                level.playSound(null, drive.getBlockPos(), SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 2.0F, 0.6F);
                sendCharge(level, drive, -1.0F);
                return Result.CANCELLED;
            }
            int left = (CHARGE_TICKS - charge) / 20;
            if (left > 0 && (left <= 5 || left % 5 == 0)) {
                actionBar(level, drive, Component.translatable("create_universal.jump.countdown", left).withStyle(ChatFormatting.AQUA));
            }
            level.playSound(null, drive.getBlockPos(), SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 2.0F, 0.5F + 1.5F * progress);
        }
        if (charge % 5 == 0 && charge < CHARGE_TICKS) {
            sendCharge(level, drive, progress);
        }
        Vec3 c = worldCenter(level, drive);
        // Chispas que caen en espiral hacia el motor.
        int sparks = 2 + (int) (progress * 10);
        for (int i = 0; i < sparks; i++) {
            double r = 2.5 + level.random.nextDouble() * 2.5;
            double yaw = level.random.nextDouble() * Math.PI * 2.0;
            double pitch = (level.random.nextDouble() - 0.5) * Math.PI * 0.7;
            Vec3 off = new Vec3(Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch)).scale(r);
            Vec3 in = off.scale(-1.0).normalize();
            Vec3 swirl = new Vec3(-off.z, 0, off.x).normalize().scale(0.6);
            Vec3 v = in.add(swirl).normalize();
            double speed = 0.12 + 0.3 * progress;
            level.sendParticles(CUParticles.WARP_SPARK.get(), c.x + off.x, c.y + off.y, c.z + off.z, 0, v.x, v.y, v.z, speed);
        }
        // Ondas de choque cada vez más seguidas.
        int every = Math.max(6, (int) (40 - 32 * progress));
        if (charge % every == 0) {
            level.sendParticles(CUParticles.JUMP_RING.get(), c.x, c.y, c.z, 0, 2.0 + 3.0 * progress, 0, 0, 1.0);
        }
        // Al final, estelas que salen del motor hacia todos lados.
        if (progress > 0.8F) {
            for (int i = 0; i < 4; i++) {
                Vec3 d = new Vec3(level.random.nextGaussian(), level.random.nextGaussian() * 0.4, level.random.nextGaussian()).normalize();
                level.sendParticles(CUParticles.STAR_STREAK.get(), c.x, c.y, c.z, 0, d.x, d.y, d.z, 0.6 + level.random.nextDouble());
            }
        }
        if (charge < CHARGE_TICKS) {
            return Result.CHARGING;
        }
        if (charge == CHARGE_TICKS) {
            launch(drive, target);
        }
        if (charge < CHARGE_TICKS + LAUNCH_TICKS) {
            // El arranque: la luz se acumula detrás de la nave.
            Vec3 dir = direction(level, drive, target);
            if (dir != null) {
                for (int i = 0; i < 6; i++) {
                    Vec3 p = c.add(level.random.nextGaussian() * 1.5, level.random.nextGaussian() * 1.5, level.random.nextGaussian() * 1.5);
                    level.sendParticles(CUParticles.STAR_STREAK.get(), p.x, p.y, p.z, 0, -dir.x, -dir.y, -dir.z, 1.5 + level.random.nextDouble() * 2.0);
                }
            }
            return Result.CHARGING;
        }
        return jump(drive, target) ? Result.JUMPED : Result.CANCELLED;
    }

    /**
     * Fin de la carga: un segundo de arranque. Los de a bordo ven las estrellas estirarse; los de fuera, la nave cargándose
     * de luz y luego saliendo disparada con su estela ({@link JumpTrailPayload}, que se encarga de los tiempos).
     */
    private static void launch(CruiseDriveBlockEntity drive, String target) {
        ServerLevel level = (ServerLevel) drive.getLevel();
        SubLevel ship = Sable.HELPER.getContaining(level, drive.getBlockPos());
        Vec3 dir = direction(level, drive, target);
        if (ship == null || dir == null) {
            return;
        }
        launchFx(level, ship, dir);
    }

    /** El aviso del arranque: a los de a bordo, las estrellas estirándose; a todos los de cerca, la estela de salida. */
    static void launchFx(ServerLevel level, SubLevel ship, Vec3 dir) {
        Vec3 c = center(ship);
        JumpChargePayload charge = new JumpChargePayload(2.0F);
        for (ServerPlayer p : aboard(level, ship)) {
            PacketDistributor.sendToPlayer(p, charge);
        }
        JumpTrailPayload trail = new JumpTrailPayload(c.x, c.y, c.z, (float) dir.x, (float) dir.y, (float) dir.z,
                HyperTransit.size(ship), JumpTrailPayload.DEPART);
        PacketDistributor.sendToPlayersNear(level, null, c.x, c.y, c.z, 3000.0, trail);
        net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(c);
        level.playSound(null, at, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 3.0F, 0.5F);
        level.playSound(null, at, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.BLOCKS, 2.0F, 1.4F);
    }

    /** Salto pedido con {@code /cu galaxy hyperjump} (pruebas y operadores): sin motor, carga ni combustible. */
    private record PendingLaunch(ServerLevel level, UUID ship, String target, int at, UUID player) {}

    private static final List<PendingLaunch> PENDING = new java.util.ArrayList<>();

    /** Empieza el arranque de la nave {@code ship} hacia {@code target}; null si va bien o el motivo si no. */
    public static Component commandJump(ServerLevel level, ServerSubLevel ship, String target, ServerPlayer player) {
        Plan plan = plan(level, ship, target);
        if (plan == null) {
            return Component.translatable("create_universal.jump.not_in_space");
        }
        if (target.equals(plan.origin().key())) {
            return Component.translatable("create_universal.jump.already_here");
        }
        launchFx(level, ship, plan.dir());
        PENDING.add(new PendingLaunch(level, ship.getUniqueId(), target, level.getServer().getTickCount() + LAUNCH_TICKS, player.getUUID()));
        return null;
    }

    /** Desde {@link HyperTransit}: salen los saltos de comando cuyo arranque ha terminado. */
    static void tickPending(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (PendingLaunch p : new java.util.ArrayList<>(PENDING)) {
            if (server.getTickCount() < p.at()) {
                continue;
            }
            PENDING.remove(p);
            ServerSubLevelContainer container = SubLevelContainer.getContainer(p.level());
            SubLevel s = container != null ? container.getSubLevel(p.ship()) : null;
            Plan plan = s != null ? plan(p.level(), s, p.target()) : null;
            if (s instanceof ServerSubLevel root && plan != null) {
                ServerPlayer player = server.getPlayerList().getPlayer(p.player());
                boolean bring = player != null && player.level() == p.level() && player.position().distanceTo(center(root)) < 1200.0;
                if (depart(p.level(), root, plan) && bring && !player.level().dimension().equals(CUDimensions.HYPERSPACE)) {
                    // Quien lo ha pedido va a bordo: encima de la nave, ya en el hiperespacio.
                    ServerLevel hyper = server.getLevel(CUDimensions.HYPERSPACE);
                    ServerSubLevelContainer hc = hyper != null ? SubLevelContainer.getContainer(hyper) : null;
                    SubLevel there = hc != null ? hc.getSubLevel(p.ship()) : null;
                    if (there != null) {
                        var b = there.boundingBox();
                        player.teleportTo(hyper, (b.minX() + b.maxX()) * 0.5, b.maxY() + 0.5, (b.minZ() + b.maxZ()) * 0.5,
                                player.getYRot(), player.getXRot());
                        PacketDistributor.sendToPlayer(player, new TransitionEffectPayload(TransitionEffectPayload.HYPER_ENTER));
                    }
                }
            }
        }
    }

    /** Hacia dónde sale la nave: hacia la estrella de destino (en el plano de la galaxia, casi horizontal). */
    private static Vec3 direction(ServerLevel level, CruiseDriveBlockEntity drive, String target) {
        SubLevel ship = Sable.HELPER.getContaining(level, drive.getBlockPos());
        Origin origin = ship != null ? origin(level, center(ship)) : null;
        double[] to = place(level.getServer(), target);
        if (origin == null || to == null) {
            return null;
        }
        Vec3 d = new Vec3(to[0] - origin.x(), (to[1] - origin.y()) * 0.2, to[2] - origin.z());
        return d.lengthSqr() < 1e-9 ? new Vec3(-1, 0, 0) : d.normalize();
    }

    /** Mueve la nave; true si se ha movido. */
    private static boolean jump(CruiseDriveBlockEntity drive, String target) {
        ServerLevel level = (ServerLevel) drive.getLevel();
        MinecraftServer server = level.getServer();
        SubLevel ship = Sable.HELPER.getContaining(level, drive.getBlockPos());
        if (!(ship instanceof ServerSubLevel root)) {
            return false;
        }
        Plan plan = plan(level, root, target);
        if (plan == null) {
            tell(level, drive, Component.translatable("create_universal.galaxy.no_cells").withStyle(ChatFormatting.RED));
            return false;
        }
        drive.useFuel(fuelFor(plan.ly()));
        drive.finishJump();
        return depart(level, root, plan);
    }

    /** El salto ya calculado: de dónde a dónde, a cuántos años luz, dónde se aparece y hacia dónde se va. */
    record Plan(Origin origin, String target, double ly, ServerLevel destination, Vec3 arrival, Vec3 dir) {}

    /** Calcula el salto de una nave a {@code target}, o null si no se puede (fuera del espacio, destino sin casilla...). */
    static Plan plan(ServerLevel level, SubLevel ship, String target) {
        MinecraftServer server = level.getServer();
        Origin origin = origin(level, center(ship));
        double[] to = place(server, target);
        if (origin == null || to == null) {
            return null;
        }
        double ly = origin.distanceTo(to[0], to[1], to[2]);
        // Se llega por el lado de donde se viene.
        Vec3 back = new Vec3(origin.x() - to[0], (origin.y() - to[1]) * 0.2, origin.z() - to[2]);
        back = back.lengthSqr() < 1e-9 ? new Vec3(1, 0, 0) : back.normalize();

        ServerLevel destination;
        Vec3 arrival;
        if (SOL.equals(target)) {
            destination = server.getLevel(CUDimensions.SPACE);
            Vec3 sun = SolarSystem.position(SolarSystem.get("sun"), SpaceLayout.time(level));
            arrival = sun.add(back.scale(SOL_EDGE));
        } else {
            Star star = StarCells.galaxy(server).star(target);
            int cell = star == null ? -1 : StarCells.assign(server, star);
            if (cell < 0) {
                return null;
            }
            destination = server.getLevel(CUDimensions.DEEP_SPACE);
            Vec3 cellCenter = StarCells.center(cell);
            GeneratedSystem system = StarCells.systemAt(server, cellCenter.x, cellCenter.z);
            arrival = system.position(system.sun(), SpaceLayout.time(level)).add(back.scale(system.outerRadius() * 1.05));
        }
        return destination == null ? null : new Plan(origin, target, ly, destination, arrival, back.scale(-1.0));
    }

    /**
     * La salida: estallido de luz donde estaba la nave (la estela la pinta cada cliente desde el aviso de {@link #launch})
     * y la nave entra en el hiperespacio, donde {@link HyperTransit} la tiene hasta que llega.
     */
    static boolean depart(ServerLevel level, ServerSubLevel root, Plan plan) {
        MinecraftServer server = level.getServer();
        ServerLevel hyper = server.getLevel(CUDimensions.HYPERSPACE);
        if (hyper == null) {
            return false;
        }
        Vec3 c = center(root);
        burst(level, c, 3.0, 50);
        level.sendParticles(CUParticles.JUMP_RING.get(), c.x, c.y, c.z, 0, 14.0, 0, 0, 1.0);
        level.playSound(null, net.minecraft.core.BlockPos.containing(c), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.0F, 0.5F);
        UUID id = root.getUniqueId();
        boolean moved = ShipTransfer.transfer(root, hyper, HyperTransit.lane(id), new CompoundTag(),
                TransitionEffectPayload.HYPER_ENTER, true);
        CreateUniversal.LOGGER.info("Salto interestelar de {} a {} ({} años luz): {}", plan.origin().key(), plan.target(), fmt(plan.ly()),
                moved ? "en el hiperespacio" : "fallido");
        if (!moved) {
            return false;
        }
        ServerSubLevelContainer container = SubLevelContainer.getContainer(hyper);
        SubLevel inHyper = container != null ? container.getSubLevel(id) : null;
        if (!(inHyper instanceof ServerSubLevel shipInHyper)) {
            CreateUniversal.LOGGER.error("La nave {} no está en el hiperespacio tras moverla", id);
            return true;
        }
        HyperTransit.begin(server, shipInHyper, plan.destination().dimension(), plan.arrival(), plan.dir(), plan.target(), plan.ly());
        return true;
    }

    /** Estelas que salen disparadas de un punto en todas direcciones. */
    static void burst(ServerLevel level, Vec3 c, double radius, int count) {
        for (int i = 0; i < count; i++) {
            Vec3 d = new Vec3(level.random.nextGaussian(), level.random.nextGaussian() * 0.5, level.random.nextGaussian()).normalize();
            Vec3 p = c.add(d.scale(radius * level.random.nextDouble()));
            level.sendParticles(CUParticles.STAR_STREAK.get(), p.x, p.y, p.z, 0, d.x, d.y, d.z, 1.0 + level.random.nextDouble() * 2.0);
        }
    }

    /** Dónde está el motor en el mundo (fuera de la zona interna de la nave). */
    private static Vec3 worldCenter(ServerLevel level, CruiseDriveBlockEntity drive) {
        Vec3 c = Vec3.atCenterOf(drive.getBlockPos());
        SubLevel ship = Sable.HELPER.getContaining(level, drive.getBlockPos());
        return ship != null ? ship.logicalPose().transformPosition(c) : c;
    }

    /** La carga, a los que van a bordo, para sus temblores y su túnel de estrellas. */
    private static void sendCharge(ServerLevel level, CruiseDriveBlockEntity drive, float progress) {
        JumpChargePayload payload = new JumpChargePayload(progress);
        for (ServerPlayer p : aboard(level, drive)) {
            PacketDistributor.sendToPlayer(p, payload);
        }
    }

    public static Component name(MinecraftServer server, String key) {
        if (SOL.equals(key)) {
            return Component.translatable("create_universal.body.sun");
        }
        Star s = StarCells.galaxy(server).star(key);
        return Component.literal(s == null ? key : s.displayName());
    }

    static Vec3 center(SubLevel ship) {
        var b = ship.boundingBox();
        return new Vec3((b.minX() + b.maxX()) * 0.5, (b.minY() + b.maxY()) * 0.5, (b.minZ() + b.maxZ()) * 0.5);
    }

    /** A los que van en la nave del motor (o cerca de él). */
    private static List<ServerPlayer> aboard(ServerLevel level, CruiseDriveBlockEntity drive) {
        SubLevel ship = Sable.HELPER.getContaining(level, drive.getBlockPos());
        AABB box;
        if (ship != null) {
            var b = ship.boundingBox();
            box = new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()).inflate(16.0);
        } else {
            box = new AABB(drive.getBlockPos()).inflate(32.0);
        }
        return level.getEntitiesOfClass(ServerPlayer.class, box);
    }

    private static List<ServerPlayer> aboard(ServerLevel level, SubLevel ship) {
        var b = ship.boundingBox();
        return level.getEntitiesOfClass(ServerPlayer.class, new AABB(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()).inflate(16.0));
    }

    private static void tell(ServerLevel level, CruiseDriveBlockEntity drive, Component message) {
        for (ServerPlayer p : aboard(level, drive)) {
            p.displayClientMessage(message, false);
        }
    }

    private static void actionBar(ServerLevel level, CruiseDriveBlockEntity drive, Component message) {
        for (ServerPlayer p : aboard(level, drive)) {
            p.displayClientMessage(message, true);
        }
    }

    static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.1f", v);
    }
}
