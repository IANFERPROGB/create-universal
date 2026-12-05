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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.List;
import java.util.Locale;

/**
 * Motor de crucero (alpha.12.4, D95): con al menos 128 RPM, en el espacio y lejos de astros y campos de rocas, los
 * propulsores de su nave empujan ×4 ({@link CruiseDrives}). Gasta 64 SU por RPM (8.192 SU a 128 RPM).
 *
 * <p>Con un núcleo interestelar (1.1.0-alpha.3) también salta a otras estrellas ({@link StarJump}): el núcleo se pone con
 * clic derecho, las células de salto entran por clic derecho o por embudos y tolvas (un hueco de 64).
 */
public class CruiseDriveBlockEntity extends KineticBlockEntity {
    public static final float MIN_RPM = 128.0F;

    public enum Status { NOT_ON_SHIP, NOT_IN_SPACE, TOO_SLOW, NEAR, ACTIVE }

    private Status status = Status.NOT_ON_SHIP;
    private int timer;
    private int coreTier;
    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(CUMachines.JUMP_CELL.get());
        }

        @Override
        protected void onContentsChanged(int slot) {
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

    public IItemHandler fuel() {
        return fuel;
    }

    public int cells() {
        return fuel.getStackInSlot(0).getCount();
    }

    public void useCells(int n) {
        fuel.extractItem(0, n, false);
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
        return jumpTarget == null ? 0.0F : jumpCharge / (float) StarJump.CHARGE_TICKS;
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
            if (!StarJump.tick(this, jumpTarget, ++jumpCharge)) {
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
            Containers.dropItemStack(level, c.x, c.y, c.z, fuel.getStackInSlot(0).copy());
            coreTier = 0;
            fuel.setStackInSlot(0, ItemStack.EMPTY);
        }
    }

    @Override
    protected void write(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("Core", coreTier);
        tag.put("Fuel", fuel.serializeNBT(registries));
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
            fuel.deserializeNBT(registries, tag.getCompound("Fuel"));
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
                    (int) StarJump.rangeLy(coreTier), cells())).withStyle(ChatFormatting.GRAY));
            if (clientCharge > 0.0F) {
                tooltip.add(Component.literal("    ").append(Component.translatable("create_universal.jump.goggles.charging",
                        Math.round(clientCharge * 100))).withStyle(ChatFormatting.AQUA));
            }
        }
        return true;
    }
}
