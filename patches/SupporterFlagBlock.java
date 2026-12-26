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


    public enum MotionToggleResult {
        STARTED, STOPPED, INVALID
    }

    private final boolean installedFlag;
    private final String presetColor;
    private final boolean compactPresetFlag;

    public SupporterFlagBlock(Settings settings) {
        this(settings, true, null, false);
    }

    public SupporterFlagBlock(Settings settings, boolean installedFlag, String presetColor) {
        this(settings, installedFlag, presetColor, presetColor != null);
    }

    public SupporterFlagBlock(Settings settings, boolean installedFlag, String presetColor,
                              boolean compactPresetFlag) {
        super(settings);
        this.installedFlag = installedFlag;
        this.presetColor = presetColor;
        this.compactPresetFlag = compactPresetFlag;
        setDefaultState(getStateManager().getDefaultState()
                .with(FACING, Direction.NORTH).with(PART, 0).with(DESIGN, 0));
    }

    public boolean isInstalledFlag() {
        return installedFlag;
    }

    public boolean isCompactPresetFlag() {
        return compactPresetFlag;
    }

    public boolean hasPresetColor() {
        return presetColor != null;
    }

    public String getPresetColor() {
        return presetColor;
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
        if (installedFlag) {
            // The invisible anchor selects the lower section of the tall flagpole.
            return VoxelShapes.cuboid(0.34, 0.0, 0.43, 0.48, 1.0, 0.57);
        }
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

    /** Toggle the complete single-block flag assembly around its planted base. */
    public MotionToggleResult toggleMotion(World world, BlockPos clickedPos) {
        BlockState clicked = world.getBlockState(clickedPos);
        if (!installedFlag || !clicked.isOf(this) || clicked.get(PART) != 0) {
            return MotionToggleResult.INVALID;
        }
        if (!(world.getBlockEntity(clickedPos) instanceof FlagPoleBlockEntity anchor)) {
            return MotionToggleResult.INVALID;
        }
        return anchor.toggleSwinging()
                ? MotionToggleResult.STARTED
                : MotionToggleResult.STOPPED;
    }
}
