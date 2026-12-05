package dev.createuniversal.registry;

import dev.createuniversal.CreateUniversal;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.List;


/**
 * Fluidos del salto interestelar (1.1.0-alpha.3): todo se fabrica en la propia nave con granjas y máquinas de Create,
 * sin nada de los planetas.
 *
 * <ul>
 *   <li><b>Biocombustible:</b> azúcar y alga seca con agua, en la mezcladora con calor (caña de azúcar y algas).</li>
 *   <li><b>Néctar luminoso:</b> bayas luminosas con miel de Create (bayas luminosas y abejas).</li>
 *   <li><b>Combustible de salto:</b> biocombustible y néctar con pepitas de hierro (piedra, grava y lavado), con calor.
 *       Es lo que gasta el Motor de crucero al saltar.</li>
 * </ul>
 */
public final class CUFluids {
    public static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CreateUniversal.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CreateUniversal.MOD_ID);
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateUniversal.MOD_ID);

    /** Un fluido con su tipo, su fuente, su versión que fluye, su bloque y su cubo. */
    public static final class Def {
        public final String name;
        /** Color ARGB con el que se tiñe la textura del agua. */
        public final int tint;
        public final DeferredHolder<FluidType, FluidType> type;
        public final DeferredHolder<Fluid, FlowingFluid> source;
        public final DeferredHolder<Fluid, FlowingFluid> flowing;
        public final DeferredBlock<LiquidBlock> block;
        public final DeferredItem<BucketItem> bucket;
        private BaseFlowingFluid.Properties properties;

        Def(String name, int tint, int light, int density, int viscosity) {
            this.name = name;
            this.tint = tint;
            this.type = TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid_type." + CreateUniversal.MOD_ID + "." + name)
                    .lightLevel(light).density(density).viscosity(viscosity).canSwim(false).canDrown(true)));
            this.source = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(props()));
            this.flowing = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(props()));
            this.block = BLOCKS.register(name, () -> new LiquidBlock(source.get(), BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_LIGHT_BLUE).replaceable().noCollission().strength(100.0F).noLootTable()
                    .liquid().pushReaction(PushReaction.DESTROY).lightLevel(s -> light)));
            this.bucket = CUMachines.ITEMS.register(name + "_bucket",
                    () -> new BucketItem(source.get(), new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
        }

        private BaseFlowingFluid.Properties props() {
            if (properties == null) {
                properties = new BaseFlowingFluid.Properties(type, source, flowing).bucket(bucket).block(() -> block.get())
                        .slopeFindDistance(2).levelDecreasePerBlock(2).tickRate(10);
            }
            return properties;
        }
    }

    public static final List<Def> ALL = new ArrayList<>();
    public static final Def BIOFUEL = add(new Def("biofuel", 0xFFB9A43C, 0, 900, 1200));
    public static final Def GLOW_NECTAR = add(new Def("glow_nectar", 0xFFF2B640, 8, 1300, 2500));
    public static final Def JUMP_FUEL = add(new Def("jump_fuel", 0xFF35DDF5, 12, 800, 800));

    private static Def add(Def def) {
        ALL.add(def);
        return def;
    }

    private CUFluids() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
        FLUIDS.register(modBus);
        BLOCKS.register(modBus);
    }
}
