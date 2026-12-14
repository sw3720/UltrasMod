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
 * A large, physically simulated supporter flag.
 * The free cloth follows a tall, narrow figure-eight while independent gusts
 * travel from the pole toward the loose edge.
 */
public class FlagPoleBlockEntityRenderer implements BlockEntityRenderer<FlagPoleBlockEntity> {
    private static final int FLAG_WIDTH = 7;
    private static final int FLAG_HEIGHT = 7;
    private static final float CLOTH_BOTTOM = 7.0f;
    private static final float POLE_HEIGHT = 14.0f;
    private static final float PIVOT_X = 0.41f;
    private static final float PIVOT_Z = 0.50f;
    private static final int CLOTH_SEGMENTS = 36;
    private static final Map<FlagPoleBlockEntity, ClothSimulation> CLOTH_SIMULATIONS =
            new WeakHashMap<>();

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
        int design = storedDesign > 0 ? storedDesign % 64 : state.get(SupporterFlagBlock.DESIGN);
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

        boolean moving = entity.isSwinging();
        float poleRoll = moving ? entity.getPoleRollAngle(tickDelta) : 0.0f;
        float poleTiltX = moving ? entity.getSwingDepthAngle(tickDelta) : 0.0f;
        float poleTiltZ = moving ? entity.getSwingSideAngle(tickDelta) : 0.0f;
        double time = entity.getWorld() == null ? 0.0
                : (entity.getWorld().getTime() + tickDelta) / 20.0;
        double motionPhase = moving ? entity.getMotionPhase(tickDelta) : 0.0;

        float poleVerticalOffset = moving
                ? (float) (-1.18 * Math.sin(motionPhase)
                    - 0.16 * Math.sin(2.07 * motionPhase + 0.4)
                    + 0.08 * Math.sin(0.51 * motionPhase + 1.2))
                : 0.0f;

        ClothSimulation simulation = CLOTH_SIMULATIONS.computeIfAbsent(
                entity, ignored -> new ClothSimulation(entity.getPos().asLong()));
        simulation.update(time, poleRoll, motionPhase, moving);

        // Facing transform shared by the pole and the complete cloth surface.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        // Both pole and cloth follow the same hand-driven lift and tilt.
        matrices.push();
        matrices.translate(PIVOT_X, poleVerticalOffset, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(poleTiltX));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(poleTiltZ));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        // Only the pole rolls; the simulated pinned seam follows that roll independently.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(poleRoll));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);
        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        renderBox(pole, matrices, 0.32f, 0.0f, 0.41f,
                0.50f, POLE_HEIGHT, 0.59f, light, overlay);
        matrices.pop();

        VertexConsumer cloth = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(clothTexture));
        simulation.render(cloth, matrices, light, overlay);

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

    private static final class ClothSimulation {
        private static final int GRID = CLOTH_SEGMENTS + 1;
        private static final float POLE_AXIS_X = 0.41f;
        private static final float POLE_AXIS_Z = 0.50f;
        private static final float ATTACHMENT_RADIUS = 0.09f;
        private static final float DAMPING = 0.989f;

        private final float[][][] position = new float[GRID][GRID][3];
        private final double windSeed;
        private final double windSpeed;
        private boolean initialized;
        private double lastTime;
        private double lastMotionPhase;
        private float lastRoll;

        private ClothSimulation(long blockSeed) {
            long mixed = blockSeed;
            mixed ^= mixed >>> 33;
            mixed *= 0xff51afd7ed558ccdL;
            mixed ^= mixed >>> 33;
            mixed *= 0xc4ceb9fe1a85ec53L;
            mixed ^= mixed >>> 33;
            windSeed = ((mixed >>> 11) * 0x1.0p-53) * Math.PI * 2.0;
            windSpeed = 0.88 + (((mixed >>> 17) & 0xffffL) / 65535.0) * 0.32;
        }

        private void initialize(double time, float rollDegrees, double motionPhase) {
            float angle = (float) Math.toRadians(rollDegrees);
            float directionX = (float) Math.cos(angle);
            float directionZ = -(float) Math.sin(angle);
            for (int x = 0; x < GRID; x++) {
                float u = x / (float) CLOTH_SEGMENTS;
                for (int y = 0; y < GRID; y++) {
                    float v = y / (float) CLOTH_SEGMENTS;
                    float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS * directionX;
                    float rootZ = POLE_AXIS_Z + ATTACHMENT_RADIUS * directionZ;
                    position[x][y][0] = rootX + u * FLAG_WIDTH * directionX;
                    position[x][y][1] = CLOTH_BOTTOM + FLAG_HEIGHT * (1.0f - v);
                    position[x][y][2] = rootZ + u * FLAG_WIDTH * directionZ;
                }
            }
            initialized = true;
            lastTime = time;
            lastRoll = rollDegrees;
            lastMotionPhase = motionPhase;
        }

        private void update(double time, float rollDegrees, double motionPhase, boolean moving) {
            if (!initialized || time < lastTime) {
                initialize(time, rollDegrees, motionPhase);
                return;
            }

            double elapsed = Math.min(0.05, Math.max(0.0, time - lastTime));
            if (elapsed <= 1.0E-6) return;

            int steps = Math.max(1, Math.min(3, (int) Math.ceil(elapsed / (1.0 / 60.0))));
            float dt = (float) (elapsed / steps);
            for (int step = 0; step < steps; step++) {
                float alpha = (step + 1.0f) / steps;
                float stepRoll = lastRoll + (rollDegrees - lastRoll) * alpha;
                double stepTime = lastTime + elapsed * alpha;
                double stepPhase = lastMotionPhase + (motionPhase - lastMotionPhase) * alpha;
                movePinnedEdge(stepRoll);
                integrate(dt, stepTime, stepRoll, stepPhase, moving);
                // The cloth is deformed as one coherent sheet to prevent mesh inversion.
            }
            lastTime = time;
            lastRoll = rollDegrees;
            lastMotionPhase = motionPhase;
        }

        private void movePinnedEdge(float rollDegrees) {
            float angle = (float) Math.toRadians(rollDegrees);
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS * (float) Math.cos(angle);
            float rootZ = POLE_AXIS_Z - ATTACHMENT_RADIUS * (float) Math.sin(angle);
            for (int y = 0; y < GRID; y++) {
                position[0][y][0] = rootX;
                position[0][y][1] = CLOTH_BOTTOM
                        + FLAG_HEIGHT * (1.0f - y / (float) CLOTH_SEGMENTS);
                position[0][y][2] = rootZ;
            }
        }

        private void integrate(float dt, double time, float rollDegrees,
                               double motionPhase, boolean moving) {
            float roll = (float) Math.toRadians(rollDegrees);
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS * (float) Math.cos(roll);
            float rootZ = POLE_AXIS_Z - ATTACHMENT_RADIUS * (float) Math.sin(roll);

            // One complete stroke: raised -> fully lowered -> fully raised.
            // Both endpoints are reached cleanly; there is no short, hesitant stroke.
            double cycle = motionPhase % (Math.PI * 2.0);
            if (cycle < 0.0) cycle += Math.PI * 2.0;
            double downAmount = moving ? 0.5 - 0.5 * Math.cos(cycle) : 0.0;
            double strokeSpeed = moving ? Math.abs(Math.sin(cycle)) : 0.0;

            // The free edge travels more than 180 degrees around the pole.
            // Each square panel turns a little later than the panel before it,
            // producing a traveling fold rather than rotating the sheet as one board.
            double flipPulse = moving ? Math.pow(strokeSpeed, 0.72) : 0.0;
            double maxFlip = Math.toRadians(218.0);
            double maxDrop = Math.toRadians(90.0) * downAmount;

            float gust = moving
                    ? 0.72f + 0.28f * (float) Math.sin(time * 0.57 + windSeed)
                    : 0.0f;

            for (int x = 1; x < GRID; x++) {
                float u = x / (float) CLOTH_SEGMENTS;
                float shapedU = (float) Math.pow(u, 1.35);
                double foldEnvelope = shapedU * shapedU * (3.0 - 2.0 * shapedU);
                double localFlip = maxFlip * flipPulse * foldEnvelope;

                for (int y = 0; y < GRID; y++) {
                    float v = y / (float) CLOTH_SEGMENTS;

                    // Wind travels from the pinned seam toward the loose edge.
                    // Multiple frequencies keep the surface lively but connected.
                    double wavePhase = time * (4.35 * windSpeed) - u * 8.8
                            + v * 2.25 + windSeed;
                    double secondaryPhase = time * (2.85 * windSpeed) - u * 4.7
                            - v * 1.65 + windSeed * 0.63;
                    double slowBillowPhase = time * (1.75 * windSpeed) - u * 3.0
                            + v * 0.85 + windSeed * 1.31;

                    double delayedFold = moving
                            ? Math.sin(wavePhase * 0.72) * Math.toRadians(13.0) * shapedU
                            : 0.0;
                    double heading = roll + localFlip + delayedFold;
                    float axisX = (float) Math.cos(heading);
                    float axisZ = (float) -Math.sin(heading);
                    float normalX = (float) Math.sin(heading);
                    float normalZ = (float) Math.cos(heading);

                    // Full vertical drop at the bottom of the stroke. The edge
                    // starts falling later than the seam, like loose fabric.
                    double localDrop = maxDrop * Math.pow(u, 0.82);
                    float horizontalReach = (float) Math.cos(localDrop);
                    float verticalDrop = (float) Math.sin(localDrop);

                    float broadWave = moving
                            ? (float) ((Math.sin(wavePhase) * 0.78
                                + Math.sin(secondaryPhase) * 0.34
                                + Math.sin(slowBillowPhase) * 0.22) * gust * shapedU)
                            : 0.0f;
                    float verticalRipple = moving
                            ? (float) ((Math.sin(wavePhase * 0.78 + 0.9) * 0.34
                                + Math.cos(secondaryPhase * 0.86) * 0.18
                                + Math.sin(slowBillowPhase * 1.2) * 0.10) * gust * shapedU)
                            : 0.0f;

                    float reach = u * FLAG_WIDTH * horizontalReach;
                    float drop = u * FLAG_WIDTH * verticalDrop;
                    float baseY = CLOTH_BOTTOM + FLAG_HEIGHT * (1.0f - v);

                    position[x][y][0] = rootX + reach * axisX + broadWave * normalX;
                    position[x][y][1] = baseY - drop + verticalRipple;
                    position[x][y][2] = rootZ + reach * axisZ + broadWave * normalZ;
                }
            }
        }

        private void render(VertexConsumer consumer, MatrixStack matrices, int light, int overlay) {
            for (int x = 0; x < CLOTH_SEGMENTS; x++) {
                float u0 = x / (float) CLOTH_SEGMENTS;
                float u1 = (x + 1) / (float) CLOTH_SEGMENTS;
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    float v0 = y / (float) CLOTH_SEGMENTS;
                    float v1 = (y + 1) / (float) CLOTH_SEGMENTS;

                    float[] bottomLeft = position[x][y + 1];
                    float[] bottomRight = position[x + 1][y + 1];
                    float[] topRight = position[x + 1][y];
                    float[] topLeft = position[x][y];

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
