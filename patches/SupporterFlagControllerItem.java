package kr.ultrasmod.item;

import kr.ultrasmod.UltrasMod;
import kr.ultrasmod.block.SupporterFlagBlock;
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
        if (!world.getBlockState(context.getBlockPos()).isOf(UltrasMod.SUPPORTER_FLAG_BLOCK)) {
            return ActionResult.PASS;
        }
        if (world.isClient) return ActionResult.SUCCESS;

        SupporterFlagBlock block = (SupporterFlagBlock) world.getBlockState(context.getBlockPos()).getBlock();
        SupporterFlagBlock.MotionToggleResult result = block.toggleMotion(world, context.getBlockPos());
        if (context.getPlayer() != null) {
            String message = switch (result) {
                case STARTED -> "깃대와 깃발 전체의 회전을 시작했습니다.";
                case STOPPED -> "깃대와 깃발 전체의 회전을 멈췄습니다.";
                case INVALID -> "바닥에 설치한 완성된 3×5 깃발을 클릭하세요.";
            };
            context.getPlayer().sendMessage(Text.literal(message), true);
        }
        return result == SupporterFlagBlock.MotionToggleResult.INVALID
                ? ActionResult.PASS : ActionResult.CONSUME;
    }
}
