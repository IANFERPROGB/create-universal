package dev.createuniversal.space.galaxy;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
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
                                            .executes(GalaxyCommands::system)))));
        }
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
