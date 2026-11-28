package com.kaleidoscopedoll.block;

import com.kaleidoscopedoll.block.entity.DollMachineBlockEntity;
import com.kaleidoscopedoll.datagen.TagItem;
import com.kaleidoscopedoll.init.ModItems;
import com.kaleidoscopedoll.item.GiftBoxItem;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class DollMachineBlock extends DollDirectionalBlock implements EntityBlock {
    private static final VoxelShape SHAPE_UPPER = Block.box(1.0d, 0.0d, 1.0d, 15.0d, 8.0d, 15.0d);
    private static final VoxelShape SHAPE = Block.box(1.0d, 0.0d, 1.0d, 15.0d, 16.0d, 15.0d);
    private static final BooleanProperty LOTTERY_IN_PROGRESS = BooleanProperty.create("lottery_in_progress");
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    public static Properties machineProperties() {
        return Properties.of().ignitedByLava()
                .instrument(NoteBlockInstrument.BASS)
                .sound(SoundType.COPPER)
                .strength(8f, 10f)
                .lightLevel(s -> 2)
                .pushReaction(IMMOVABLE)
                .noOcclusion();
    }

    public DollMachineBlock(Properties properties) {
        super(properties, DollMachineBlock::new);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(LOTTERY_IN_PROGRESS, false)
                .setValue(HALF, DoubleBlockHalf.LOWER));
    }

    public static boolean isRunning(BlockState state) {
        return state.getValue(LOTTERY_IN_PROGRESS);
    }

    public static void registerInteractions() {
        // Sneak-use with a held item bypasses vanilla block interaction.
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            BlockPos pos = hit.getBlockPos();
            BlockState state = world.getBlockState(pos);
            return player.isSecondaryUseActive() && !player.isSpectator() && world.mayInteract(player, pos)
                    && state.getBlock() instanceof DollMachineBlock machine
                    && machine.tryStartLottery(player.getItemInHand(hand), state, world, pos, true)
                    ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return isRunning(state) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos currentPos,
                                     Direction facing, BlockPos facingPos, BlockState facingState, RandomSource random) {
        DoubleBlockHalf blockHalf = state.getValue(HALF);
        if (facing.getAxis() == Direction.Axis.Y && blockHalf == DoubleBlockHalf.LOWER == (facing == Direction.UP)) {
            boolean condition = facingState.is(this) && facingState.getValue(HALF) != blockHalf;
            return condition ? state.setValue(FACING, facingState.getValue(FACING)).setValue(LOTTERY_IN_PROGRESS, facingState.getValue(LOTTERY_IN_PROGRESS)) : Blocks.AIR.defaultBlockState();
        } else {
            boolean condition = blockHalf == DoubleBlockHalf.LOWER && facing == Direction.DOWN && !state.canSurvive(level, currentPos);
            return condition ? Blocks.AIR.defaultBlockState() : super.updateShape(state, level, ticks, currentPos, facing, facingPos, facingState, random);
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos clickedPos = context.getClickedPos();
        Level level = context.getLevel();
        if (clickedPos.getY() < level.getMaxY() - 1 && level.getBlockState(clickedPos.above()).canBeReplaced(context)) {
            return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection()).setValue(HALF, DoubleBlockHalf.LOWER);
        } else {
            return null;
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.isCreative()) {
            DoubleBlockHalf value = state.getValue(HALF);
            if (value == DoubleBlockHalf.UPPER) {
                BlockPos below = pos.below();
                BlockState belowState = level.getBlockState(below);
                if (belowState.is(state.getBlock()) && belowState.getValue(HALF) == DoubleBlockHalf.LOWER) {
                    BlockState blockState = belowState.getFluidState().is(Fluids.WATER) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
                    level.setBlock(below, blockState, Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                    level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, below, Block.getId(belowState));
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void setPlacedBy(Level pLevel, BlockPos pPos, BlockState pState, LivingEntity entity, ItemStack pStack) {
        pLevel.setBlock(pPos.above(), pState.setValue(HALF, DoubleBlockHalf.UPPER), 3);
    }

    @Override
    public boolean canSurvive(BlockState pState, LevelReader pLevel, BlockPos pPos) {
        BlockPos blockpos = pPos.below();
        BlockState blockstate = pLevel.getBlockState(blockpos);
        return pState.getValue(HALF) == DoubleBlockHalf.LOWER ? blockstate.isFaceSturdy(pLevel, blockpos, Direction.UP) : blockstate.is(this);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack itemInHand, BlockState blockstate, Level world, BlockPos pos, Player entity, InteractionHand hand, BlockHitResult hit) {
        if (tryStartLottery(itemInHand, blockstate, world, pos, entity.isSecondaryUseActive())) {
            return InteractionResult.SUCCESS;
        }
        return super.useItemOn(itemInHand, blockstate, world, pos, entity, hand, hit);
    }

    private boolean tryStartLottery(ItemStack tokens, BlockState state, Level world, BlockPos pos, boolean bulk) {
        if (tokens.isEmpty() || !tokens.is(TagItem.MACHINE_TOKENS) || isRunning(state)) {
            return false;
        }
        BlockPos lowerPos = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        if (world instanceof ServerLevel serverLevel) {
            BlockState lowerState = world.getBlockState(lowerPos);
            if (!lowerState.is(this) || isRunning(lowerState)
                    || !(world.getBlockEntity(lowerPos) instanceof DollMachineBlockEntity machine)) {
                return false;
            }
            int draws = bulk ? tokens.getCount() : 1;
            if (!machine.startLottery(tokens, draws)) {
                return false;
            }
            boolean batch = draws > 1;
            world.setBlockAndUpdate(lowerPos, lowerState.setValue(LOTTERY_IN_PROGRESS, true));
            machine.playLotteryAnimation(batch);
            world.playSound(null, pos, SoundEvents.LARGE_AMETHYST_BUD_PLACE, SoundSource.BLOCKS, 4f, 2f);
            double x = lowerPos.getX() + 0.5;
            double y = lowerPos.getY() + 1;
            double z = lowerPos.getZ() + 0.5;
            serverLevel.sendParticles(ParticleTypes.WAX_ON, x, y, z, 8, 0.5, 0.5, 0.5, 0.2);
            serverLevel.sendParticles(ParticleTypes.WAX_OFF, x, y, z, 8, 0.5, 0.5, 0.5, 0.2);
            world.scheduleTick(lowerPos, this, batch ? DollMachineBlockEntity.BATCH_TICKS : DollMachineBlockEntity.SINGLE_TICKS);
        }
        return true;
    }

    @Override
    public void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (isRunning(state) && state.getValue(HALF) == DoubleBlockHalf.LOWER) {
            finishLottery(world, state, pos);
        }
    }

    private void finishLottery(ServerLevel world, BlockState state, BlockPos pos) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        world.sendParticles(ParticleTypes.HAPPY_VILLAGER, x + 0.5, y + 1.8, z + 0.5,
                10, 0.5, 0.5, 0.5, 0.5);
        world.playSound(null, x, y, z, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1f, 1f);
        world.setBlockAndUpdate(pos, state.setValue(LOTTERY_IN_PROGRESS, false));

        if (world.getBlockEntity(pos) instanceof DollMachineBlockEntity machine) {
            Item box = switch (machine.getTier()) {
                case 1 -> ModItems.YELLOW_DOLL_GIFT_BOX;
                case 2 -> ModItems.PURPLE_DOLL_GIFT_BOX;
                default -> ModItems.GREEN_DOLL_GIFT_BOX;
            };
            for (ItemStack prize : machine.finishLottery()) {
                ItemStack gift = new ItemStack(box);
                GiftBoxItem.setDoll(prize, gift);
                ItemEntity itemEntity = new ItemEntity(world, x + 0.5, y + 1.8, z + 0.5, gift);
                itemEntity.setPickUpDelay(10);
                world.addFreshEntity(itemEntity);
            }
        }
    }

    @Override
    public VoxelShape getShape(BlockState blockState, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (blockState.getValue(HALF) == DoubleBlockHalf.LOWER) {
            return SHAPE;
        } else {
            return SHAPE_UPPER;
        }
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LOTTERY_IN_PROGRESS, HALF);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pPos, BlockState pState) {
        if (pState.getValue(HALF) == DoubleBlockHalf.LOWER) {
            return new DollMachineBlockEntity(pPos, pState);
        }
        return null;
    }
}
