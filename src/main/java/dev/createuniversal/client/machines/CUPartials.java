package dev.createuniversal.client.machines;

import dev.createuniversal.CreateUniversal;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;

/** Piezas que giran dentro de los bloques de nave (1.1.0-alpha.3.3); modelos de {@code tools/BlockParts.py}. */
public final class CUPartials {
    public static final PartialModel RING_LARGE = part("ring_large");
    public static final PartialModel RING_MEDIUM = part("ring_medium");
    public static final PartialModel RING_SMALL = part("ring_small");
    public static final PartialModel ORB = part("orb");
    public static final PartialModel ORB_SMALL = part("orb_small");
    public static final PartialModel ORB_GLOW = part("orb_glow");
    public static final PartialModel ROTOR = part("rotor");
    public static final PartialModel NEEDLE = part("needle");

    private CUPartials() {}

    private static PartialModel part(String name) {
        return PartialModel.of(CreateUniversal.id("block/parts/" + name));
    }

    /** Se llama al arrancar el cliente: los modelos parciales tienen que existir antes de que se carguen los modelos. */
    public static void init() {
    }
}
