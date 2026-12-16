package kr.ultrasmod;

import kr.ultrasmod.block.SupporterFlagBlock;
import kr.ultrasmod.client.FlagArtScreen;
import kr.ultrasmod.client.FlagPoleBlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactories;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.ActionResult;

public class UltrasModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BlockEntityRendererFactories.register(UltrasMod.FLAG_POLE_BLOCK_ENTITY, FlagPoleBlockEntityRenderer::new);


        // Keep the in-game flag and banner design editor available.
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (!world.isClient) return ActionResult.PASS;
            if (!player.getStackInHand(hand).isOf(UltrasMod.DESIGN_PALETTE)) return ActionResult.PASS;

            var state = world.getBlockState(hitResult.getBlockPos());
            boolean flag = state.isOf(UltrasMod.SUPPORTER_FLAG_BLOCK);
            boolean banner = state.isOf(UltrasMod.SUPPORTER_BANNER_BLOCK);
            if (!flag && !banner) return ActionResult.PASS;

            int designId = state.get(SupporterFlagBlock.DESIGN);
            if (flag && world.getBlockEntity(hitResult.getBlockPos())
                    instanceof kr.ultrasmod.block.entity.FlagPoleBlockEntity flagEntity) {
                designId = Math.floorMod(flagEntity.getCustomDesignId(), 64);
            }
            MinecraftClient.getInstance().setScreen(new FlagArtScreen(banner, designId, hitResult.getBlockPos()));
            return ActionResult.SUCCESS;
        });
    }


}
