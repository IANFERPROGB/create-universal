package dev.createuniversal.client;

import dev.createuniversal.CreateUniversal;
import dev.createuniversal.network.ShipSyncPayload;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3d;

import java.util.UUID;

/**
 * Corrige la nave recién llegada de otra dimensión cuando el cliente la ve donde no está (1.1.0-alpha.3.9).
 *
 * <p>Sable interpola la pose de las naves con un estado común a todos los mundos del cliente, y con Immersive Portals hay
 * varios cargados a la vez. Al llegar de un salto, la nave (misma UUID) se interpolaba entre su pose del hiperespacio y la
 * del destino y se quedaba a medio camino: el cliente la veía (y movía al jugador) a cientos de miles de bloques de donde
 * estaba de verdad. Como la nave llega parada, el servidor no mandaba más poses y el error no se corregía: la cámara
 * temblaba y no se podía uno mover ni bajar del asiento hasta que algo movía la nave.
 *
 * <p>Al soltar la nave, el servidor manda su pose ({@link ShipSyncPayload}). Durante unos segundos, si el cliente la ve a
 * más de {@link #MAX_ERROR} bloques de ahí (un error así no es movimiento normal), se vacía el interpolador de esa nave
 * con la pose buena y se lleva al jugador que iba con ella el mismo trecho.
 */
public final class ShipResync {
    private static final double MAX_ERROR = 50.0;
    private static final int WATCH_TICKS = 60;

    private static UUID ship;
    private static Pose3d target;
    private static int ticksLeft;

    private ShipResync() {}

    public static void onSync(ShipSyncPayload p) {
        ship = p.ship();
        target = new Pose3d();
        target.position().set(p.x(), p.y(), p.z());
        target.orientation().set(p.qx(), p.qy(), p.qz(), p.qw());
        ticksLeft = WATCH_TICKS;
        check();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (ship == null) {
            return;
        }
        if (--ticksLeft <= 0) {
            ship = null;
            target = null;
            return;
        }
        check();
    }

    private static void check() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || target == null) {
            return;
        }
        var container = SubLevelContainer.getContainer(mc.level);
        SubLevel s = container != null ? container.getSubLevel(ship) : null;
        if (!(s instanceof ClientSubLevel sub) || sub.isRemoved()) {
            return;
        }
        Vector3d seen = new Vector3d(sub.logicalPose().position());
        Vector3d error = new Vector3d(target.position()).sub(seen);
        if (error.length() <= MAX_ERROR) {
            return;
        }
        // La pose buena, con el resto (punto de giro, escala) como la tiene el cliente.
        Pose3d good = new Pose3d(sub.logicalPose());
        good.position().set(target.position());
        good.orientation().set(target.orientation());
        sub.getInterpolator().buffer.clear();
        sub.getInterpolator().setFirstPoses(good, good);
        sub.logicalPose().set(good);
        sub.updateLastPose();
        // El ancla de gravedad recordaba al jugador respecto a la nave mal colocada: lo devolvería allí.
        ShipGravityAnchor.reset();
        // El jugador que iba con la nave vista mal colocada (de pie; sentado va con su asiento) se lleva el mismo trecho.
        // Si ya estaba donde dice el servidor (lo coloca él durante la espera de llegada), se queda.
        if (!player.isPassenger() && player.position().distanceTo(new Vec3(seen.x, seen.y, seen.z)) < 300.0) {
            player.setPos(player.getX() + error.x, player.getY() + error.y, player.getZ() + error.z);
            player.setDeltaMovement(Vec3.ZERO);
        }
        CreateUniversal.LOGGER.warn("[nave] la nave {} se veía a {} bloques de donde está: corregida", ship, Math.round(error.length()));
    }
}
