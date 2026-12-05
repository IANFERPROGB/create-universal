package dev.createuniversal.registry;

import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import dev.createuniversal.network.OpenJumpScreenPayload;
import dev.createuniversal.space.galaxy.StarJump;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Motor de crucero (alpha.12.4, D95): eje de Create que lo atraviesa; ver {@link CruiseDriveBlockEntity}.
 *
 * <p>Salto interestelar (1.1.0-alpha.3): clic derecho con un núcleo interestelar lo pone (y devuelve el que hubiera), con
 * células de salto las carga, con la mano vacía abre el mapa de la galaxia y agachado con la mano vacía saca el núcleo
 * (o, sin núcleo, las células).
 */
public class CruiseDriveBlock extends RotatedPillarKineticBlock implements IBE<CruiseDriveBlockEntity> {
    public CruiseDriveBlock(Properties properties) {
        super(properties);
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.getValue(AXIS);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(AXIS);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        int tier = CUMachines.coreTier(stack);
        if (tier > 0) {
            if (!level.isClientSide) {
                withBlockEntityDo(level, pos, be -> {
                    ItemStack old = be.swapCore(tier);
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    if (!old.isEmpty()) {
                        player.getInventory().placeItemBackInInventory(old);
                    }
                    player.displayClientMessage(Component.translatable("create_universal.jump.core_installed", tier,
                            (int) StarJump.rangeLy(tier)), true);
                });
                level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.0F, 1.2F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (stack.is(CUMachines.JUMP_CELL.get())) {
            if (!level.isClientSide) {
                withBlockEntityDo(level, pos, be -> {
                    ItemStack rest = be.fuel().insertItem(0, stack.copy(), false);
                    if (!player.getAbilities().instabuild) {
                        stack.setCount(rest.getCount());
                    }
                    player.displayClientMessage(Component.translatable("create_universal.jump.cells", be.cells()), true);
                });
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 1.0F, 0.8F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // Con algo en la mano (la llave inglesa de Create, por ejemplo) se deja hacer a ese objeto.
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        CruiseDriveBlockEntity be = getBlockEntity(level, pos);
        if (be == null) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            ItemStack out = be.coreTier() > 0 ? be.swapCore(0) : be.fuel().extractItem(0, 64, false);
            if (!out.isEmpty()) {
                player.getInventory().placeItemBackInInventory(out);
                level.playSound(null, pos, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.BLOCKS, 1.0F, 0.8F);
            }
            return InteractionResult.CONSUME;
        }
        if (be.coreTier() <= 0) {
            player.displayClientMessage(Component.translatable("create_universal.jump.no_core"), true);
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer sp && level instanceof ServerLevel server) {
            var ship = dev.ryanhcode.sable.Sable.HELPER.getContaining(level, pos);
            Vec3 where = ship != null ? ship.logicalPose().transformPosition(Vec3.atCenterOf(pos)) : Vec3.atCenterOf(pos);
            StarJump.Origin origin = StarJump.origin(server, where);
            PacketDistributor.sendToPlayer(sp, new OpenJumpScreenPayload(pos, be.coreTier(), be.cells(),
                    origin == null ? "" : origin.key(), origin == null ? 0 : origin.x(), origin == null ? 0 : origin.y(),
                    origin == null ? 0 : origin.z()));
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public Class<CruiseDriveBlockEntity> getBlockEntityClass() {
        return CruiseDriveBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CruiseDriveBlockEntity> getBlockEntityType() {
        return CUMachines.CRUISE_DRIVE_BE.get();
    }
}
