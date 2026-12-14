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

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A high-resolution, art-directed hand-waved flag. The 36x36 grid creates many
 * small cloth panels; the free edge traces a full 3D figure-eight and crosses
 * onto the far side while traveling folds keep the sheet visibly supple.
 * The pole is pumped vertically while the cloth makes a broad counter-phase figure-eight.
 * The free edge crosses fully past vertical onto the opposite side; no cloth physics solver is used.
 */
public class FlagPoleBlockEntityRenderer implements BlockEntityRenderer<FlagPoleBlockEntity> {
    private static final int FLAG_WIDTH = 7;
    private static final int FLAG_HEIGHT = 7;
    private static final float CLOTH_BOTTOM = 7.0f;
    private static final float POLE_HEIGHT = 14.0f;
    private static final float PIVOT_X = 0.41f;
    private static final float PIVOT_Z = 0.50f;
    private static final int SEGMENTS = 36;
    private static final int GRID = SEGMENTS + 1;
    private static final float POLE_AXIS_X = 0.41f;
    private static final float POLE_AXIS_Z = 0.50f;
    private static final float ATTACHMENT_RADIUS = 0.09f;
    private static final Map<FlagPoleBlockEntity, ClothMesh> CLOTH_MESHES = new WeakHashMap<>();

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

        int storedDesign = entity.getCustomDesignId();
        int design = storedDesign > 0
                ? Math.floorMod(storedDesign, 64)
                : state.get(SupporterFlagBlock.DESIGN);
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

        float poleRoll = entity.isSwinging() ? entity.getPoleRollAngle(tickDelta) : 0.0f;
        float poleTiltX = entity.isSwinging() ? entity.getSwingDepthAngle(tickDelta) : 0.0f;
        float poleTiltZ = entity.isSwinging() ? entity.getSwingSideAngle(tickDelta) : 0.0f;
        double phase = entity.isSwinging() ? entity.getMotionPhase(tickDelta) : 0.0;

        // The pole is pumped up/down by hand. Its cloth moves in the opposite
        // vertical direction, so a downward pole stroke lifts the free edge above it.
        float poleVerticalOffset = entity.isSwinging()
                ? (float) (-0.92 * Math.sin(phase)
                    - 0.11 * Math.sin(2.07 * phase + 0.4)
                    + 0.06 * Math.sin(0.51 * phase + 1.2))
                : 0.0f;

        ClothMesh mesh = CLOTH_MESHES.computeIfAbsent(entity, ignored -> new ClothMesh());
        mesh.update(phase, entity.isSwinging());

        // Pole and cloth share the same hand-driven transform, so the seam never detaches.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        matrices.push();
        matrices.translate(PIVOT_X, poleVerticalOffset, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(poleTiltX));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(poleTiltZ));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(poleRoll));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        renderBox(pole, matrices, 0.32f, 0.0f, 0.41f,
                0.50f, POLE_HEIGHT, 0.59f, light, overlay);

        VertexConsumer cloth = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(clothTexture));
        mesh.render(cloth, matrices, light, overlay);

        matrices.pop();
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

    /**
     * A hand-waved cloth surface with a full crossover. The free edge passes beyond
     * 90 degrees, while delayed folds and uneven local angles keep the fabric supple.
     */
    private static final class ClothMesh {
        private final float[][][] points = new float[GRID][GRID][3];

        private void update(double phase, boolean moving) {
            double p = phase;
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS;

            for (int x = 0; x < GRID; x++) {
                float u = x / (float) SEGMENTS;
                double u2 = u * u;
                double u3 = u2 * u;

                // The free edge follows the pole stroke with a loose, delayed response.
                // The angle deliberately exceeds 90 degrees: the free edge must pass
                // the vertical centerline and continue onto the opposite side.
                double local = p - 0.22 * u
                        + 0.095 * Math.sin(p * 0.43 + u * 1.7)
                        + 0.035 * Math.sin(p * 1.27 - u * 2.8);

                // A broad, tall loop. 2.28 radians (~131 degrees) guarantees a full
                // crossover instead of stopping just before the cloth passes vertical.
                double pitch = moving
                        ? 2.28 * Math.sin(local)
                            + 0.19 * Math.sin(2.0 * local + 0.52)
                            + 0.075 * Math.sin(0.47 * local + 1.1)
                        : 0.0;

                // The second axis forms the crossing stroke of the figure-eight.
                // It is intentionally strong enough to give the cloth depth, not a flat board.
                double yaw = moving
                        ? 0.62 * Math.sin(2.0 * local + 0.22)
                            + 0.10 * Math.sin(3.0 * local - 0.6)
                        : 0.0;

                for (int y = 0; y < GRID; y++) {
                    float v = y / (float) SEGMENTS;
                    double vertical = (0.5 - v) * FLAG_HEIGHT;
                    double across = u * FLAG_WIDTH;

                    // Traveling folds grow toward the loose edge. Slightly different
                    // timing on the upper and lower half keeps the sheet from moving rigidly.
                    double foldPhase = local + (v - 0.5) * 1.15;
                    double flutterY = moving
                            ? u2 * (0.17 * Math.sin(foldPhase * 2.15 - u * 1.4)
                                + 0.085 * Math.sin(p * 3.25 - u * 5.4 + v * 3.3))
                            : 0.0;
                    double flutterZ = moving
                            ? u2 * (0.24 * Math.sin(foldPhase * 1.72 + u * 2.3)
                                + 0.11 * Math.sin(foldPhase * 2.83 - u * 3.6))
                            : 0.0;
                    double flutterX = moving
                            ? u3 * (0.10 * Math.sin(foldPhase * 2.4 + v * 2.8))
                            : 0.0;

                    double localPitch = pitch
                            + (moving ? u2 * 0.10 * Math.sin(foldPhase * 1.45 + 0.7) : 0.0);
                    double localYaw = yaw
                            + (moving ? u2 * 0.12 * Math.sin(foldPhase * 1.9 - 0.3) : 0.0);

                    double widthX = Math.cos(localPitch) * Math.cos(localYaw);
                    double widthY = Math.sin(localPitch);
                    double widthZ = Math.cos(localPitch) * Math.sin(localYaw);

                    points[x][y][0] = (float) (rootX + across * widthX + flutterX);
                    points[x][y][1] = (float) (CLOTH_BOTTOM + FLAG_HEIGHT * 0.5
                            + vertical + across * widthY + flutterY);
                    points[x][y][2] = (float) (POLE_AXIS_Z
                            + across * widthZ + flutterZ);
                }
            }
        }

        private void render(VertexConsumer consumer, MatrixStack matrices, int light, int overlay) {
            for (int x = 0; x < SEGMENTS; x++) {
                float u0 = x / (float) SEGMENTS;
                float u1 = (x + 1) / (float) SEGMENTS;
                for (int y = 0; y < SEGMENTS; y++) {
                    float v0 = y / (float) SEGMENTS;
                    float v1 = (y + 1) / (float) SEGMENTS;

                    float[] bottomLeft = points[x][y + 1];
                    float[] bottomRight = points[x + 1][y + 1];
                    float[] topRight = points[x + 1][y];
                    float[] topLeft = points[x][y];

                    float e1x = bottomRight[0] - bottomLeft[0];
                    float e1y = bottomRight[1] - bottomLeft[1];
                    float e1z = bottomRight[2] - bottomLeft[2];
                    float e2x = topLeft[0] - bottomLeft[0];
                    float e2y = topLeft[1] - bottomLeft[1];
                    float e2z = topLeft[2] - bottomLeft[2];
                    float nx = e1y * e2z - e1z * e2y;
                    float ny = e1z * e2x - e1x * e2z;
                    float nz = e1x * e2y - e1y * e2x;
                    float normalLength = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (normalLength > 1.0E-6f) {
                        nx /= normalLength;
                        ny /= normalLength;
                        nz /= normalLength;
                    } else {
                        nx = 0.0f;
                        ny = 0.0f;
                        nz = 1.0f;
                    }

                    put(consumer, matrices, bottomLeft, u0, v1, nx, ny, nz, light, overlay);
                    put(consumer, matrices, bottomRight, u1, v1, nx, ny, nz, light, overlay);
                    put(consumer, matrices, topRight, u1, v0, nx, ny, nz, light, overlay);
                    put(consumer, matrices, topLeft, u0, v0, nx, ny, nz, light, overlay);
                }
            }
        }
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
