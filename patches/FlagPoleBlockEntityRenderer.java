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
    private static final int CLOTH_SEGMENTS = 10;
    private static final int CLOTH_SOLVER_ITERATIONS = 6;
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

        float rollAngle = entity.getPoleRollAngle(tickDelta);
        ClothSimulation simulation = CLOTH_SIMULATIONS.computeIfAbsent(
                entity, ignored -> new ClothSimulation());
        float poleAcceleration = entity.getSwingVerticalAcceleration(tickDelta);
        simulation.update(time / 20.0, rollAngle, poleAcceleration);

        float poleVertical = entity.getSwingVerticalOffset(tickDelta);
        float poleTiltX = entity.getSwingDepthAngle(tickDelta);
        float poleTiltZ = entity.getSwingSideAngle(tickDelta);

        // Apply the same stroke/twist transform to both pole and cloth so their attachment stays exact.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        matrices.push();
        matrices.translate(PIVOT_X, poleVertical, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(poleTiltX));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(poleTiltZ));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rollAngle));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        renderBox(pole, matrices, 0.32f, 0.0f, 0.41f,
                0.50f, POLE_HEIGHT, 0.59f, light, overlay);
        matrices.pop();

        // Same moving frame for the cloth. Its pinned seam follows the shaft;
        // the free fabric receives inverse pole acceleration and independent gusts.
        matrices.push();
        matrices.translate(PIVOT_X, poleVertical, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(poleTiltX));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(poleTiltZ));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rollAngle));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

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

    private static final class ClothSimulation {
        private static final int GRID = CLOTH_SEGMENTS + 1;
        private static final float POLE_AXIS_X = 0.41f;
        private static final float POLE_AXIS_Z = 0.50f;
        private static final float ATTACHMENT_RADIUS = 0.09f;
        private static final float DAMPING = 0.986f;

        private final float[][][] position = new float[GRID][GRID][3];
        private final float[][][] previous = new float[GRID][GRID][3];
        private final List<ClothLink> links = new ArrayList<>();
        private boolean initialized;
        private double lastTime;
        private float lastRoll;
        private float lastPoleAcceleration;

        private ClothSimulation() {
            buildLinks();
        }

        private void buildLinks() {
            float dx = FLAG_WIDTH / (float) CLOTH_SEGMENTS;
            float dy = FLAG_HEIGHT / (float) CLOTH_SEGMENTS;
            float diagonal = (float) Math.sqrt(dx * dx + dy * dy);

            for (int x = 0; x < CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < GRID; y++) {
                    links.add(new ClothLink(x, y, x + 1, y, dx, 0.82f));
                }
            }
            for (int x = 0; x < GRID; x++) {
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    if (x != 0) links.add(new ClothLink(x, y, x, y + 1, dy, 0.82f));
                }
            }
            for (int x = 0; x < CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    links.add(new ClothLink(x, y, x + 1, y + 1, diagonal, 0.54f));
                    links.add(new ClothLink(x + 1, y, x, y + 1, diagonal, 0.72f));
                }
            }
            for (int x = 0; x + 2 <= CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < GRID; y++) {
                    links.add(new ClothLink(x, y, x + 2, y, dx * 2.0f, 0.16f));
                }
            }
            for (int x = 1; x < GRID; x++) {
                for (int y = 0; y + 2 <= CLOTH_SEGMENTS; y++) {
                    links.add(new ClothLink(x, y, x, y + 2, dy * 2.0f, 0.16f));
                }
            }
        }

        private void initialize(double time, float rollDegrees, float poleAcceleration) {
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
            lastPoleAcceleration = poleAcceleration;
        }

        private void update(double time, float rollDegrees, float poleAcceleration) {
            if (!initialized || time < lastTime) {
                initialize(time, rollDegrees, poleAcceleration);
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
                movePinnedEdge(stepRoll);
                float stepAcceleration = lastPoleAcceleration
                        + (poleAcceleration - lastPoleAcceleration) * alpha;
                integrate(dt, stepTime, stepAcceleration);
                solveLinks();
            }
            lastTime = time;
            lastRoll = rollDegrees;
            lastPoleAcceleration = poleAcceleration;
        }

        private void movePinnedEdge(float rollDegrees) {
            // The shared matrix rotates this seam together with the pole; keep it fixed in pole space.
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS;
            for (int y = 0; y < GRID; y++) {
                position[0][y][0] = rootX;
                position[0][y][1] = CLOTH_BOTTOM
                        + FLAG_HEIGHT * (1.0f - y / (float) CLOTH_SEGMENTS);
                position[0][y][2] = POLE_AXIS_Z;
            }
        }

        private void integrate(float dt, double time, float poleAcceleration) {
            float dtSquared = dt * dt;
            float damping = (float) Math.pow(DAMPING, dt * 60.0);
            for (int x = 1; x < GRID; x++) {
                float u = x / (float) CLOTH_SEGMENTS;
                for (int y = 0; y < GRID; y++) {
                    float v = y / (float) CLOTH_SEGMENTS;
                    float px = position[x][y][0];
                    float py = position[x][y][1];
                    float pz = position[x][y][2];

                    float vx = (px - previous[x][y][0]) * damping;
                    float vy = (py - previous[x][y][1]) * damping;
                    float vz = (pz - previous[x][y][2]) * damping;
                    previous[x][y][0] = px;
                    previous[x][y][1] = py;
                    previous[x][y][2] = pz;

                    // Counter-inertia: when the pole accelerates down, the loose cloth lifts up, and vice versa.
                    float counterStroke = -poleAcceleration * (0.28f + 0.72f * u);
                    // Slowly changing, layered gusts avoid a metronomic left-right/beat pattern.
                    double warpedTime = time + 0.34 * Math.sin(time * 0.37)
                            + 0.13 * Math.sin(time * 0.57);
                    double phase = warpedTime * 2.7 - u * 5.6 + v * 1.9;
                    float gust = 0.48f
                            + 0.30f * (float) Math.sin(time * 0.43 + 0.6)
                            + 0.22f * (float) Math.sin(time * 0.19 + u * 1.7 + 2.0);
                    float windZ = (float) (Math.sin(phase) * 28.0
                            + Math.cos(warpedTime * 1.37 + v * 2.2) * 16.0
                            + Math.sin(warpedTime * 0.71 + u * 3.1) * 9.0) * gust;
                    float flutterX = (float) (Math.sin(warpedTime * 1.83 + v * 2.65) * 6.5
                            + Math.cos(warpedTime * 0.93 + u * 2.4) * 2.8);
                    float flutterY = (float) (Math.sin(phase * 0.73) * 5.2
                            + Math.cos(warpedTime * 2.23 + u * 3.3) * 2.4);

                    position[x][y][0] = px + vx + flutterX * u * dtSquared;
                    position[x][y][1] = py + vy + (-2.8f + flutterY + counterStroke) * dtSquared;
                    position[x][y][2] = pz + vz + windZ * (0.16f + 0.84f * u) * dtSquared;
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
                        nx = 0.0f; ny = 0.0f; nz = 1.0f;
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
