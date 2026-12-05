package dev.createuniversal.client.galaxy;

import dev.createuniversal.network.JumpRequestPayload;
import dev.createuniversal.network.OpenJumpScreenPayload;
import dev.createuniversal.space.galaxy.ClientGalaxy;
import dev.createuniversal.space.galaxy.Galaxy;
import dev.createuniversal.space.galaxy.Planet;
import dev.createuniversal.space.galaxy.Star;
import dev.createuniversal.space.galaxy.StarJump;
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
 * el sur, en años luz), con su color, el círculo de alcance del núcleo y el Sol. Se arrastra para moverlo y la rueda
 * acerca o aleja. Al elegir una estrella, a la derecha salen sus datos, sus planetas y lo que costaría el salto.
 */
public class GalaxyScreen extends Screen {
    private static final int PANEL = 190;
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
        int mapHeight = height - 40;
        pixelsPerLy = Math.max(2.0, (mapHeight * 0.5) / (range * 1.25));
        int px = width - PANEL + 10;
        jumpButton = addRenderableWidget(Button.builder(Component.translatable("create_universal.jump.screen.jump"), b -> jump())
                .bounds(px, height - 52, PANEL - 20, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(px, height - 28, PANEL - 20, 20).build());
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

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0xF0060912);
        Galaxy galaxy = ClientGalaxy.galaxy();
        if (galaxy == null) {
            g.drawCenteredString(font, Component.translatable("create_universal.jump.screen.no_data"), width / 2, height / 2, 0xFFAAAAAA);
            super.render(g, mouseX, mouseY, partialTick);
            return;
        }
        loadStars(galaxy);
        g.enableScissor(0, 0, mapWidth(), height);
        drawGrid(g);
        boolean known = !info.origin().isEmpty();
        if (known) {
            drawCircle(g, screenX(info.x()), screenY(info.z()), range * pixelsPerLy, 0x5533CCFF);
        }
        Star hover = null;
        double hoverDist = 6.0;
        for (Star s : stars) {
            double sx = screenX(s.x());
            double sy = screenY(s.z());
            if (sx < -4 || sy < -4 || sx > mapWidth() + 4 || sy > height + 4) {
                continue;
            }
            double ly = distanceFromOrigin(s.x(), s.y(), s.z());
            boolean inRange = known && ly <= range;
            int size = s.type() == dev.createuniversal.space.galaxy.StarType.M || s.type().dwarf() ? 1 : 2;
            int color = (inRange ? 0xFF000000 : 0x88000000) | s.color();
            g.fill((int) sx - size, (int) sy - size, (int) sx + size + 1, (int) sy + size + 1, color);
            double d = Math.hypot(mouseX - sx, mouseY - sy);
            if (d < hoverDist && mouseX < mapWidth()) {
                hover = s;
                hoverDist = d;
            }
        }
        // El Sol.
        double solX = screenX(0.0);
        double solY = screenY(0.0);
        g.fill((int) solX - 2, (int) solY - 2, (int) solX + 3, (int) solY + 3, 0xFFFFE27A);
        g.drawString(font, Component.translatable("create_universal.jump.screen.sol"), (int) solX + 5, (int) solY - 4, 0xFFFFE27A);
        if (known) {
            double ox = screenX(info.x());
            double oy = screenY(info.z());
            drawCircle(g, ox, oy, 6.0, 0xFF55FF55);
        }
        if (selected != null || selectedSol) {
            double tx = selectedSol ? 0.0 : selected.x();
            double tz = selectedSol ? 0.0 : selected.z();
            drawCircle(g, screenX(tx), screenY(tz), 5.0, 0xFFFFFFFF);
            if (known) {
                drawLine(g, screenX(info.x()), screenY(info.z()), screenX(tx), screenY(tz), 0x99FFFFFF);
            }
        }
        g.disableScissor();

        if (hover != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(hover.displayName()).withColor(hover.color()));
            lines.add(Component.literal(hover.spectralClass() + "  " + fmt(distanceFromOrigin(hover.x(), hover.y(), hover.z()))
                    + " ly").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
        drawPanel(g, galaxy);
        g.drawString(font, Component.translatable("create_universal.jump.screen.help"), 6, height - 12, 0xFF667788);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawPanel(GuiGraphics g, Galaxy galaxy) {
        int x0 = mapWidth();
        g.fill(x0, 0, width, height, 0xFF0D1320);
        g.fill(x0, 0, x0 + 1, height, 0xFF2A3550);
        int x = x0 + 10;
        int y = 10;
        g.drawString(font, title, x, y, 0xFFFFFFFF);
        y += 14;
        g.drawString(font, Component.translatable("create_universal.jump.screen.core", info.tier(), (int) range), x, y, 0xFF88AACC);
        y += 11;
        g.drawString(font, Component.translatable("create_universal.jump.screen.fuel", info.fuel(),
                dev.createuniversal.registry.CruiseDriveBlockEntity.TANK), x, y, 0xFF88AACC);
        y += 11;
        Component here = info.origin().isEmpty() ? Component.translatable("create_universal.jump.screen.nowhere")
                : StarJump.SOL.equals(info.origin()) ? Component.translatable("create_universal.jump.screen.sol")
                : Component.literal(nameOf(galaxy, info.origin()));
        g.drawString(font, Component.translatable("create_universal.jump.screen.here", here), x, y, 0xFF88AACC);
        y += 18;
        if (selected == null && !selectedSol) {
            g.drawWordWrap(font, Component.translatable("create_universal.jump.screen.pick"), x, y, PANEL - 20, 0xFF99AABB);
            return;
        }
        double tx = selectedSol ? 0 : selected.x();
        double ty = selectedSol ? 0 : selected.y();
        double tz = selectedSol ? 0 : selected.z();
        double ly = distanceFromOrigin(tx, ty, tz);
        if (selectedSol) {
            g.drawString(font, Component.translatable("create_universal.jump.screen.sol"), x, y, 0xFFFFE27A);
            y += 12;
            g.drawString(font, Component.literal("G2 V"), x, y, 0xFFAAAAAA);
            y += 11;
        } else {
            g.drawWordWrap(font, Component.literal(selected.displayName()), x, y, PANEL - 20, 0xFF000000 | selected.color());
            y += 12 * Math.max(1, font.split(Component.literal(selected.displayName()), PANEL - 20).size());
            g.drawString(font, Component.literal(selected.spectralClass() + "  " + Math.round(selected.temperature()) + " K"), x, y, 0xFFAAAAAA);
            y += 11;
        }
        int fuel = StarJump.fuelFor(ly);
        boolean inRange = ly <= range;
        g.drawString(font, Component.translatable("create_universal.jump.screen.distance", fmt(ly)), x, y,
                inRange ? 0xFFCCDDEE : 0xFFFF6666);
        y += 11;
        g.drawString(font, Component.translatable("create_universal.jump.screen.cost", fuel), x, y,
                fuel <= info.fuel() ? 0xFFCCDDEE : 0xFFFF6666);
        y += 16;
        if (!selectedSol) {
            List<Planet> planets = galaxy.planets(selected);
            g.drawString(font, Component.translatable("create_universal.jump.screen.planets", planets.size()), x, y, 0xFFFFFFFF);
            y += 12;
            for (Planet p : planets) {
                if (y > height - 70) {
                    g.drawString(font, Component.literal("..."), x, y, 0xFF778899);
                    break;
                }
                Component kind = Component.translatable("create_universal.galaxy.kind." + p.kind().name().toLowerCase(Locale.ROOT));
                String label = (char) ('b' + p.index()) + " " + (p.properName() != null ? p.properName() + " " : "");
                g.drawString(font, Component.literal(label).append(kind), x, y, 0xFF000000 | p.soilColor() | 0x404040);
                y += 10;
                String data = Math.round(p.temperatureCelsius()) + " °C  " + fmt(p.gravity()) + " g"
                        + (p.breathable() ? "  ✔" : "");
                g.drawString(font, Component.literal("   " + data), x, y, p.breathable() ? 0xFF66FF88 : 0xFF8899AA);
                y += 11;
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
            g.fill(sx, 0, sx + 1, height, 0x14FFFFFF);
        }
        for (double v = Math.floor(top / step) * step; v <= bottom; v += step) {
            int sy = (int) screenY(v);
            g.fill(0, sy, mapWidth(), sy + 1, 0x14FFFFFF);
        }
    }

    private static void drawCircle(GuiGraphics g, double cx, double cy, double r, int color) {
        int segments = Mth.clamp((int) (r * 0.8), 24, 360);
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2.0 * i / segments;
            int x = (int) Math.round(cx + Math.cos(a) * r);
            int y = (int) Math.round(cy + Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void drawLine(GuiGraphics g, double x0, double y0, double x1, double y1, int color) {
        int steps = (int) Math.max(1, Math.hypot(x1 - x0, y1 - y0) / 2.0);
        for (int i = 0; i <= steps; i++) {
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
        Star s = galaxy.star(key);
        return s == null ? key : s.displayName();
    }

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
