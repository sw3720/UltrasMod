package kr.ultrasmod.block;

import kr.ultrasmod.UltrasMod;
import kr.ultrasmod.block.entity.FlagPoleBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/** One tile of the multi-block supporter flag/banner canvas. */
public class SupporterFlagBlock extends Block implements BlockEntityProvider {
    public static final EnumProperty<Direction> FACING = Properties.HORIZONTAL_FACING;
    public static final IntProperty PART = IntProperty.of("part", 0, 35);
    public static final IntProperty DESIGN = IntProperty.of("design", 0, 63);

    private static final int FLAG_WIDTH = 3;
    private static final int FLAG_HEIGHT = 5;

    public enum MotionToggleResult {
        STARTED, STOPPED, INVALID
    }

    public SupporterFlagBlock(Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState()
                .with(FACING, Direction.NORTH).with(PART, 0).with(DESIGN, 0));
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new FlagPoleBlockEntity(pos, state);
    }

    @Override
    public BlockState getPlacementState(net.minecraft.item.ItemPlacementContext context) {
        return getDefaultState().with(FACING, context.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, PART, DESIGN);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return switch (state.get(FACING)) {
            case NORTH -> VoxelShapes.cuboid(0.0, 0.0, 0.9375, 1.0, 1.0, 1.0);
            case SOUTH -> VoxelShapes.cuboid(0.0, 0.0, 0.0, 1.0, 1.0, 0.0625);
            case EAST -> VoxelShapes.cuboid(0.0, 0.0, 0.0, 0.0625, 1.0, 1.0);
            case WEST -> VoxelShapes.cuboid(0.9375, 0.0, 0.0, 1.0, 1.0, 1.0);
            default -> VoxelShapes.fullCube();
        };
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return VoxelShapes.empty();
    }

    /** Toggle cloth rotation about the fixed horizontal mounting rail, without moving any blocks. */
    public MotionToggleResult toggleMotion(World world, BlockPos clickedPos) {
        BlockState clicked = world.getBlockState(clickedPos);
        if (!clicked.isOf(UltrasMod.SUPPORTER_FLAG_BLOCK)) return MotionToggleResult.INVALID;

        int part = clicked.get(PART);
        if (part >= FLAG_WIDTH * FLAG_HEIGHT) return MotionToggleResult.INVALID;

        int row = part / FLAG_WIDTH;
        int column = part % FLAG_WIDTH;
        Direction facing = clicked.get(FACING);
        Direction across = facing.rotateYCounterclockwise();
        BlockPos topLeft = clickedPos.offset(across, -column).up(row);
        int design = clicked.get(DESIGN);

        if (!isCompleteFlag(world, topLeft, facing, design)) return MotionToggleResult.INVALID;
        if (!(world.getBlockEntity(topLeft) instanceof FlagPoleBlockEntity anchor)) {
            return MotionToggleResult.INVALID;
        }

        return anchor.toggleSwinging()
                ? MotionToggleResult.STARTED
                : MotionToggleResult.STOPPED;
    }

    private boolean isCompleteFlag(World world, BlockPos topLeft, Direction facing, int design) {
        Direction across = facing.rotateYCounterclockwise();
        for (int row = 0; row < FLAG_HEIGHT; row++) {
            for (int column = 0; column < FLAG_WIDTH; column++) {
                BlockPos piecePos = topLeft.offset(across, column).down(row);
                BlockState piece = world.getBlockState(piecePos);
                int expectedPart = row * FLAG_WIDTH + column;
                if (!piece.isOf(UltrasMod.SUPPORTER_FLAG_BLOCK)
                        || piece.get(PART) != expectedPart
                        || piece.get(DESIGN) != design
                        || piece.get(FACING) != facing) {
                    return false;
                }
            }
        }
        return true;
    }
}
