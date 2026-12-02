package kr.ultrasmod.client;

import kr.ultrasmod.UltrasMod;
import kr.ultrasmod.block.SupporterFlagBlock;
import kr.ultrasmod.block.entity.FlagPoleBlockEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;

import java.util.Locale;

/** Renders the flag as one attached cloth surface rotating around its fixed top bar. */
public class FlagPoleBlockEntityRenderer implements BlockEntityRenderer<FlagPoleBlockEntity> {
    private static final int FLAG_WIDTH = 3;
    private static final int FLAG_HEIGHT = 5;
    private static final int SEGMENTS_X = 18;
    private static final int SEGMENTS_Y = 30;

    public FlagPoleBlockEntityRenderer(BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(FlagPoleBlockEntity entity, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        var state = entity.getCachedState();
        if (!state.isOf(UltrasMod.SUPPORTER_FLAG_BLOCK)
                || state.get(SupporterFlagBlock.PART) != 0) {
            return;
        }

        int design = state.get(SupporterFlagBlock.DESIGN);
        Identifier texture = Identifier.of(UltrasMod.MOD_ID,
                "textures/block/flag_cloth_" + String.format(Locale.ROOT, "%02d", design) + "_static.png");
        VertexConsumer vertices = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(texture));

        Direction facing = state.get(SupporterFlagBlock.FACING);
        Direction across = facing.rotateYCounterclockwise();
        float yaw = switch (facing) {
            case NORTH -> 0.0f;
            case EAST -> 90.0f;
            case SOUTH -> 180.0f;
            case WEST -> 270.0f;
            default -> 0.0f;
        };

        matrices.push();
        // The installed PART=0 tile sits at one end of the top support rail.
        matrices.translate(across.getOffsetX() * (FLAG_WIDTH - 1), 1.0,
                across.getOffsetZ() * (FLAG_WIDTH - 1));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
        // The cloth is attached at the top rail; only the cloth rotates from this pivot.
        matrices.translate(0.0, 0.0, 0.9375);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getSwingAngle(tickDelta)));

        double time = entity.getWorld() == null ? 0.0 : entity.getWorld().getTime() + tickDelta;
        for (int gy = 0; gy < SEGMENTS_Y; gy++) {
            float v0 = gy / (float) SEGMENTS_Y;
            float v1 = (gy + 1) / (float) SEGMENTS_Y;
            for (int gx = 0; gx < SEGMENTS_X; gx++) {
                float u0 = gx / (float) SEGMENTS_X;
                float u1 = (gx + 1) / (float) SEGMENTS_X;

                float[] p00 = point(u0, v0, time);
                float[] p10 = point(u1, v0, time);
                float[] p11 = point(u1, v1, time);
                float[] p01 = point(u0, v1, time);

                vertex(vertices, matrices, p00, u0, v0, light, overlay);
                vertex(vertices, matrices, p01, u0, v1, light, overlay);
                vertex(vertices, matrices, p11, u1, v1, light, overlay);
                vertex(vertices, matrices, p00, u0, v0, light, overlay);
                vertex(vertices, matrices, p11, u1, v1, light, overlay);
                vertex(vertices, matrices, p10, u1, v0, light, overlay);
            }
        }
        matrices.pop();
    }

    private static float[] point(float u, float v, double time) {
        double phase = time * 0.19 - u * 4.0 + v * 2.2;
        float x = u * FLAG_WIDTH;
        float y = -v * FLAG_HEIGHT + (float) (Math.sin(phase * 0.55) * 0.045 * v);
        float z = (float) (Math.sin(phase) * 0.13 * v
                + Math.sin(time * 0.12 - v * 1.5) * 0.05 * v);
        return new float[]{x, y, z};
    }

    private static void vertex(VertexConsumer consumer, MatrixStack matrices, float[] p,
                               float u, float v, int light, int overlay) {
        consumer.vertex(matrices.peek(), p[0], p[1], p[2])
                .color(255, 255, 255, 255)
                .texture(u, v)
                .overlay(overlay == 0 ? OverlayTexture.DEFAULT_UV : overlay)
                .light(light)
                .normal(matrices.peek(), 0.0f, 0.0f, 1.0f);
    }

    @Override
    public boolean rendersOutsideBoundingBox(FlagPoleBlockEntity entity) {
        return true;
    }

    @Override
    public int getRenderDistance() {
        return 128;
    }
}
