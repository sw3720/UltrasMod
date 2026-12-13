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

import java.util.ArrayList;
import java.util.List;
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
    private static final int CLOTH_SEGMENTS = 14;
    private static final int CLOTH_SOLVER_ITERATIONS = 7;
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
                ? (float) (-0.92 * Math.sin(motionPhase)
                    - 0.11 * Math.sin(2.07 * motionPhase + 0.4)
                    + 0.06 * Math.sin(0.51 * motionPhase + 1.2))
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
        private final float[][][] previous = new float[GRID][GRID][3];
        private final List<ClothLink> links = new ArrayList<>();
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
            buildLinks();
        }

        private void buildLinks() {
            float dx = FLAG_WIDTH / (float) CLOTH_SEGMENTS;
            float dy = FLAG_HEIGHT / (float) CLOTH_SEGMENTS;
            float diagonal = (float) Math.sqrt(dx * dx + dy * dy);

            // Structural links let the cloth bend while keeping the overall sheet intact.
            for (int x = 0; x < CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < GRID; y++) {
                    links.add(new ClothLink(x, y, x + 1, y, dx, 0.88f));
                }
            }
            for (int x = 0; x < GRID; x++) {
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    if (x != 0) links.add(new ClothLink(x, y, x, y + 1, dy, 0.90f));
                }
            }
            for (int x = 0; x < CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    links.add(new ClothLink(x, y, x + 1, y + 1, diagonal, 0.66f));
                    links.add(new ClothLink(x + 1, y, x, y + 1, diagonal, 0.66f));
                }
            }

            // Softer bend links stop the surface from behaving like a rigid board.
            for (int x = 0; x + 2 <= CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < GRID; y++) {
                    links.add(new ClothLink(x, y, x + 2, y, dx * 2.0f, 0.20f));
                }
            }
            for (int x = 1; x < GRID; x++) {
                for (int y = 0; y + 2 <= CLOTH_SEGMENTS; y++) {
                    links.add(new ClothLink(x, y, x, y + 2, dy * 2.0f, 0.20f));
                }
            }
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
                    System.arraycopy(position[x][y], 0, previous[x][y], 0, 3);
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
                solveLinks();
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
                // Keep the old anchor position in the previous buffer so pole motion transfers momentum.
                System.arraycopy(position[0][y], 0, previous[0][y], 0, 3);
                position[0][y][0] = rootX;
                position[0][y][1] = CLOTH_BOTTOM
                        + FLAG_HEIGHT * (1.0f - y / (float) CLOTH_SEGMENTS);
                position[0][y][2] = rootZ;
            }
        }

        private void integrate(float dt, double time, float rollDegrees,
                               double motionPhase, boolean moving) {
            float dtSquared = dt * dt;
            float damping = (float) Math.pow(DAMPING, dt * 60.0);
            float angle = (float) Math.toRadians(rollDegrees);
            float directionX = (float) Math.cos(angle);
            float directionZ = -(float) Math.sin(angle);
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS * directionX;
            float rootZ = POLE_AXIS_Z + ATTACHMENT_RADIUS * directionZ;

            for (int x = 1; x < GRID; x++) {
                float u = x / (float) CLOTH_SEGMENTS;
                float shapedU = (float) Math.pow(u, 1.18);
                float baseX = rootX + u * FLAG_WIDTH * directionX;
                float baseZ = rootZ + u * FLAG_WIDTH * directionZ;

                for (int y = 0; y < GRID; y++) {
                    float v = y / (float) CLOTH_SEGMENTS;
                    float baseY = CLOTH_BOTTOM + FLAG_HEIGHT * (1.0f - v);
                    float px = position[x][y][0];
                    float py = position[x][y][1];
                    float pz = position[x][y][2];
                    float oldX = previous[x][y][0];
                    float oldY = previous[x][y][1];
                    float oldZ = previous[x][y][2];

                    float vx = (px - oldX) * damping;
                    float vy = (py - oldY) * damping;
                    float vz = (pz - oldZ) * damping;

                    // The cloth rotates down toward a near-vertical hanging position.
                    // The eased cycle has a long bottom plateau so it remains visibly down.
                    double droopCycle = motionPhase / (Math.PI * 2.0)
                            + windSeed * 0.018 + u * 0.012;
                    droopCycle -= Math.floor(droopCycle);
                    double downAmount;
                    if (droopCycle < 0.14) {
                        double t = droopCycle / 0.14;
                        downAmount = t * t * (3.0 - 2.0 * t);
                    } else if (droopCycle < 0.76) {
                        downAmount = 1.0;
                    } else if (droopCycle < 0.90) {
                        double t = (droopCycle - 0.76) / 0.14;
                        double eased = t * t * (3.0 - 2.0 * t);
                        downAmount = 1.0 - eased;
                    } else {
                        downAmount = 0.0;
                    }

                    // Nearly vertical hang, held low for most of the waving cycle.
                    double droopAngle = Math.toRadians(89.0) * downAmount;
                    double horizontalReach = Math.cos(droopAngle);
                    double verticalDrop = Math.sin(droopAngle);
                    float targetX = rootX + (float) (u * FLAG_WIDTH * horizontalReach * directionX);
                    float targetY = baseY - (float) (u * FLAG_WIDTH * verticalDrop);
                    float targetZ = rootZ + (float) (u * FLAG_WIDTH * horizontalReach * directionZ);

                    // A smaller trailing kick is layered over the vertical drop.
                    double liftPhase = motionPhase - 0.34 - u * 0.76;
                    double upstroke = Math.max(0.0, -Math.cos(liftPhase));
                    targetZ -= (float) (1.10 * upstroke * shapedU);

                    double windPhase = time * (2.25 * windSpeed) - u * 6.8
                            + v * 1.7 + windSeed;
                    float gust = moving
                            ? 0.68f + 0.32f * (float) Math.sin(time * 0.62 + windSeed) : 0.0f;
                    float windZ = moving
                            ? ((float) Math.sin(windPhase) * 18.0f
                                + (float) Math.sin(windPhase * 1.72 + v * 0.8) * 5.0f
                                + (float) Math.cos(time * 0.73 + v * 2.3 + windSeed) * 5.5f) * gust
                            : 0.0f;
                    float windX = moving
                            ? (float) Math.sin(time * 1.82 + v * 2.6 - u * 1.3 + windSeed) * 2.3f
                            : 0.0f;
                    float flutterY = moving
                            ? (float) (Math.sin(windPhase * 0.72) * 1.2
                                + Math.cos(time * 2.1 + u * 3.3 + windSeed) * 0.65)
                            : 0.0f;

                    float currentX = px - targetX;
                    float currentY = py - targetY;
                    float currentZ = pz - targetZ;
                    float velocityX = vx / Math.max(dt, 1.0E-4f);
                    float velocityY = vy / Math.max(dt, 1.0E-4f);
                    float velocityZ = vz / Math.max(dt, 1.0E-4f);
                    float loopAccelerationX = moving
                            ? -24.0f * currentX - 6.0f * velocityX : 0.0f;
                    float loopAccelerationY = moving
                            ? -24.0f * currentY - 6.0f * velocityY : 0.0f;
                    float loopAccelerationZ = moving
                            ? -24.0f * currentZ - 6.0f * velocityZ : 0.0f;

                    float gravity = moving ? -1.0f : 0.0f;
                    float accelerationX = windX * (0.18f + 0.82f * u) + loopAccelerationX;
                    float accelerationY = gravity + flutterY + loopAccelerationY;
                    float accelerationZ = windZ * (0.18f + 0.82f * u) + loopAccelerationZ;

                    previous[x][y][0] = px;
                    previous[x][y][1] = py;
                    previous[x][y][2] = pz;
                    position[x][y][0] = px + vx + accelerationX * dtSquared;
                    position[x][y][1] = py + vy + accelerationY * dtSquared;
                    position[x][y][2] = pz + vz + accelerationZ * dtSquared;
                }
            }
        }

        private void solveLinks() {
            for (int iteration = 0; iteration < CLOTH_SOLVER_ITERATIONS; iteration++) {
                for (ClothLink link : links) {
                    float[] a = position[link.ax][link.ay];
                    float[] b = position[link.bx][link.by];
                    float dx = b[0] - a[0];
                    float dy = b[1] - a[1];
                    float dz = b[2] - a[2];
                    float distanceSquared = dx * dx + dy * dy + dz * dz;
                    if (distanceSquared < 1.0E-8f) continue;
                    float distance = (float) Math.sqrt(distanceSquared);
                    float correction = (distance - link.restLength) / distance * link.stiffness;

                    boolean aPinned = link.ax == 0;
                    boolean bPinned = link.bx == 0;
                    if (aPinned && bPinned) continue;
                    if (aPinned) {
                        b[0] -= dx * correction;
                        b[1] -= dy * correction;
                        b[2] -= dz * correction;
                    } else if (bPinned) {
                        a[0] += dx * correction;
                        a[1] += dy * correction;
                        a[2] += dz * correction;
                    } else {
                        float half = correction * 0.5f;
                        a[0] += dx * half;
                        a[1] += dy * half;
                        a[2] += dz * half;
                        b[0] -= dx * half;
                        b[1] -= dy * half;
                        b[2] -= dz * half;
                    }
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

    private record ClothLink(int ax, int ay, int bx, int by, float restLength, float stiffness) {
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
