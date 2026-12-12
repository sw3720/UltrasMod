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
 * Renders one continuous handheld-style flag: a long pole with square cloth attached to its side.
 * The assembly swings around the lower pole end; the fabric also ripples in the wind.
 */
public class FlagPoleBlockEntityRenderer implements BlockEntityRenderer<FlagPoleBlockEntity> {
    private static final int FLAG_WIDTH = 5;
    private static final int FLAG_HEIGHT = 5;
    private static final float CLOTH_BOTTOM = 3.5f;
    private static final float POLE_HEIGHT = 10.5f;
    private static final float PIVOT_X = 0.41f;
    private static final float PIVOT_Z = 0.50f;

    private static final Identifier POLE_TEXTURE =
            Identifier.ofVanilla("textures/block/stripped_spruce_log.png");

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
        // The anchor is invisible and sits in the air block immediately above the floor.
        // Rotate around the pole's lower end: no floor plate or support block is rendered.
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        // Two perpendicular low-amplitude rotations make the pole tip trace a smooth figure-eight.
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getSwingDepthAngle(tickDelta)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(entity.getSwingSideAngle(tickDelta)));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        // One continuous 10.5-block mast: 3.5 below the cloth and 2.0 above it.
        renderBox(pole, matrices, 0.32f, 0.0f, 0.41f,
                0.50f, POLE_HEIGHT, 0.59f, light, overlay);

        VertexConsumer cloth = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(clothTexture));

        // Draw one square QUAD. Entity cutout layers use QUADS, so exactly four vertices
        // are required here (six vertices would be grouped incorrectly and split the flag).
        float wind = (float) Math.sin(time * 0.14) * 0.035f;
        float[] bottomLeft = new float[]{0.50f, CLOTH_BOTTOM, 0.50f};
        float[] bottomRight = new float[]{0.50f + FLAG_WIDTH, CLOTH_BOTTOM, 0.50f + wind};
        float[] topRight = new float[]{0.50f + FLAG_WIDTH, CLOTH_BOTTOM + FLAG_HEIGHT, 0.50f + wind};
        float[] topLeft = new float[]{0.50f, CLOTH_BOTTOM + FLAG_HEIGHT, 0.50f};

        clothVertex(cloth, matrices, bottomLeft, 0.0f, 1.0f, light, overlay);
        clothVertex(cloth, matrices, bottomRight, 1.0f, 1.0f, light, overlay);
        clothVertex(cloth, matrices, topRight, 1.0f, 0.0f, light, overlay);
        clothVertex(cloth, matrices, topLeft, 0.0f, 0.0f, light, overlay);
        matrices.pop();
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
        // RenderLayer.getEntityCutoutNoCull is a QUADS layer: submit exactly four vertices.
        put(consumer, matrices, p0, 0, 1, nx, ny, nz, light, overlay);
        put(consumer, matrices, p1, 1, 1, nx, ny, nz, light, overlay);
        put(consumer, matrices, p2, 1, 0, nx, ny, nz, light, overlay);
        put(consumer, matrices, p3, 0, 0, nx, ny, nz, light, overlay);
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
