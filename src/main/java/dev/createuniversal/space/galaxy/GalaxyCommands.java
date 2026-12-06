package dev.createuniversal.space.galaxy;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.SolarSystem;
import dev.createuniversal.space.SpaceGate;
import dev.createuniversal.space.SpaceLayout;
import net.minecraft.ChatFormatting;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.List;
import java.util.Locale;

/**
 * Comandos para mirar la galaxia generada (operador):
 * <ul>
 *   <li>{@code /cu galaxy near [años luz]}: las estrellas más cercanas al Sol.</li>
 *   <li>{@code /cu galaxy system <estrella>}: la estrella y sus planetas, con todos sus rasgos.</li>
 *   <li>{@code /cu galaxy go <estrella> [n]}: viaja a ese sistema (al borde, o junto a su planeta n).</li>
 *   <li>{@code /cu galaxy home}: vuelve al sistema solar.</li>
 * </ul>
 */
public final class GalaxyCommands {
    private static final int MAX_LISTED = 25;

    private GalaxyCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        for (String root : new String[] {"cu", "createuniversal"}) {
            event.getDispatcher().register(Commands.literal(root).requires(s -> s.hasPermission(2))
                    .then(Commands.literal("galaxy")
                            .then(Commands.literal("near")
                                    .executes(c -> near(c, 15.0))
                                    .then(Commands.argument("lightyears", DoubleArgumentType.doubleArg(1.0, 200.0))
                                            .executes(c -> near(c, DoubleArgumentType.getDouble(c, "lightyears")))))
                            .then(Commands.literal("system")
                                    .then(Commands.argument("star", StringArgumentType.word())
                                            .executes(GalaxyCommands::system)))
                            .then(Commands.literal("go")
                                    .then(Commands.argument("star", StringArgumentType.word())
                                            .executes(c -> go(c, -1))
                                            .then(Commands.argument("planet", IntegerArgumentType.integer(1, 9))
                                                    .executes(c -> go(c, IntegerArgumentType.getInteger(c, "planet") - 1)))))
                            .then(Commands.literal("land")
                                    .then(Commands.argument("star", StringArgumentType.word())
                                            .then(Commands.argument("planet", IntegerArgumentType.integer(1, 9))
                                                    .executes(c -> { LAND.set(true); try { return go(c, IntegerArgumentType.getInteger(c, "planet") - 1); } finally { LAND.set(false); } }))))
                            .then(Commands.literal("home").executes(GalaxyCommands::home))
                            .then(Commands.literal("hyperjump")
                                    .then(Commands.argument("star", StringArgumentType.word())
                                            .executes(GalaxyCommands::hyperjump)))));
        }
    }

    /**
     * {@code /cu galaxy go <estrella> [n]}: al espacio profundo, al borde del sistema (como llegará el salto) o junto a
     * su planeta número {@code n} (1 = el más cercano a la estrella), yendo a su velocidad.
     */
    /** {@code /cu galaxy land <estrella> <n>}: como {@code go} con planeta, pero ya a punto de bajar a él. */
    private static final ThreadLocal<Boolean> LAND = ThreadLocal.withInitial(() -> false);

    private static int go(CommandContext<CommandSourceStack> c, int planetIndex) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        MinecraftServer server = c.getSource().getServer();
        String key = StringArgumentType.getString(c, "star").toLowerCase(Locale.ROOT);
        Star star = galaxy(c.getSource()).star(key);
        ServerLevel deep = server.getLevel(CUDimensions.DEEP_SPACE);
        if (star == null || deep == null) {
            c.getSource().sendFailure(Component.translatable("create_universal.galaxy.unknown_star", key));
            return 0;
        }
        int cell = StarCells.assign(server, star);
        if (cell < 0) {
            c.getSource().sendFailure(Component.translatable("create_universal.galaxy.no_cells"));
            return 0;
        }
        Vec3 cellCenter = StarCells.center(cell);
        GeneratedSystem system = StarCells.systemAt(server, cellCenter.x, cellCenter.z);
        double time = SpaceLayout.time(deep);
        Vec3 starPos = system.position(system.sun(), time);
        Vec3 target;
        Vec3 look;
        Vec3 motion = Vec3.ZERO;
        List<SolarSystem.Body> bodies = system.bodies();
        if (planetIndex >= 0 && planetIndex + 1 < bodies.size()) {
            SolarSystem.Body body = bodies.get(planetIndex + 1);
            Vec3 center = system.position(body, time);
            Vec3 toStar = starPos.subtract(center).normalize();
            double a = Math.toRadians(40.0);
            Vec3 dir = new Vec3(toStar.x * Math.cos(a) - toStar.z * Math.sin(a), 0.25,
                    toStar.x * Math.sin(a) + toStar.z * Math.cos(a)).normalize();
            // Con {@code land} (1.1.0-alpha.4), justo dentro de la altura de entrada: se baja a su superficie al momento.
            target = center.add(dir.scale(LAND.get() ? body.radius() + 30.0 : Math.max(body.radius() * 3.2, body.radius() + 400.0)));
            look = center.subtract(target);
            motion = system.position(body, time + 1.0).subtract(system.position(body, time - 1.0)).scale(0.5);
        } else {
            target = starPos.add(new Vec3(1.0, 0.08, 0.3).normalize().scale(system.outerRadius() * 1.05));
            look = starPos.subtract(target);
        }
        if (LAND.get()) {
            // Con una nave a menos de 64 bloques (1.1.0-alpha.5), va la nave entera con quien lleve a bordo: así se prueba
            // también la bajada de las naves.
            net.minecraft.server.level.ServerLevel here = player.serverLevel();
            var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(here);
            dev.ryanhcode.sable.sublevel.ServerSubLevel ship = null;
            double best = 64.0;
            if (container != null) {
                for (dev.ryanhcode.sable.sublevel.ServerSubLevel s : container.getAllSubLevels()) {
                    double d = StarJump.center(s).distanceTo(player.position());
                    if (!s.isRemoved() && d < best) {
                        ship = s;
                        best = d;
                    }
                }
            }
            if (ship != null && dev.createuniversal.space.ShipTransfer.transfer(ship, deep, target, new net.minecraft.nbt.CompoundTag(),
                    dev.createuniversal.network.TransitionEffectPayload.JUMP, true)) {
                c.getSource().sendSuccess(() -> Component.translatable("create_universal.galaxy.arrived", star.displayName(),
                        fmt(star.distanceLy(), 2)), false);
                return 1;
            }
        }
        if (player.isPassenger()) {
            player.stopRiding();
        }
        Vec3 finalMotion = motion;
        SpaceGate.travel(() -> player.changeDimension(new DimensionTransition(deep, target, finalMotion, yaw(look), pitch(look),
                DimensionTransition.DO_NOTHING)));
        player.setDeltaMovement(motion);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        c.getSource().sendSuccess(() -> Component.translatable("create_universal.galaxy.arrived", star.displayName(),
                fmt(star.distanceLy(), 2)), false);
        return 1;
    }

    /** {@code /cu galaxy home}: de vuelta al sistema solar, en órbita baja de la Tierra. */
    /**
     * {@code /cu galaxy hyperjump <estrella>} (1.1.0-alpha.3.6): la nave más cercana (a menos de 1000 bloques) hace el salto
     * entero, con su arranque, el hiperespacio y la llegada, sin motor, carga ni combustible, y quien lo pide va a bordo.
     * Para probar y para operadores.
     */
    private static int hyperjump(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer player = c.getSource().getPlayerOrException();
        net.minecraft.server.level.ServerLevel level = player.serverLevel();
        String target = StringArgumentType.getString(c, "star").toLowerCase(java.util.Locale.ROOT);
        var container = dev.ryanhcode.sable.api.sublevel.SubLevelContainer.getContainer(level);
        dev.ryanhcode.sable.sublevel.ServerSubLevel best = null;
        double bestDist = Double.MAX_VALUE;
        if (container != null) {
            for (dev.ryanhcode.sable.sublevel.ServerSubLevel ship : container.getAllSubLevels()) {
                double d = StarJump.center(ship).distanceTo(player.position());
                if (!ship.isRemoved() && d < bestDist) {
                    best = ship;
                    bestDist = d;
                }
            }
        }
        if (best == null || bestDist > 1000.0) {
            MutableComponent msg = Component.translatable("create_universal.jump.not_on_ship");
            if (best != null) {
                net.minecraft.world.phys.Vec3 at = StarJump.center(best);
                msg.append(String.format(java.util.Locale.ROOT, " (%.0f %.0f %.0f, %.0f)", at.x, at.y, at.z, bestDist));
            }
            c.getSource().sendFailure(msg);
            return 0;
        }
        Component problem = StarJump.commandJump(level, best, target, player);
        if (problem != null) {
            c.getSource().sendFailure(problem);
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.translatable("create_universal.jump.charging", StarJump.name(level.getServer(), target), 1), false);
        return 1;
    }

    private static int home(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer player = c.getSource().getPlayerOrException();
        ServerLevel space = c.getSource().getServer().getLevel(CUDimensions.SPACE);
        if (space == null) {
            return 0;
        }
        double time = SpaceLayout.time(space);
        Vec3 target = SpaceLayout.arrivalPoint(time).add(0, 30, 0);
        Vec3 motion = SpaceLayout.earthVelocity(time).scale(1.0 / 20.0);
        if (player.isPassenger()) {
            player.stopRiding();
        }
        SpaceGate.travel(() -> player.changeDimension(new DimensionTransition(space, target, motion, player.getYRot(), 30.0F,
                DimensionTransition.DO_NOTHING)));
        player.setDeltaMovement(motion);
        player.connection.send(new ClientboundSetEntityMotionPacket(player));
        c.getSource().sendSuccess(() -> Component.translatable("create_universal.galaxy.home"), false);
        return 1;
    }

    private static float yaw(Vec3 v) {
        return (float) (Math.toDegrees(Math.atan2(v.z, v.x)) - 90.0);
    }

    private static float pitch(Vec3 v) {
        return (float) -Math.toDegrees(Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)));
    }

    public static Galaxy galaxy(CommandSourceStack source) {
        return Galaxy.of(source.getServer().overworld().getSeed());
    }

    private static int near(CommandContext<CommandSourceStack> c, double radius) {
        List<Star> stars = galaxy(c.getSource()).starsNear(0.0, 0.0, 0.0, radius);
        c.getSource().sendSuccess(() -> Component.translatable("create_universal.galaxy.near", stars.size(),
                fmt(radius, 0)), false);
        for (int i = 0; i < Math.min(MAX_LISTED, stars.size()); i++) {
            Star s = stars.get(i);
            int planets = galaxy(c.getSource()).planets(s).size();
            MutableComponent line = Component.literal(" " + s.key() + " ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.literal(s.displayName()).withStyle(Style.EMPTY.withColor(TextColor.fromRgb(s.color()))))
                    .append(Component.literal("  " + s.spectralClass() + "  ").withStyle(ChatFormatting.GRAY))
                    .append(Component.translatable("create_universal.galaxy.star_line", fmt(s.distanceLy(), 2), planets));
            c.getSource().sendSuccess(() -> line, false);
        }
        return stars.size();
    }

    private static int system(CommandContext<CommandSourceStack> c) {
        String key = StringArgumentType.getString(c, "star").toLowerCase(Locale.ROOT);
        Galaxy galaxy = galaxy(c.getSource());
        Star s = galaxy.star(key);
        if (s == null) {
            c.getSource().sendFailure(Component.translatable("create_universal.galaxy.unknown_star", key));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal(s.displayName())
                .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(s.color())).withBold(true))
                .append(Component.translatable("create_universal.galaxy.star_info", s.spectralClass(), fmt(s.distanceLy(), 2),
                        fmt(s.temperature(), 0), fmt(s.mass(), 2), fmt(s.luminosity(), 4)).withStyle(Style.EMPTY.withBold(false))), false);
        List<Planet> planets = galaxy.planets(s);
        if (planets.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.translatable("create_universal.galaxy.no_planets"), false);
        }
        for (Planet p : planets) {
            MutableComponent line = Component.literal(" " + p.displayName() + ": ").withStyle(ChatFormatting.WHITE)
                    .append(Component.translatable("create_universal.galaxy.kind." + p.kind().name().toLowerCase(Locale.ROOT))
                            .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(p.soilColor()))))
                    .append(Component.translatable("create_universal.galaxy.planet_info", fmt(p.orbitAu(), 3),
                            fmt(p.gravity(), 2), fmt(p.temperatureCelsius(), 0),
                            Component.translatable("create_universal.galaxy.atmosphere." + p.atmosphere().name().toLowerCase(Locale.ROOT)),
                            fmt(p.pressure(), 3)).withStyle(ChatFormatting.GRAY));
            for (Planet.Hazard h : p.hazards()) {
                line.append(Component.literal(" "))
                        .append(Component.translatable("create_universal.galaxy.hazard." + h.name().toLowerCase(Locale.ROOT))
                                .withStyle(ChatFormatting.RED));
            }
            c.getSource().sendSuccess(() -> line, false);
        }
        return planets.size();
    }

    private static String fmt(double value, int decimals) {
        return String.format(Locale.ROOT, "%." + decimals + "f", value);
    }
}
