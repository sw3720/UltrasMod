package kr.ultrasmod.item;

import kr.ultrasmod.block.SupporterFlagBlock;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.FenceBlock;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Places a complete upright flag assembly on a solid floor. */
public class SupporterCanvasItem extends BlockItem {
    private static final int BANNER_DESIGN_SLOTS = 64;
    private final int width;
    private final int height;

    public SupporterCanvasItem(Block block, int width, int height, Settings settings) {
        super(block, settings);
        this.width = width;
        this.height = height;
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        if (world.isClient) return ActionResult.SUCCESS;

        BlockPos clickedPos = context.getBlockPos();
        if (!(getBlock() instanceof SupporterFlagBlock canvas)) return ActionResult.FAIL;
        boolean isLargeFlag = width == 3 && height == 3
                && canvas.isInstalledFlag() && !canvas.isCompactPresetFlag();
        boolean isPresetLargeFlag = isLargeFlag && canvas.hasPresetColor();
        boolean isPreset2mFlag = width == 2 && height == 2 && canvas.isCompactPresetFlag();
        boolean isFloorFlag = isLargeFlag || isPreset2mFlag;
        BlockPos anchor;
        if (isFloorFlag) {
            if (context.getSide() != Direction.UP
                    || !world.getBlockState(clickedPos).isSolidBlock(world, clickedPos)) {
                if (context.getPlayer() != null) context.getPlayer().sendMessage(
                        Text.literal("깃발은 울타리가 아니라 단단한 바닥 윗면에 설치하세요."), false);
                return ActionResult.FAIL;
            }
            // Exactly one anchor block is placed at the base. The renderer draws the complete pole and cloth.
            anchor = clickedPos.up();
            if (!world.getBlockState(anchor).isReplaceable()) {
                if (context.getPlayer() != null) context.getPlayer().sendMessage(
                        Text.literal("깃대가 설치될 바닥 위 공간을 비워 주세요."), false);
                return ActionResult.FAIL;
            }
        } else {
            // Keep the existing fence-mounted placement for supporter banners.
            if (!(world.getBlockState(clickedPos).getBlock() instanceof FenceBlock)
                    || context.getSide().getAxis() == Direction.Axis.Y) {
                if (context.getPlayer() != null) context.getPlayer().sendMessage(
                        Text.literal("걸개는 울타리의 수직 면에 설치하세요."), false);
                return ActionResult.FAIL;
            }
            anchor = clickedPos.offset(context.getSide());
        }
        Direction facing = context.getHorizontalPlayerFacing().getOpposite();
        Direction across = facing.rotateYCounterclockwise();

        // A flag is a single invisible anchor with an external renderer, so nearby blocks
        // do not need to be cleared. Banners still occupy a real 12×3 block canvas.
        if (!isFloorFlag) {
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    BlockPos pos = anchor.offset(across, column).up(height - 1 - row);
                    if (!world.getBlockState(pos).isReplaceable()) {
                        if (context.getPlayer() != null) context.getPlayer().sendMessage(
                                Text.literal("걸개가 설치될 12×3 공간을 비워 주세요."), false);
                        return ActionResult.FAIL;
                    }
                }
            }
        }

        int designId = 0;
        if (!isPreset2mFlag && !isPresetLargeFlag) {
            try {
                designId = reserveDesignSlot(isLargeFlag);
            } catch (IOException | NumberFormatException exception) {
                if (context.getPlayer() != null) context.getPlayer().sendMessage(
                        Text.literal("깃발 디자인 슬롯 저장 실패: " + exception.getMessage()), false);
                return ActionResult.FAIL;
            }
            if (designId < 0) {
                if (context.getPlayer() != null) context.getPlayer().sendMessage(
                        Text.literal("걸개 디자인 슬롯 64개를 모두 사용했습니다. 깃발은 무제한으로 설치할 수 있습니다."), false);
                return ActionResult.FAIL;
            }
        }

        if (isFloorFlag) {
            // One block entity anchors the complete square pole-and-flag model.
            world.setBlockState(anchor, canvas.getDefaultState()
                    .with(SupporterFlagBlock.FACING, facing)
                    .with(SupporterFlagBlock.PART, 0)
                    .with(SupporterFlagBlock.DESIGN, 0), Block.NOTIFY_ALL);
            if (isLargeFlag && !isPresetLargeFlag
                    && world.getBlockEntity(anchor) instanceof kr.ultrasmod.block.entity.FlagPoleBlockEntity flagEntity) {
                flagEntity.setCustomDesignId(designId);
            }
        } else {
            // Banners remain the existing multi-block canvas.
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    BlockPos pos = anchor.offset(across, column).up(height - 1 - row);
                    world.setBlockState(pos, canvas.getDefaultState()
                            .with(SupporterFlagBlock.FACING, facing)
                            .with(SupporterFlagBlock.PART, row * width + column)
                            .with(SupporterFlagBlock.DESIGN, designId % BANNER_DESIGN_SLOTS), Block.NOTIFY_ALL);
                }
            }
        }

        if (context.getPlayer() == null || !context.getPlayer().getAbilities().creativeMode)
            context.getStack().decrement(1);
        return ActionResult.CONSUME;
    }

    private static int reserveDesignSlot(boolean unlimitedFlag) throws IOException {
        Path counter = FabricLoader.getInstance().getConfigDir().resolve(
                unlimitedFlag ? "ultrasmod-flag-design-slot.txt" : "ultrasmod-design-slot.txt");
        Files.createDirectories(counter.getParent());
        int next = Files.exists(counter) ? Integer.parseInt(Files.readString(counter).trim()) : 0;
        // Both large flags and supporter banners can be placed without a slot cap.
        // Their visual art cycles through the 64 currently bundled texture designs.
        Files.writeString(counter, Integer.toString(next + 1));
        return next;
    }
}
