package kr.ultrasmod.item;

import kr.ultrasmod.UltrasMod;
import kr.ultrasmod.block.SupporterFlagBlock;
import kr.ultrasmod.block.entity.FlagPoleBlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.world.World;

/** Hand-held controller for rotating the installed flag around its fixed top rail. */
public class SupporterFlagControllerItem extends Item {
    public SupporterFlagControllerItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult useOnBlock(ItemUsageContext context) {
        World world = context.getWorld();
        if (!(world.getBlockState(context.getBlockPos()).getBlock() instanceof SupporterFlagBlock installed)
                || !installed.isInstalledFlag()) {
            return ActionResult.PASS;
        }
        if (world.isClient) return ActionResult.SUCCESS;

        if (context.getPlayer() != null && context.getPlayer().isSneaking()) {
            if (world.getBlockEntity(context.getBlockPos()) instanceof FlagPoleBlockEntity flag
                    && world.getBlockState(context.getBlockPos()).get(SupporterFlagBlock.PART) == 0) {
                int mode = flag.cycleMotionMode();
                String label = mode == FlagPoleBlockEntity.MOTION_FIGURE_EIGHT
                        ? "8자형 모션" : "위에서 본 O자형 모션";
                context.getPlayer().sendMessage(Text.literal("깃발 모션 선택: " + label), true);
                return ActionResult.CONSUME;
            }
            return ActionResult.PASS;
        }

        SupporterFlagBlock block = (SupporterFlagBlock) world.getBlockState(context.getBlockPos()).getBlock();
        SupporterFlagBlock.MotionToggleResult result = block.toggleMotion(world, context.getBlockPos());
        if (context.getPlayer() != null) {
            String message = switch (result) {
                case STARTED -> "깃대와 깃발 전체의 움직임을 시작했습니다.";
                case STOPPED -> "깃대와 깃발 전체의 움직임을 멈췄습니다.";
                case INVALID -> "바닥에 설치한 깃발 받침을 클릭하세요.";
            };
            context.getPlayer().sendMessage(Text.literal(message), true);
        }
        return result == SupporterFlagBlock.MotionToggleResult.INVALID
                ? ActionResult.PASS : ActionResult.CONSUME;
    }
}
