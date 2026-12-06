package dev.createuniversal.space.galaxy;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.network.TransitionEffectPayload;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.LandingLock;
import dev.createuniversal.space.Moonlets;
import dev.createuniversal.space.OrbitalStabilizers;
import dev.createuniversal.space.ShipDestruction;
import dev.createuniversal.space.ShipGroup;
import dev.createuniversal.space.ShipTransfer;
import dev.createuniversal.space.SolarSystem;
import dev.createuniversal.space.SpaceGate;
import dev.createuniversal.space.SpaceLayout;
import dev.createuniversal.space.surface.GeneratedPlanetsGenerator;
import dev.createuniversal.space.surface.PlanetSurface;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Bajar a los planetas generados y volver al espacio (1.1.0-alpha.4), como {@code SurfaceTransitions} con los astros del
 * sistema solar:
 *
 * <ul>
 *   <li><b>Bajada:</b> en el espacio profundo, al llegar a {@link #ENTRY} bloques de la esfera de un planeta con suelo, se
 *       aparece en su mapa ({@link PlanetTiles}) en la latitud y longitud de ese punto del planeta (que gira), a
 *       {@link #ARRIVAL_ABOVE_GROUND} bloques del suelo. La primera vez el planeta recibe su baldosa.</li>
 *   <li><b>Subida:</b> al pasar de la altura de salida se vuelve al espacio profundo, en órbita sobre ese mismo punto.</li>
 *   <li><b>Vuelta al planeta:</b> quien pasa del borde este u oeste del mapa sale por el otro; quien cruza un polo, por
 *       el otro lado del polo mirando hacia atrás.</li>
 * </ul>
 */
public final class GeneratedTransitions {
    private static final double ENTRY = 60.0;
    private static final double ARRIVAL_ABOVE_GROUND = 300.0;
    private static final int ARRIVAL_BELOW_EXIT = 150;
    private static final double SPACE_MARGIN = 120.0;

    private GeneratedTransitions() {}

    /** Cada tick del servidor (desde {@code SpaceTransitions}). */
    public static void tick(MinecraftServer server) {
        ServerLevel deep = server.getLevel(CUDimensions.DEEP_SPACE);
        ServerLevel planets = server.getLevel(CUDimensions.PLANETS);
        if (deep == null || planets == null) {
            return;
        }
        double time = SpaceLayout.time(deep);
        for (ServerSubLevel ship : roots(deep, s -> !OrbitalStabilizers.isPinned(ShipGroup.of(s)) && !ShipDestruction.isDebris(ShipGroup.of(s)))) {
            Landing landing = landingFor(server, centerOf(ship), time);
            if (landing != null) {
                safeTransfer(ship, planets, landing.pos());
            }
        }
        for (ServerSubLevel ship : roots(planets, s -> true)) {
            Vec3 c = centerOf(ship);
            List<ServerSubLevel> group = ShipGroup.of(ship);
            if (c.y >= exitY() && !LandingLock.mustLand(group) && !OrbitalStabilizers.isPinned(group) && !ShipDestruction.isDebris(group)) {
                Vec3 orbit = orbitFor(server, c.x, c.z, time);
                if (orbit != null) {
                    safeTransfer(ship, deep, orbit);
                }
                continue;
            }
            double[] w = wrap(c.x, c.z);
            if (w != null) {
                safeTransfer(ship, planets, new Vec3(w[0], c.y, w[1]));
            }
        }
        for (ServerPlayer player : new ArrayList<>(planets.players())) {
            if (player.isPassenger()) {
                continue;
            }
            double[] w = wrap(player.getX(), player.getZ());
            if (w != null) {
                float yaw = player.getYRot() + (float) w[2];
                SpaceGate.travel(() -> player.teleportTo(planets, w[0], player.getY(), w[1], yaw, player.getXRot()));
            }
        }
    }

    /** Un jugador suelto (no en una nave); true si lo ha movido. */
    public static boolean tickPlayer(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        MinecraftServer server = player.server;
        if (level.dimension() == CUDimensions.DEEP_SPACE) {
            Landing landing = landingFor(server, player.position(), SpaceLayout.time(level));
            ServerLevel planets = server.getLevel(CUDimensions.PLANETS);
            if (landing != null && planets != null) {
                move(player, planets, landing.pos(), TransitionEffectPayload.REENTRY);
                return true;
            }
            return false;
        }
        if (level.dimension() == CUDimensions.PLANETS && player.getY() >= exitY() && !LandingLock.playerMustLand(player)) {
            ServerLevel deep = server.getLevel(CUDimensions.DEEP_SPACE);
            Vec3 orbit = deep != null ? orbitFor(server, player.getX(), player.getZ(), SpaceLayout.time(deep)) : null;
            if (orbit != null) {
                move(player, deep, orbit, TransitionEffectPayload.EXIT);
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- del globo al mapa y al revés

    private record Landing(Planet planet, Vec3 pos) {}

    /** Si {@code pos} (espacio profundo) está a punto de tocar un planeta con suelo: dónde aparece en su mapa. */
    private static Landing landingFor(MinecraftServer server, Vec3 pos, double time) {
        GeneratedSystem system = StarCells.systemAt(server, pos.x, pos.z);
        if (system == null) {
            return null;
        }
        for (SolarSystem.Body body : system.bodies()) {
            Planet planet = system.planet(body);
            if (planet == null || !planet.landable()) {
                continue;
            }
            Vec3 center = system.position(body, time);
            if (pos.distanceTo(center) >= body.radius() + ENTRY) {
                continue;
            }
            int tile = PlanetTiles.assign(server, planet);
            if (tile < 0) {
                return null;
            }
            PlanetSurface surface = PlanetTiles.surface(planet);
            Vec3 rel = pos.subtract(center);
            Quaterniond q = SolarSystem.orientation(body, time, true, 0.0);
            Vector3d local = new Quaterniond(q).conjugate().transform(new Vector3d(rel.x, rel.y, rel.z));
            double[] latLon = SolarSystem.latLon(local);
            double x = surface.x(latLon[1]) + PlanetTiles.centerX(tile);
            double z = surface.z(latLon[0]) + PlanetTiles.centerZ(tile);
            double ground = GeneratedPlanetsGenerator.groundY(x, z);
            double y = Math.min(exitY() - ARRIVAL_BELOW_EXIT, (Double.isNaN(ground) ? 0.0 : ground) + ARRIVAL_ABOVE_GROUND);
            CreateUniversal.LOGGER.info("Bajada a {}: lat {}°, lon {}°", planet.displayName(), Math.round(Math.toDegrees(latLon[0])),
                    Math.round(Math.toDegrees(latLon[1])));
            return new Landing(planet, new Vec3(x, y, z));
        }
        return null;
    }

    /** Punto del espacio profundo en órbita sobre un sitio del mapa de un planeta, o null si ahí no hay planeta. */
    private static Vec3 orbitFor(MinecraftServer server, double x, double z, double time) {
        Planet planet = PlanetTiles.planetAt(false, x, z);
        if (planet == null) {
            return null;
        }
        int cell = StarCells.assign(server, planet.star());
        if (cell < 0) {
            return null;
        }
        Vec3 cellCenter = StarCells.center(cell);
        GeneratedSystem system = StarCells.systemAt(server, cellCenter.x, cellCenter.z);
        SolarSystem.Body body = system != null ? system.get(GeneratedSystem.planetId(planet)) : null;
        if (body == null) {
            return null;
        }
        int tile = PlanetTiles.tileAt(x, z);
        PlanetSurface surface = PlanetTiles.surface(planet);
        double lat = surface.latitude(z - PlanetTiles.centerZ(tile));
        double lon = surface.longitude(x - PlanetTiles.centerX(tile));
        Quaterniond q = SolarSystem.orientation(body, time, true, 0.0);
        Vector3d dir = q.transform(SolarSystem.surfacePoint(lat, lon));
        double r = body.radius() + ENTRY + SPACE_MARGIN;
        return system.position(body, time).add(dir.x * r, dir.y * r, dir.z * r);
    }

    /** Nueva x, z y giro (grados) si (x, z) se ha salido del mapa de su planeta; null si sigue dentro o no hay planeta. */
    static double[] wrap(double x, double z) {
        Planet planet = PlanetTiles.planetAt(false, x, z);
        if (planet == null) {
            return null;
        }
        int tile = PlanetTiles.tileAt(x, z);
        PlanetSurface surface = PlanetTiles.surface(planet);
        double cx = PlanetTiles.centerX(tile);
        double cz = PlanetTiles.centerZ(tile);
        double lx = x - cx;
        double lz = z - cz;
        double hw = surface.halfWidth();
        double hh = surface.halfHeight();
        double turn = 0.0;
        boolean moved = false;
        if (lz < -hh || lz > hh) {
            lz = lz < -hh ? -2.0 * hh - lz : 2.0 * hh - lz;
            lx += hw;
            turn = 180.0;
            moved = true;
        }
        if (lx > hw || lx < -hw) {
            lx = lx - 2.0 * hw * Math.floor((lx + hw) / (2.0 * hw));
            moved = true;
        }
        return moved ? new double[] {lx + cx, lz + cz, turn} : null;
    }

    private static int exitY() {
        return 1500;
    }

    // ---------------------------------------------------------------- utilidades

    private static void move(ServerPlayer player, ServerLevel target, Vec3 pos, int effect) {
        CreateUniversal.LOGGER.info("{} pasa de {} a {} en {}", player.getScoreboardName(), player.level().dimension().location(),
                target.dimension().location(), pos);
        Vec3 motion = player.getDeltaMovement();
        SpaceGate.travel(() -> player.changeDimension(new DimensionTransition(target, pos, motion, player.getYRot(), player.getXRot(),
                DimensionTransition.DO_NOTHING)));
        PacketDistributor.sendToPlayer(player, new TransitionEffectPayload(effect));
    }

    private static List<ServerSubLevel> roots(ServerLevel level, Predicate<ServerSubLevel> test) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        List<ServerSubLevel> result = new ArrayList<>();
        if (container == null) {
            return result;
        }
        Set<UUID> taken = new HashSet<>();
        for (ServerSubLevel ship : new ArrayList<>(container.getAllSubLevels())) {
            if (ship.isRemoved() || taken.contains(ship.getUniqueId()) || Moonlets.isMoonlet(ship) || !test.test(ship)) {
                continue;
            }
            List<ServerSubLevel> group = ShipGroup.of(ship);
            group.forEach(s -> taken.add(s.getUniqueId()));
            if (ShipGroup.settled(group, level)) {
                result.add(ship);
            }
        }
        return result;
    }

    private static Vec3 centerOf(ServerSubLevel ship) {
        var b = ship.boundingBox();
        return new Vec3((b.minX() + b.maxX()) * 0.5, (b.minY() + b.maxY()) * 0.5, (b.minZ() + b.maxZ()) * 0.5);
    }

    private static void safeTransfer(ServerSubLevel ship, ServerLevel target, Vec3 position) {
        try {
            ShipTransfer.transfer(ship, target, position, new CompoundTag());
        } catch (RuntimeException e) {
            CreateUniversal.LOGGER.error("Fallo al mover la nave {} a {}", ship.getUniqueId(), target.dimension().location(), e);
        }
    }
}
