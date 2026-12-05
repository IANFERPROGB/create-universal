package dev.createuniversal.client.galaxy;

import dev.createuniversal.client.ui.CUTheme;
import dev.createuniversal.network.JumpRequestPayload;
import dev.createuniversal.network.OpenJumpScreenPayload;
import dev.createuniversal.registry.CruiseDriveBlockEntity;
import dev.createuniversal.space.galaxy.ClientGalaxy;
import dev.createuniversal.space.galaxy.Galaxy;
import dev.createuniversal.space.galaxy.Planet;
import dev.createuniversal.space.galaxy.Star;
import dev.createuniversal.space.galaxy.StarJump;
import dev.createuniversal.space.galaxy.StarType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * El mapa de la galaxia del Motor de crucero (1.1.0-alpha.3): las estrellas vistas desde arriba (X hacia el este, Z hacia
 * el sur, en años luz) como en una carta celeste antigua, con su color, el círculo de alcance del núcleo y el Sol. Se
 * arrastra para moverlo y la rueda acerca o aleja. Al elegir una estrella, en la ficha de pergamino salen sus datos, sus
 * planetas y lo que costaría el salto.
 *
 * <p>Todo se pinta en {@link #renderBackground}: Minecraft difumina lo que haya debajo del fondo, y si se pintaba antes
 * quedaba borroso.
 */
public class GalaxyScreen extends Screen {
    private static final int PANEL = 200;
    private static final double MAX_VIEW_LY = 90.0;

    private final OpenJumpScreenPayload info;
    private final double range;
    private double centerX;
    private double centerZ;
    private double pixelsPerLy;
    private List<Star> stars = new ArrayList<>();
    private double loadedX = Double.NaN;
    private double loadedZ;
    private double loadedRadius;
    private Star selected;
    private boolean selectedSol;
    private Star hover;
    private Button jumpButton;
    private boolean dragging;

    public static void open(OpenJumpScreenPayload payload) {
        Minecraft.getInstance().setScreen(new GalaxyScreen(payload));
    }

    private GalaxyScreen(OpenJumpScreenPayload info) {
        super(Component.translatable("create_universal.jump.screen.title"));
        this.info = info;
        this.range = StarJump.rangeLy(info.tier());
        this.centerX = info.x();
        this.centerZ = info.z();
    }

    @Override
    protected void init() {
        pixelsPerLy = Math.max(2.0, ((height - 40) * 0.5) / (range * 1.25));
        int px = width - PANEL + 12;
        jumpButton = addRenderableWidget(CUTheme.button(Component.translatable("create_universal.jump.screen.jump"), b -> jump(),
                px, height - 56, PANEL - 24, 20));
        addRenderableWidget(CUTheme.button(Component.translatable("gui.done"), b -> onClose(), px, height - 32, PANEL - 24, 20));
        updateButton();
    }

    private int mapWidth() {
        return width - PANEL;
    }

    private double screenX(double ly) {
        return mapWidth() * 0.5 + (ly - centerX) * pixelsPerLy;
    }

    private double screenY(double ly) {
        return height * 0.5 + (ly - centerZ) * pixelsPerLy;
    }

    private void loadStars(Galaxy galaxy) {
        double radius = Math.min(MAX_VIEW_LY, Math.hypot(mapWidth(), height) * 0.5 / pixelsPerLy + 2.0);
        if (!Double.isNaN(loadedX) && Math.hypot(centerX - loadedX, centerZ - loadedZ) < loadedRadius * 0.25
                && Math.abs(radius - loadedRadius) < loadedRadius * 0.25) {
            return;
        }
        loadedX = centerX;
        loadedZ = centerZ;
        loadedRadius = radius;
        // Proyección desde arriba: se cogen las estrellas de una esfera alrededor del centro de la vista.
        stars = galaxy.starsNear(centerX, info.y(), centerZ, radius);
    }

    // ---------------------------------------------------------------- dibujo

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        CUTheme.chart(g, 0, 0, mapWidth(), height);
        Galaxy galaxy = ClientGalaxy.galaxy();
        hover = null;
        if (galaxy != null) {
            loadStars(galaxy);
            g.enableScissor(0, 0, mapWidth(), height);
            drawMap(g, mouseX, mouseY);
            g.disableScissor();
        } else {
            g.drawCenteredString(font, Component.translatable("create_universal.jump.screen.no_data"), mapWidth() / 2, height / 2,
                    CUTheme.CREAM);
        }
        drawPanel(g, galaxy);
        CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.help"), 8, height - 12, 0xFF8C7A9E);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (hover != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(hover.displayName()).withColor(hover.color()));
            lines.add(Component.literal(hover.spectralClass() + "  " + fmt(distanceFromOrigin(hover.x(), hover.y(), hover.z()))
                    + " ly").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    private void drawMap(GuiGraphics g, int mouseX, int mouseY) {
        drawGrid(g);
        boolean known = !info.origin().isEmpty();
        if (known) {
            // Alcance del núcleo: un círculo de verdín, con el borde marcado cada 10°.
            double ox = screenX(info.x());
            double oy = screenY(info.z());
            double r = range * pixelsPerLy;
            dotted(g, ox, oy, r, 0x996FD1B4, 3);
            for (int k = 0; k < 36; k++) {
                double a = Math.PI * 2.0 * k / 36;
                int x = (int) Math.round(ox + Math.cos(a) * r);
                int y = (int) Math.round(oy + Math.sin(a) * r);
                g.fill(x - 1, y - 1, x + 2, y + 2, 0xCC6FD1B4);
            }
        }
        double hoverDist = 6.0;
        for (Star s : stars) {
            double sx = screenX(s.x());
            double sy = screenY(s.z());
            if (sx < -4 || sy < -4 || sx > mapWidth() + 4 || sy > height + 4) {
                continue;
            }
            boolean inRange = known && distanceFromOrigin(s.x(), s.y(), s.z()) <= range;
            boolean small = s.type() == StarType.M || s.type().dwarf();
            int alpha = inRange ? 0xFF000000 : 0x77000000;
            int x = (int) sx;
            int y = (int) sy;
            if (!small) {
                // Un halo suave alrededor de las estrellas grandes.
                g.fill(x - 2, y - 2, x + 3, y + 3, (inRange ? 0x44000000 : 0x22000000) | s.color());
            }
            g.fill(x - 1, y - 1, x + 2, y + 2, alpha | s.color());
            if (!small) {
                g.fill(x, y, x + 1, y + 1, alpha | 0xFFFFFF);
            }
            double d = Math.hypot(mouseX - sx, mouseY - sy);
            if (d < hoverDist && mouseX < mapWidth()) {
                hover = s;
                hoverDist = d;
            }
        }
        // El Sol: el símbolo de siempre, un círculo con un punto.
        int sx = (int) screenX(0.0);
        int sy = (int) screenY(0.0);
        CUTheme.ring(g, sx + 0.5, sy + 0.5, 4, CUTheme.GOLD);
        g.fill(sx, sy, sx + 1, sy + 1, CUTheme.GOLD);
        g.drawString(font, Component.translatable("create_universal.jump.screen.sol"), sx + 7, sy - 4, CUTheme.GOLD, false);
        if (known) {
            CUTheme.reticle(g, (int) screenX(info.x()), (int) screenY(info.z()), 6, CUTheme.VERDIGRIS_LIGHT);
        }
        if (selected != null || selectedSol) {
            double tx = selectedSol ? 0.0 : selected.x();
            double tz = selectedSol ? 0.0 : selected.z();
            if (known) {
                dashed(g, screenX(info.x()), screenY(info.z()), screenX(tx), screenY(tz), 0xCCF0D48C);
            }
            CUTheme.reticle(g, (int) screenX(tx), (int) screenY(tz), 5, CUTheme.VERMILION_LIGHT);
        }
    }

    private void drawPanel(GuiGraphics g, Galaxy galaxy) {
        int x0 = mapWidth();
        CUTheme.parchment(g, x0, 0, width, height);
        int x = x0 + 12;
        int w = PANEL - 24;
        int y = 10;
        CUTheme.plaque(g, font, title, x0 + PANEL / 2, y);
        y += 22;
        CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.core", info.tier(), (int) range), x, y, CUTheme.INK);
        y += 11;
        CUTheme.gauge(g, font, x, y, w - 70, Component.translatable("create_universal.jump.screen.fuel_label"),
                info.fuel() * 100 / CruiseDriveBlockEntity.TANK, CUTheme.AMBER, false);
        y += 11;
        CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.fuel", info.fuel(), CruiseDriveBlockEntity.TANK),
                x, y, CUTheme.INK_SOFT);
        y += 11;
        Component here = info.origin().isEmpty() ? Component.translatable("create_universal.jump.screen.nowhere")
                : StarJump.SOL.equals(info.origin()) ? Component.translatable("create_universal.jump.screen.sol")
                : Component.literal(nameOf(galaxy, info.origin()));
        y += CUTheme.inkWrapped(g, font, Component.translatable("create_universal.jump.screen.here", here), x, y, w, CUTheme.VERDIGRIS);
        y += 4;
        CUTheme.rule(g, x, x + w, y);
        y += 8;
        if (selected == null && !selectedSol) {
            CUTheme.inkWrapped(g, font, Component.translatable("create_universal.jump.screen.pick"), x, y, w, CUTheme.INK_SOFT);
            return;
        }
        double tx = selectedSol ? 0 : selected.x();
        double ty = selectedSol ? 0 : selected.y();
        double tz = selectedSol ? 0 : selected.z();
        double ly = distanceFromOrigin(tx, ty, tz);
        if (selectedSol) {
            CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.sol"), x, y, CUTheme.INK);
            y += 11;
            CUTheme.ink(g, font, "G2 V  5772 K", x, y, CUTheme.INK_SOFT);
            y += 12;
        } else {
            // El nombre, con una muestra del color de la estrella.
            g.fill(x, y + 1, x + 6, y + 7, 0xFF000000 | selected.color());
            g.fill(x, y + 1, x + 6, y + 2, 0x66FFFFFF);
            y += CUTheme.inkWrapped(g, font, Component.literal(selected.displayName()), x + 10, y, w - 10, CUTheme.INK);
            CUTheme.ink(g, font, selected.spectralClass() + "  " + Math.round(selected.temperature()) + " K", x, y + 1, CUTheme.INK_SOFT);
            y += 13;
        }
        int fuel = StarJump.fuelFor(ly);
        boolean inRange = ly <= range;
        CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.distance", fmt(ly)), x, y,
                inRange ? CUTheme.INK : CUTheme.VERMILION);
        y += 11;
        CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.cost", fuel), x, y,
                fuel <= info.fuel() ? CUTheme.INK : CUTheme.VERMILION);
        y += 14;
        if (!selectedSol) {
            List<Planet> planets = galaxy.planets(selected);
            CUTheme.rule(g, x, x + w, y - 4);
            CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.planets", planets.size()), x, y + 2, CUTheme.INK);
            y += 14;
            for (Planet p : planets) {
                if (y > height - 84) {
                    CUTheme.ink(g, font, "…", x, y, CUTheme.INK_SOFT);
                    break;
                }
                g.fill(x, y + 1, x + 5, y + 6, 0xFF000000 | p.soilColor());
                Component kind = Component.translatable("create_universal.galaxy.kind." + p.kind().name().toLowerCase(Locale.ROOT));
                String label = (char) ('b' + p.index()) + "  " + (p.properName() != null ? p.properName() + " · " : "");
                CUTheme.ink(g, font, Component.literal(label).append(kind), x + 9, y, CUTheme.INK);
                y += 10;
                String data = Math.round(p.temperatureCelsius()) + " °C   " + fmt(p.gravity()) + " g";
                CUTheme.ink(g, font, data, x + 9, y, CUTheme.INK_FAINT);
                if (p.breathable()) {
                    CUTheme.ink(g, font, Component.translatable("create_universal.jump.screen.breathable"),
                            x + 9 + font.width(data) + 6, y, CUTheme.VERDIGRIS);
                }
                y += 12;
            }
        }
    }

    private void drawGrid(GuiGraphics g) {
        double step = pixelsPerLy * 10.0 < 25 ? 50.0 : 10.0;
        double left = centerX - mapWidth() * 0.5 / pixelsPerLy;
        double right = centerX + mapWidth() * 0.5 / pixelsPerLy;
        double top = centerZ - height * 0.5 / pixelsPerLy;
        double bottom = centerZ + height * 0.5 / pixelsPerLy;
        for (double v = Math.floor(left / step) * step; v <= right; v += step) {
            int sx = (int) screenX(v);
            g.fill(sx, 0, sx + 1, height, Math.abs(v) < 1e-6 ? CUTheme.GRID_STRONG : CUTheme.GRID);
        }
        for (double v = Math.floor(top / step) * step; v <= bottom; v += step) {
            int sy = (int) screenY(v);
            g.fill(0, sy, mapWidth(), sy + 1, Math.abs(v) < 1e-6 ? CUTheme.GRID_STRONG : CUTheme.GRID);
        }
    }

    private static void dotted(GuiGraphics g, double cx, double cy, double r, int color, int every) {
        int segments = Mth.clamp((int) (r * 0.8), 24, 360);
        for (int i = 0; i < segments; i++) {
            if (i % every == every - 1) {
                continue;
            }
            double a = Math.PI * 2.0 * i / segments;
            int x = (int) Math.round(cx + Math.cos(a) * r);
            int y = (int) Math.round(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void dashed(GuiGraphics g, double x0, double y0, double x1, double y1, int color) {
        int steps = (int) Math.max(1, Math.hypot(x1 - x0, y1 - y0) / 2.0);
        for (int i = 0; i <= steps; i++) {
            if (i % 4 == 3) {
                continue;
            }
            double t = i / (double) steps;
            int x = (int) Math.round(x0 + (x1 - x0) * t);
            int y = (int) Math.round(y0 + (y1 - y0) * t);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private double distanceFromOrigin(double x, double y, double z) {
        double dx = x - info.x();
        double dy = y - info.y();
        double dz = z - info.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static String nameOf(Galaxy galaxy, String key) {
        Star s = galaxy == null ? null : galaxy.star(key);
        return s == null ? key : s.displayName();
    }

    // ---------------------------------------------------------------- acciones

    private void updateButton() {
        if (jumpButton == null) {
            return;
        }
        boolean target = selected != null || selectedSol;
        String key = selectedSol ? StarJump.SOL : selected != null ? selected.key() : null;
        boolean here = key != null && key.equals(info.origin());
        double ly = !target ? 0 : selectedSol ? distanceFromOrigin(0, 0, 0) : distanceFromOrigin(selected.x(), selected.y(), selected.z());
        jumpButton.active = target && !here && !info.origin().isEmpty() && ly <= range && StarJump.fuelFor(ly) <= info.fuel();
    }

    private void jump() {
        String key = selectedSol ? StarJump.SOL : selected != null ? selected.key() : null;
        if (key != null) {
            PacketDistributor.sendToServer(new JumpRequestPayload(info.pos(), key));
            onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (mouseX >= mapWidth()) {
            return false;
        }
        if (button == 0) {
            Star best = null;
            double bestDist = 7.0;
            for (Star s : stars) {
                double d = Math.hypot(mouseX - screenX(s.x()), mouseY - screenY(s.z()));
                if (d < bestDist) {
                    best = s;
                    bestDist = d;
                }
            }
            boolean sol = Math.hypot(mouseX - screenX(0), mouseY - screenY(0)) < Math.min(bestDist, 7.0);
            if (sol || best != null) {
                selectedSol = sol;
                selected = sol ? null : best;
                updateButton();
                return true;
            }
            dragging = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging || (button == 0 && mouseX < mapWidth())) {
            centerX -= dragX / pixelsPerLy;
            centerZ -= dragY / pixelsPerLy;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < mapWidth()) {
            pixelsPerLy = Mth.clamp(pixelsPerLy * (scrollY > 0 ? 1.2 : 1.0 / 1.2), 1.5, 60.0);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }
}
