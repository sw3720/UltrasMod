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

/**
 * Renders the ground pivot, continuous mast and attached cloth as one assembly.
 * The entire pole+flag group swings around its planted base; the fabric also ripples.
 */
public class FlagPoleBlockEntityRenderer implements BlockEntityRenderer<FlagPoleBlockEntity> {
    private static final int FLAG_WIDTH = 3;
    private static final int FLAG_HEIGHT = 5;
    private static final int SEGMENTS_X = 24;
    private static final int SEGMENTS_Y = 40;
    private static final float PIVOT_X = 0.41f;
    private static final float PIVOT_Z = 0.50f;

    private static final Identifier POLE_TEXTURE =
            Identifier.ofVanilla("textures/block/stripped_spruce_log.png");
    private static final Identifier BASE_TEXTURE =
            Identifier.ofVanilla("textures/block/iron_block.png");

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
        Identifier clothTexture = Identifier.of(UltrasMod.MOD_ID,
                "textures/block/flag_cloth_" + String.format(java.util.Locale.ROOT, "%02d", design)
                        + "_static.png");

        Direction facing = state.get(SupporterFlagBlock.FACING);
        float yaw = switch (facing) {
            case NORTH -> 180.0f;
            case EAST -> 90.0f;
            case SOUTH -> 0.0f;
            case WEST -> 270.0f;
            default -> 0.0f;
        };
        double time = entity.getWorld() == null ? 0.0
                : entity.getWorld().getTime() + tickDelta;

        matrices.push();
        // PART=0 is at the top of the 3×5 placeholder grid, four blocks above the floor.
        matrices.translate(PIVOT_X, -4.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.translate(-PIVOT_X, 4.0, -PIVOT_Z);

        // The base foot stays on the floor. The entire mast and cloth rotate together above it.
        VertexConsumer base = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(BASE_TEXTURE));
        renderBox(base, matrices, 0.20f, 0.00f, 0.29f,
                0.62f, 0.13f, 0.71f, light, overlay);

        matrices.push();
        matrices.translate(PIVOT_X, -4.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.getSwingAngle(tickDelta)));
        matrices.translate(-PIVOT_X, 4.0, -PIVOT_Z);

        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        // A single five-block mast; it is not split into separate stationary fence pieces.
        renderBox(pole, matrices, 0.34f, 0.10f, 0.43f,
                0.48f, 5.0f, 0.57f, light, overlay);

        VertexConsumer cloth = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(clothTexture));
        for (int gy = 0; gy < SEGMENTS_Y; gy++) {
            float v0 = gy / (float) SEGMENTS_Y;
            float v1 = (gy + 1) / (float) SEGMENTS_Y;
            for (int gx = 0; gx < SEGMENTS_X; gx++) {
                float u0 = gx / (float) SEGMENTS_X;
                float u1 = (gx + 1) / (float) SEGMENTS_X;

                float[] p00 = clothPoint(u0, v0, time);
                float[] p10 = clothPoint(u1, v0, time);
                float[] p11 = clothPoint(u1, v1, time);
                float[] p01 = clothPoint(u0, v1, time);

                clothVertex(cloth, matrices, p00, u0, v0, light, overlay);
                clothVertex(cloth, matrices, p01, u0, v1, light, overlay);
                clothVertex(cloth, matrices, p11, u1, v1, light, overlay);
                clothVertex(cloth, matrices, p00, u0, v0, light, overlay);
                clothVertex(cloth, matrices, p11, u1, v1, light, overlay);
                clothVertex(cloth, matrices, p10, u1, v0, light, overlay);
            }
        }
        matrices.pop();
        matrices.pop();
    }

    /** Cloth is attached to the mast; only its free edge gets wind-driven deformation. */
    private static float[] clothPoint(float u, float v, double time) {
        double phase = time * 0.19 - u * 4.4 + v * 0.72;
        float x = 0.455f + u * (FLAG_WIDTH - 0.455f);
        float y = FLAG_HEIGHT * (1.0f - v)
                + (float) (Math.sin(phase * 0.62) * 0.035 * u * v);
        float z = 0.50f
                + (float) (Math.sin(phase) * 0.18 * u)
                + (float) (Math.sin(time * 0.11 - v * 1.7) * 0.045 * u);
        return new float[]{x, y, z};
    }

    private static void renderBox(VertexConsumer consumer, MatrixStack matrices,
                                  float x0, float y0, float z0,
                                  float x1, float y1, float z1,
                                  int light, int overlay) {
        quad(consumer, matrices,
                new float[]{x0,y0,z1}, new float[]{x1,y0,z1},
                new float[]{x1,y1,z1}, new float[]{x0,y1,z1},
                0,0,1, light, overlay);
        quad(consumer, matrices,
                new float[]{x1,y0,z0}, new float[]{x0,y0,z0},
                new float[]{x0,y1,z0}, new float[]{x1,y1,z0},
                0,0,-1, light, overlay);
        quad(consumer, matrices,
                new float[]{x0,y0,z0}, new float[]{x0,y0,z1},
                new float[]{x0,y1,z1}, new float[]{x0,y1,z0},
                -1,0,0, light, overlay);
        quad(consumer, matrices,
                new float[]{x1,y0,z1}, new float[]{x1,y0,z0},
                new float[]{x1,y1,z0}, new float[]{x1,y1,z1},
                1,0,0, light, overlay);
        quad(consumer, matrices,
                new float[]{x0,y1,z1}, new float[]{x1,y1,z1},
                new float[]{x1,y1,z0}, new float[]{x0,y1,z0},
                0,1,0, light, overlay);
        quad(consumer, matrices,
                new float[]{x0,y0,z0}, new float[]{x1,y0,z0},
                new float[]{x1,y0,z1}, new float[]{x0,y0,z1},
                0,-1,0, light, overlay);
    }

    private static void quad(VertexConsumer consumer, MatrixStack matrices,
                             float[] p0, float[] p1, float[] p2, float[] p3,
                             float nx, float ny, float nz, int light, int overlay) {
        put(consumer, matrices, p0, 0, 1, nx, ny, nz, light, overlay);
        put(consumer, matrices, p1, 1, 1, nx, ny, nz, light, overlay);
        put(consumer, matrices, p2, 1, 0, nx, ny, nz, light, overlay);
        put(consumer, matrices, p3, 0, 0, nx, ny, nz, light, overlay);
        put(consumer, matrices, p0, 0, 1, nx, ny, nz, light, overlay);
        put(consumer, matrices, p2, 1, 0, nx, ny, nz, light, overlay);
    }

    private static void put(VertexConsumer consumer, MatrixStack matrices, float[] p,
                            float u, float v, float nx, float ny, float nz,
                            int light, int overlay) {
        consumer.vertex(matrices.peek(), p[0], p[1], p[2])
                .color(255, 255, 255, 255)
                .texture(u, v)
                .overlay(overlay == 0 ? OverlayTexture.DEFAULT_UV : overlay)
                .light(light)
                .normal(matrices.peek(), nx, ny, nz);
    }

    private static void clothVertex(VertexConsumer consumer, MatrixStack matrices, float[] p,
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
