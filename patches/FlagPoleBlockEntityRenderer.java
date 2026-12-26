package kr.ultrasmod.client;

import kr.ultrasmod.UltrasMod;
import kr.ultrasmod.block.SupporterFlagBlock;
import kr.ultrasmod.block.entity.FlagPoleBlockEntity;
import net.minecraft.client.MinecraftClient;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;


/**
 * A large, physically simulated supporter flag.
 * The free cloth follows a tall, narrow figure-eight while independent gusts
 * travel from the pole toward the loose edge.
 */
public class FlagPoleBlockEntityRenderer implements BlockEntityRenderer<FlagPoleBlockEntity> {
    private static final float FLAG_WIDTH = 4.0f;
    private static final float FLAG_HEIGHT = 4.0f;
    private static final float CLOTH_BOTTOM = 3.7f;
    private static final float POLE_HEIGHT = 8.0f;
    private static final float PRESET_2M_POLE_HEIGHT = 2.0f;
    private static final float PIVOT_X = 0.41f;
    private static final float PIVOT_Z = 0.50f;
    private static final int CLOTH_SEGMENTS = 16;
    private static final int CLOTH_SOLVER_ITERATIONS = 4;
    private static final Map<Long, ClothSimulation> CLOTH_SIMULATIONS = new HashMap<>();
    private static Object simulationWorld;

    private static final Identifier POLE_TEXTURE =
            Identifier.ofVanilla("textures/block/stripped_spruce_log.png");

    public FlagPoleBlockEntityRenderer(BlockEntityRendererFactory.Context context) {
    }

    @Override
    public void render(FlagPoleBlockEntity entity, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light, int overlay) {
        var state = entity.getCachedState();
        if (!(state.getBlock() instanceof SupporterFlagBlock flagBlock)
                || !flagBlock.isInstalledFlag()
                || state.get(SupporterFlagBlock.PART) != 0) {
            return;
        }

        if (flagBlock.isCompactPresetFlag()) {
            renderPreset2mFlag(entity, flagBlock, tickDelta, matrices, vertexConsumers, light, overlay);
            return;
        }

        int storedDesign = entity.getCustomDesignId();
        int design = storedDesign > 0 ? storedDesign % 64 : state.get(SupporterFlagBlock.DESIGN);
        String presetColor = flagBlock.getPresetColor();
        Identifier defaultClothTexture = presetColor == null
                ? Identifier.of(UltrasMod.MOD_ID,
                    "textures/block/flag_cloth_" + String.format(java.util.Locale.ROOT, "%02d", design)
                            + "_static.png")
                : Identifier.of(UltrasMod.MOD_ID,
                    "textures/block/supporter_flag_large_" + presetColor + "_static.png");
        String instanceKey = Long.toUnsignedString(entity.getPos().asLong(), 16);
        Identifier individualClothTexture = Identifier.of(UltrasMod.MOD_ID,
                "textures/block/flag_cloth_custom_" + instanceKey + "_static.png");
        // The default Ultras flag remains individually editable; fixed-color variants never
        // inherit an old drawing saved for the same block position.
        Identifier clothTexture = presetColor == null
                && MinecraftClient.getInstance().getResourceManager().getResource(individualClothTexture).isPresent()
                ? individualClothTexture : defaultClothTexture;

        Direction facing = state.get(SupporterFlagBlock.FACING);
        float yaw = switch (facing) {
            case NORTH -> 180.0f;
            case EAST -> 90.0f;
            case SOUTH -> 0.0f;
            case WEST -> 270.0f;
            default -> 0.0f;
        };

        boolean moving = entity.isSwinging();
        float poleRoll = entity.getPoleRollAngle(tickDelta);
        float poleTilt = moving ? entity.getSwingDepthAngle(tickDelta) : 0.0f;
        float poleSideTilt = moving ? entity.getSwingSideAngle(tickDelta) : 0.0f;
        float orbitYaw = moving ? entity.getOverheadOrbitAngle(tickDelta) : 0.0f;
        float clothInertiaLift = moving ? entity.getClothInertiaLift(tickDelta) : 0.0f;
        double time = entity.getWorld() == null ? 0.0
                : (entity.getWorld().getTime() + tickDelta) / 20.0;
        double motionPhase = entity.getMotionPhase(tickDelta);

        // The cloth remains attached at its normal height on the pole.
        // Raising/lowering is performed by swinging the entire pole-and-cloth
        // assembly around the planted base, never by sliding the cloth down.

        // Keep one cloth simulation per installed position, even if Minecraft
        // refreshes/recreates the block-entity instance while the chunk remains loaded.
        if (simulationWorld != entity.getWorld()) {
            CLOTH_SIMULATIONS.clear();
            simulationWorld = entity.getWorld();
        }
        ClothSimulation simulation = CLOTH_SIMULATIONS.computeIfAbsent(
                entity.getPos().asLong(), ignored -> new ClothSimulation(entity.getPos().asLong()));
        simulation.update(time, poleRoll, motionPhase, moving, CLOTH_BOTTOM, clothInertiaLift);

        // Facing transform shared by the pole and the complete cloth surface.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        // Keep the pole foot fixed at the base and swing the complete assembly
        // only in the front/back plane. The cloth and pole always move together.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        if (entity.getMotionMode() == FlagPoleBlockEntity.MOTION_OVERHEAD_CIRCLE) {
            // Constant lean, rotating around the vertical axis: a circle when viewed from above.
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(orbitYaw));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-poleTilt));
        } else {
            // Down/up stroke plus a second harmonic creates the standing figure-eight.
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-poleTilt));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(poleSideTilt));
        }
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        // Optional tiny pole-axis twist, applied around the same planted base.
        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(poleRoll));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);
        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        renderBox(pole, matrices, 0.32f, 0.0f, 0.41f,
                0.50f, POLE_HEIGHT, 0.59f, light, overlay);
        matrices.pop();

        VertexConsumer cloth = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(clothTexture));
        simulation.render(cloth, matrices, light, overlay, motionPhase, moving);

        matrices.pop(); // planted-base swing
        matrices.pop(); // facing direction
    }


    /** Lightweight fixed-color 2m flag with a genuinely swaying two-block mast. */
    private static void renderPreset2mFlag(FlagPoleBlockEntity entity, SupporterFlagBlock block,
                                          float tickDelta, MatrixStack matrices,
                                          VertexConsumerProvider vertexConsumers,
                                          int light, int overlay) {
        Direction facing = entity.getCachedState().get(SupporterFlagBlock.FACING);
        float yaw = switch (facing) {
            case NORTH -> 180.0f;
            case EAST -> 90.0f;
            case SOUTH -> 0.0f;
            case WEST -> 270.0f;
            default -> 0.0f;
        };

        matrices.push();
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        // Pole and pennant share this fixed-base sway, so the cloth never detaches from its mast.
        matrices.translate(PIVOT_X, 0.0, PIVOT_Z);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-entity.getCompactSwayAngle(tickDelta)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(entity.getCompactSideSwayAngle(tickDelta)));
        matrices.translate(-PIVOT_X, 0.0, -PIVOT_Z);

        VertexConsumer pole = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(POLE_TEXTURE));
        renderBox(pole, matrices, 0.32f, 0.0f, 0.41f,
                0.50f, PRESET_2M_POLE_HEIGHT, 0.59f, light, overlay);

        String color = block.getPresetColor() == null ? "green" : block.getPresetColor();
        Identifier clothTexture = Identifier.of(UltrasMod.MOD_ID,
                "textures/block/supporter_flag_2m_" + color + ".png");
        VertexConsumer cloth = vertexConsumers.getBuffer(RenderLayer.getEntityCutoutNoCull(clothTexture));
        renderPreset2mCloth(cloth, matrices, light, overlay,
                entity.getMotionPhase(tickDelta), entity.isSwinging());

        matrices.pop();
    }

    private static void renderPreset2mCloth(VertexConsumer consumer, MatrixStack matrices,
                                             int light, int overlay, double phase, boolean moving) {
        final int segments = 10;
        float[][][] grid = new float[segments + 1][segments + 1][3];
        for (int x = 0; x <= segments; x++) {
            float u = x / (float) segments;
            float edge = u * u;
            for (int y = 0; y <= segments; y++) {
                float v = y / (float) segments;
                double wave = phase * 2.05 - u * 4.8 + v * 0.72;
                float sideWave = moving
                        ? (float) (Math.sin(wave) * 0.28 + Math.sin(wave * 1.65 + 0.6) * 0.07) * edge : 0.0f;
                float horizontalRipple = moving
                        ? (float) Math.sin(wave + v * 0.55) * 0.13f * edge : 0.0f;
                float lift = moving
                        ? (float) (Math.cos(wave + 0.7) * 0.105 + Math.sin(wave * 0.72 + v) * 0.045) * edge
                        : 0.0f;
                grid[x][y][0] = 0.50f + u * 1.20f + horizontalRipple;
                grid[x][y][1] = 1.00f + (1.0f - v) * 0.82f + lift;
                grid[x][y][2] = 0.50f + sideWave;
            }
        }
        for (int x = 0; x < segments; x++) {
            float u0 = x / (float) segments;
            float u1 = (x + 1) / (float) segments;
            for (int y = 0; y < segments; y++) {
                float v0 = y / (float) segments;
                float v1 = (y + 1) / (float) segments;
                float[] bl = grid[x][y + 1];
                float[] br = grid[x + 1][y + 1];
                float[] tr = grid[x + 1][y];
                float[] tl = grid[x][y];
                float e1x = br[0] - bl[0], e1y = br[1] - bl[1], e1z = br[2] - bl[2];
                float e2x = tl[0] - bl[0], e2y = tl[1] - bl[1], e2z = tl[2] - bl[2];
                float nx = e1y * e2z - e1z * e2y;
                float ny = e1z * e2x - e1x * e2z;
                float nz = e1x * e2y - e1y * e2x;
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (length > 1.0E-6f) {
                    nx /= length; ny /= length; nz /= length;
                } else {
                    nx = 0.0f; ny = 0.0f; nz = 1.0f;
                }
                put(consumer, matrices, bl, u0, v1, nx, ny, nz, light, overlay);
                put(consumer, matrices, br, u1, v1, nx, ny, nz, light, overlay);
                put(consumer, matrices, tr, u1, v0, nx, ny, nz, light, overlay);
                put(consumer, matrices, tl, u0, v0, nx, ny, nz, light, overlay);
            }
        }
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

    private static void put(VertexConsumer consumer, MatrixStack matrices, float[] p,
                            float u, float v, float nx, float ny, float nz,
                            int light, int overlay, float verticalOffset) {
        consumer.vertex(matrices.peek(), p[0], p[1] + verticalOffset, p[2])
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
        private static final float DAMPING = 0.965f;

        private final float[][][] position = new float[GRID][GRID][3];
        private final float[][][] previous = new float[GRID][GRID][3];
        private final List<ClothLink> links = new ArrayList<>();
        private final double windSeed;
        private final double windSpeed;
        private boolean initialized;
        private double lastTime;
        private double lastMotionPhase;
        private float lastRoll;
        private float lastClothBottom = CLOTH_BOTTOM;
        private float lastInertiaLift;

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
                    links.add(new ClothLink(x, y, x + 1, y, dx, 0.72f));
                }
            }
            for (int x = 0; x < GRID; x++) {
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    if (x != 0) links.add(new ClothLink(x, y, x, y + 1, dy, 0.78f));
                }
            }
            for (int x = 0; x < CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < CLOTH_SEGMENTS; y++) {
                    links.add(new ClothLink(x, y, x + 1, y + 1, diagonal, 0.34f));
                    links.add(new ClothLink(x + 1, y, x, y + 1, diagonal, 0.34f));
                }
            }

            // Softer bend links stop the surface from behaving like a rigid board.
            for (int x = 0; x + 2 <= CLOTH_SEGMENTS; x++) {
                for (int y = 0; y < GRID; y++) {
                    links.add(new ClothLink(x, y, x + 2, y, dx * 2.0f, 0.11f));
                }
            }
            for (int x = 1; x < GRID; x++) {
                for (int y = 0; y + 2 <= CLOTH_SEGMENTS; y++) {
                    links.add(new ClothLink(x, y, x, y + 2, dy * 2.0f, 0.11f));
                }
            }
        }

        private void initialize(double time, float rollDegrees, double motionPhase,
                                 float clothBottom, float inertiaLift) {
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
                    position[x][y][1] = clothBottom + FLAG_HEIGHT * (1.0f - v);
                    position[x][y][2] = rootZ + u * FLAG_WIDTH * directionZ;
                    System.arraycopy(position[x][y], 0, previous[x][y], 0, 3);
                }
            }
            initialized = true;
            lastTime = time;
            lastRoll = rollDegrees;
            lastMotionPhase = motionPhase;
            lastClothBottom = clothBottom;
            lastInertiaLift = inertiaLift;
        }

        private void update(double time, float rollDegrees, double motionPhase,
                            boolean moving, float clothBottom, float inertiaLift) {
            if (!initialized) {
                initialize(time, rollDegrees, motionPhase, clothBottom, inertiaLift);
                return;
            }
            // A world-time correction must not rebuild the cloth from a flat sheet.
            // Rebase only the clock and retain every current vertex position.
            if (time < lastTime) {
                lastTime = time;
                lastRoll = rollDegrees;
                lastMotionPhase = motionPhase;
                lastClothBottom = clothBottom;
                lastInertiaLift = inertiaLift;
                for (int x = 0; x < GRID; x++) {
                    for (int y = 0; y < GRID; y++) {
                        System.arraycopy(position[x][y], 0, previous[x][y], 0, 3);
                    }
                }
                return;
            }

            double elapsed = Math.min(0.05, Math.max(0.0, time - lastTime));
            if (elapsed <= 1.0E-6) return;

            // Cloth physics is intentionally capped at 30 updates per second.
            // Rendering still interpolates the pole every frame; only the expensive
            // vertex simulation is throttled. A single step also avoids catch-up spikes
            // when the client is already under load.
            if (elapsed < (1.0 / 30.0)) return;
            float dt = (float) elapsed;
            movePinnedEdge(rollDegrees, clothBottom);
            integrate(dt, time, rollDegrees, motionPhase, moving, clothBottom, inertiaLift);
            solveLinks();
            lastTime = time;
            lastRoll = rollDegrees;
            lastMotionPhase = motionPhase;
            lastClothBottom = clothBottom;
            lastInertiaLift = inertiaLift;
        }

        private void movePinnedEdge(float rollDegrees, float clothBottom) {
            float angle = (float) Math.toRadians(rollDegrees);
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS * (float) Math.cos(angle);
            float rootZ = POLE_AXIS_Z - ATTACHMENT_RADIUS * (float) Math.sin(angle);
            for (int y = 0; y < GRID; y++) {
                // Keep the old anchor position in the previous buffer so pole motion transfers momentum.
                System.arraycopy(position[0][y], 0, previous[0][y], 0, 3);
                position[0][y][0] = rootX;
                position[0][y][1] = clothBottom
                        + FLAG_HEIGHT * (1.0f - y / (float) CLOTH_SEGMENTS);
                position[0][y][2] = rootZ;
            }
        }

        private void integrate(float dt, double time, float rollDegrees,
                               double motionPhase, boolean moving, float clothBottom,
                               float inertiaLift) {
            float dtSquared = dt * dt;
            float damping = (float) Math.pow(DAMPING, dt * 60.0);
            float angle = (float) Math.toRadians(rollDegrees);
            float directionX = (float) Math.cos(angle);
            float directionZ = -(float) Math.sin(angle);
            float rootX = POLE_AXIS_X + ATTACHMENT_RADIUS * directionX;
            float rootZ = POLE_AXIS_Z + ATTACHMENT_RADIUS * directionZ;

            for (int x = 1; x < GRID; x++) {
                float u = x / (float) CLOTH_SEGMENTS;
                float shapedU = (float) Math.pow(u, 1.08);
                float baseX = rootX + u * FLAG_WIDTH * directionX;
                float baseZ = rootZ + u * FLAG_WIDTH * directionZ;

                for (int y = 0; y < GRID; y++) {
                    float v = y / (float) CLOTH_SEGMENTS;
                    float baseY = clothBottom + FLAG_HEIGHT * (1.0f - v);
                    float px = position[x][y][0];
                    float py = position[x][y][1];
                    float pz = position[x][y][2];
                    float oldX = previous[x][y][0];
                    float oldY = previous[x][y][1];
                    float oldZ = previous[x][y][2];

                    float vx = (px - oldX) * damping;
                    float vy = (py - oldY) * damping;
                    float vz = (pz - oldZ) * damping;

                    // The cloth does not flip on a scripted angle. It follows the
                    // pole stroke in the opposite direction with a growing delay toward
                    // the free edge: pole up = cloth falls back; pole down = cloth lifts.
                    double lagPhase = motionPhase - 0.95 - u * 0.18
                            + (v - 0.5) * 0.05 + windSeed * 0.008;
                    // The loose edge traces a visible, front-facing figure-eight:
                    // horizontal displacement completes two lobes while vertical travel
                    // completes one. The phase places the upward crest on the pole downstroke.
                    double wavePhase = lagPhase + Math.PI * 0.25;
                    float loopX = moving
                            ? (float) (0.62 * Math.sin(2.0 * wavePhase) * shapedU) : 0.0f;
                    // A smooth inertial lift pulse peaks just after the pole's downstroke.
                    // Unlike a hard minimum-height clamp, the spring eases the cloth upward
                    // and lets gravity and cloth tension pull it back down naturally.
                    float liftPulse = (float) Math.pow(
                            Math.abs(Math.sin(lagPhase + 0.82)), 1.35);
                    float loopY = moving
                            ? (0.18f + 3.20f * liftPulse + inertiaLift * 0.48f) * shapedU
                            : 0.0f;
                    float loopZ = moving
                            ? (float) (0.38 * Math.sin(2.0 * wavePhase + 0.25) * shapedU)
                            : 0.0f;

                    double windPhase = time * (2.55 * windSpeed) - u * 7.8
                            + v * 2.05 + windSeed;
                    float gust = moving
                            ? 0.30f + 0.08f * (float) Math.sin(time * 0.28 + windSeed) : 0.0f;
                    float windZ = moving
                            ? ((float) Math.sin(windPhase) * 1.8f
                                + (float) Math.sin(windPhase * 1.45 + v * 0.8) * 0.75f
                                + (float) Math.cos(time * 0.50 + v * 2.0 + windSeed) * 0.45f) * gust
                            : 0.0f;
                    float windX = moving
                            ? (float) Math.sin(time * 1.25 + v * 2.6 - u * 1.3 + windSeed) * 0.75f
                            : 0.0f;
                    float flutterY = moving
                            ? (float) (Math.sin(windPhase * 0.52) * 0.30f
                                + Math.cos(time * 0.85 + u * 2.8 + windSeed) * 0.15f)
                            : 0.0f;

                    float currentX = px - baseX;
                    float currentY = py - baseY;
                    float currentZ = pz - baseZ;
                    float velocityX = vx / Math.max(dt, 1.0E-4f);
                    float velocityY = vy / Math.max(dt, 1.0E-4f);
                    float velocityZ = vz / Math.max(dt, 1.0E-4f);
                    float loopAccelerationX = moving
                            ? 5.2f * (loopX - currentX) - 4.2f * velocityX : 0.0f;
                    float loopAccelerationY = moving
                            ? 17.5f * (loopY - currentY) - 5.0f * velocityY : 0.0f;
                    float loopAccelerationZ = moving
                            ? 4.6f * (loopZ - currentZ) - 4.0f * velocityZ : 0.0f;

                    float gravity = moving ? -0.55f : 0.0f;
                    float accelerationX = windX * (0.18f + 0.82f * u) + loopAccelerationX;
                    float accelerationY = gravity + flutterY + loopAccelerationY;
                    float accelerationZ = windZ * (0.18f + 0.82f * u) + loopAccelerationZ;

                    previous[x][y][0] = px;
                    previous[x][y][1] = py;
                    previous[x][y][2] = pz;
                    float nextX = px + vx + accelerationX * dtSquared;
                    float nextY = py + vy + accelerationY * dtSquared;
                    float nextZ = pz + vz + accelerationZ * dtSquared;
                    // Keep the cloth's visible figure-eight motion bounded at the loose edge.
                    position[x][y][0] = baseX + Math.max(-1.5f, Math.min(1.5f, nextX - baseX));
                    position[x][y][1] = baseY + Math.max(-0.45f, Math.min(4.8f, nextY - baseY));
                    position[x][y][2] = baseZ + Math.max(-0.90f, Math.min(0.90f, nextZ - baseZ));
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

        /**
         * A deterministic render-only height guide. The simulation still supplies the cloth
         * shape, but this prevents gravity/link constraints from stopping the free edge
         * just short of the pole-top sweep. A delayed smooth pulse creates a natural rise
         * and fall, with almost no movement at the pinned edge.
         */
        private float forcedRenderLift(float[] point, float u, float v,
                                       double motionPhase, boolean moving) {
            if (!moving || u <= 0.0f) return 0.0f;

            float edgeWeight = (float) Math.pow(u, 1.18);
            double delayedPhase = motionPhase - 0.38 - u * 0.24
                    + (v - 0.5) * 0.08 + windSeed * 0.006;
            float crest = (float) Math.pow(Math.abs(Math.sin(delayedPhase)), 1.65);
            float guidedRise = (0.12f + 3.55f * crest) * edgeWeight;
            float baseY = CLOTH_BOTTOM + FLAG_HEIGHT * (1.0f - v);
            float simulatedRise = point[1] - baseY;

            // Only add the missing height: the renderer never pulls a simulated crest down.
            return Math.max(0.0f, guidedRise - simulatedRise);
        }

        private void render(VertexConsumer consumer, MatrixStack matrices, int light, int overlay,
                             double motionPhase, boolean moving) {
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

                    // Render-stage lift guide: deliberately raises the free edge even when
                    // the in-game cloth solver cannot generate enough upward travel.
                    // The pinned edge stays fixed; the correction eases in toward the loose edge.
                    float liftBL = forcedRenderLift(bottomLeft, u0, v1, motionPhase, moving);
                    float liftBR = forcedRenderLift(bottomRight, u1, v1, motionPhase, moving);
                    float liftTR = forcedRenderLift(topRight, u1, v0, motionPhase, moving);
                    float liftTL = forcedRenderLift(topLeft, u0, v0, motionPhase, moving);
                    put(consumer, matrices, bottomLeft, u0, v1, nx, ny, nz, light, overlay, liftBL);
                    put(consumer, matrices, bottomRight, u1, v1, nx, ny, nz, light, overlay, liftBR);
                    put(consumer, matrices, topRight, u1, v0, nx, ny, nz, light, overlay, liftTR);
                    put(consumer, matrices, topLeft, u0, v0, nx, ny, nz, light, overlay, liftTL);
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
