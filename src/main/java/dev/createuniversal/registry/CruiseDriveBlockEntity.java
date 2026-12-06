package dev.createuniversal.registry;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.createuniversal.space.CUDimensions;
import dev.createuniversal.space.CruiseDrives;
import dev.createuniversal.space.FastTravelChunks;
import dev.createuniversal.space.SpaceLayout;
import dev.createuniversal.space.galaxy.StarJump;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Locale;

/**
 * Motor de crucero (alpha.12.4, D95): con al menos 128 RPM, en el espacio y lejos de astros y campos de rocas, los
 * propulsores de su nave empujan ×4 ({@link CruiseDrives}). Gasta 64 SU por RPM (8.192 SU a 128 RPM).
 *
 * <p>Con un núcleo interestelar (1.1.0-alpha.3) también salta a otras estrellas ({@link StarJump}): el núcleo se pone con
 * clic derecho y el combustible de salto llena su depósito de {@link #TANK} mB por tuberías de Create o con cubos.
 */
public class CruiseDriveBlockEntity extends KineticBlockEntity {
    public static final float MIN_RPM = 128.0F;
    /** Depósito de combustible de salto: 8 cubos (80 años luz). */
    public static final int TANK = 8_000;

    public enum Status { NOT_ON_SHIP, NOT_IN_SPACE, TOO_SLOW, NEAR, ACTIVE }

    private Status status = Status.NOT_ON_SHIP;
    private int timer;
    private int coreTier;
    private final FluidTank tank = new FluidTank(TANK, fluid -> fluid.is(CUFluids.JUMP_FUEL.source.get())) {
        @Override
        protected void onContentsChanged() {
            setChanged();
            sendData();
        }
    };
    /** Destino del salto que se está cargando ("sol" o la clave de una estrella), o null. */
    private String jumpTarget;
    private int jumpCharge;

    public CruiseDriveBlockEntity(BlockPos pos, BlockState state) {
        super(CUMachines.CRUISE_DRIVE_BE.get(), pos, state);
    }

    public IFluidHandler tank() {
        return tank;
    }

    /** Combustible de salto que queda, en mB. */
    public int fuel() {
        return tank.getFluidAmount();
    }

    public void useFuel(int mb) {
        tank.drain(mb, IFluidHandler.FluidAction.EXECUTE);
    }

    public int coreTier() {
        return coreTier;
    }

    /** Pone un núcleo y devuelve el que había (o nada). */
    public ItemStack swapCore(int tier) {
        ItemStack old = CUMachines.core(coreTier);
        coreTier = tier;
        jumpTarget = null;
        setChanged();
        sendData();
        return old;
    }

    public boolean charging() {
        return jumpTarget != null;
    }

    public float chargeProgress() {
        if (level != null && level.isClientSide) {
            return clientCharge;
        }
        return jumpTarget == null ? 0.0F : Math.min(1.0F, jumpCharge / (float) StarJump.CHARGE_TICKS);
    }

    public void startJump(String target) {
        jumpTarget = target;
        jumpCharge = 0;
        sendData();
    }

    /** Justo antes de mover la nave: el motor llega al otro lado sin un salto pendiente (si no, saltaría otra vez). */
    public void finishJump() {
        jumpTarget = null;
        jumpCharge = 0;
        setChanged();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        if (jumpTarget != null) {
            StarJump.Result result = StarJump.tick(this, jumpTarget, ++jumpCharge);
            if (result == StarJump.Result.JUMPED) {
                // La nave ya está en el otro sistema con su copia de este bloque: este se ha quedado sin su zona de
                // Sable y no se puede tocar nada (al avisar a los clientes, el juego se cerraba).
                return;
            }
            if (result == StarJump.Result.CANCELLED) {
                jumpTarget = null;
                jumpCharge = 0;
                sendData();
            }
        }
        if (++timer < 5) {
            if (status == Status.ACTIVE) {
                SubLevel ship = Sable.HELPER.getContaining(level, worldPosition);
                if (ship != null) {
                    CruiseDrives.mark(ship, level.getGameTime());
                }
            }
            return;
        }
        timer = 0;
        Status before = status;
        SubLevel ship = Sable.HELPER.getContaining(level, worldPosition);
        if (ship == null) {
            status = Status.NOT_ON_SHIP;
        } else if (!CUDimensions.isSpace(server.dimension())) {
            status = Status.NOT_IN_SPACE;
        } else if (Math.abs(getSpeed()) < MIN_RPM || isOverStressed()) {
            status = Status.TOO_SLOW;
        } else {
            var b = ship.boundingBox();
            Vec3 c = new Vec3((b.minX() + b.maxX()) * 0.5, (b.minY() + b.maxY()) * 0.5, (b.minZ() + b.maxZ()) * 0.5);
            status = FastTravelChunks.nearSomething(server, c, SpaceLayout.time(server)) ? Status.NEAR : Status.ACTIVE;
        }
        if (status == Status.ACTIVE) {
            CruiseDrives.mark(ship, level.getGameTime());
        }
        if (status != before) {
            sendData();
        }
    }

    @Override
    public void destroy() {
        super.destroy();
        if (level != null && !level.isClientSide) {
            Vec3 c = Vec3.atCenterOf(worldPosition);
            Containers.dropItemStack(level, c.x, c.y, c.z, CUMachines.core(coreTier));
            coreTier = 0;
        }
    }

    @Override
    protected void write(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("Core", coreTier);
        tag.put("Fuel", tank.writeToNBT(registries, new net.minecraft.nbt.CompoundTag()));
        if (clientPacket) {
            tag.putString("Status", status.name());
            tag.putFloat("Charge", chargeProgress());
        } else if (jumpTarget != null) {
            tag.putString("JumpTarget", jumpTarget);
            tag.putInt("JumpCharge", jumpCharge);
        }
    }

    @Override
    protected void read(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        coreTier = tag.getInt("Core");
        if (tag.contains("Fuel")) {
            tank.readFromNBT(registries, tag.getCompound("Fuel"));
        }
        if (clientPacket && tag.contains("Status")) {
            try {
                status = Status.valueOf(tag.getString("Status"));
            } catch (IllegalArgumentException ignored) {
            }
            clientCharge = tag.getFloat("Charge");
        } else if (!clientPacket) {
            jumpTarget = tag.contains("JumpTarget") ? tag.getString("JumpTarget") : null;
            jumpCharge = tag.getInt("JumpCharge");
        }
    }

    /** En el cliente: cuánto lleva cargado el salto (0 a 1), para las gafas. */
    private float clientCharge;

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        ChatFormatting color = status == Status.ACTIVE ? ChatFormatting.AQUA : ChatFormatting.GOLD;
        tooltip.add(Component.literal("    ").append(Component.translatable(
                "create_universal.cruise_drive.status." + status.name().toLowerCase(Locale.ROOT), (int) MIN_RPM).withStyle(color)));
        if (coreTier > 0) {
            tooltip.add(Component.literal("    ").append(Component.translatable("create_universal.jump.goggles.core", coreTier,
                    (int) StarJump.rangeLy(coreTier), fuel(), TANK)).withStyle(ChatFormatting.GRAY));
            if (clientCharge > 0.0F) {
                tooltip.add(Component.literal("    ").append(Component.translatable("create_universal.jump.goggles.charging",
                        Math.round(clientCharge * 100))).withStyle(ChatFormatting.AQUA));
            }
        }
        return true;
    }
}
