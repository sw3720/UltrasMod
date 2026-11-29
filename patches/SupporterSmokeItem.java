package kr.ultrasmod.item;

import kr.ultrasmod.UltrasMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** A purely visual supporter flare: no fire blocks, damage, or world effects. */
public class SupporterSmokeItem extends net.minecraft.item.Item {
    private static final long DURATION_TICKS = 20L * 20L;
    private static final int PLUME_HEIGHT = 32;
    private static final double VIEW_RANGE = 512.0;
    private static final double MIN_VIEW_DOT = 0.70;

    // Three visible layers, matching the reference: hot white centre, vivid red body, grey smoke cap.
    private static final DustParticleEffect WHITE_CORE = new DustParticleEffect(0xFFF3E6, 3.8f);
    private static final DustParticleEffect HOT_SCARLET = new DustParticleEffect(0xFF160D, 4.0f);
    private static final DustParticleEffect DEEP_CRIMSON = new DustParticleEffect(0xB9001B, 4.0f);
    private static final DustParticleEffect ASH_GREY = new DustParticleEffect(0x858080, 3.8f);
    private static final DustParticleEffect SOOT_GREY = new DustParticleEffect(0x555052, 3.5f);

    private static final Map<ServerWorld, List<Flare>> ACTIVE_FLARES = new WeakHashMap<>();

    private static final class Flare {
        private final double x;
        private final double y;
        private final double z;
        private final long startedAt;
        private final int density;
        private final int interval;
        private final double phase;

        private Flare(ArmorStandEntity stand, long startedAt, int density, int interval) {
            this.x = stand.getX();
            this.y = stand.getY();
            this.z = stand.getZ();
            this.startedAt = startedAt;
            this.density = density;
            this.interval = interval;
            this.phase = stand.getId() * 0.71;
        }
    }

    public SupporterSmokeItem(net.minecraft.item.Item.Settings settings) {
        super(settings);
    }

    /**
     * Called by the validated left-click payload. Every supporter stand in the
     * player's view cone and with an unobstructed line of sight gets its own plume.
     */
    public static void triggerVisibleSupporters(ServerPlayerEntity user) {
        if (!user.getMainHandStack().isOf(UltrasMod.RED_SUPPORTER_SMOKE)) return;
        if (!(user.getWorld() instanceof ServerWorld world)) return;

        Vec3d eye = user.getEyePos();
        Vec3d look = user.getRotationVec(1.0F).normalize();
        Box searchArea = user.getBoundingBox().expand(VIEW_RANGE);

        List<ArmorStandEntity> visible = world.getEntitiesByType(
                EntityType.ARMOR_STAND, searchArea,
                stand -> stand.getCommandTags().contains("ultrasmod_supporter")
                        && isVisibleToPlayer(world, user, eye, look, stand)
        );

        if (visible.isEmpty()) {
            user.sendMessage(Text.literal("시야 안에 홍염을 터뜨릴 응원 거치대가 없습니다."), true);
            return;
        }

        // Keep the scene dense without flooding the client when a whole stand section is visible.
        int density = Math.max(1, Math.min(3,
                14 / (int) Math.ceil(Math.sqrt(visible.size()))));
        int interval = Math.min(7, 2 + visible.size() / 24);
        long now = world.getTime();
        List<Flare> active = ACTIVE_FLARES.computeIfAbsent(world, key -> new ArrayList<>());

        for (ArmorStandEntity stand : visible) {
            active.add(new Flare(stand, now, density, interval));
        }

        user.sendMessage(Text.literal(
                "홍염 점화 · 시야 안 응원 거치대 " + visible.size() + "개"
        ), true);
    }

    private static boolean isVisibleToPlayer(ServerWorld world, ServerPlayerEntity user,
                                             Vec3d eye, Vec3d look, ArmorStandEntity stand) {
        Vec3d target = stand.getPos().add(0.0, stand.getHeight() * 0.65, 0.0);
        Vec3d offset = target.subtract(eye);
        double distance = offset.length();
        if (distance < 0.1 || distance > VIEW_RANGE) return false;
        if (look.dotProduct(offset.multiply(1.0 / distance)) < MIN_VIEW_DOT) return false;

        BlockHitResult hit = world.raycast(new RaycastContext(
                eye, target, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, user
        ));
        return hit.getType() == HitResult.Type.MISS
                || hit.getPos().squaredDistanceTo(eye) >= distance * distance - 0.25;
    }

    /** Called once per server-world tick; all output is particle-only. */
    public static void tick(ServerWorld world) {
        List<Flare> flares = ACTIVE_FLARES.get(world);
        if (flares == null || flares.isEmpty()) return;

        for (int i = flares.size() - 1; i >= 0; i--) {
            Flare flare = flares.get(i);
            long age = world.getTime() - flare.startedAt;
            if (age >= DURATION_TICKS) {
                flares.remove(i);
                continue;
            }
            if (age % flare.interval != 0) continue;

            float fade = age > DURATION_TICKS - 20
                    ? Math.max(0.10f, (DURATION_TICKS - age) / 20.0f) : 1.0f;

            // Each plume is a continuous, overlapping cloud rather than isolated dots.
            double expansion = 0.92 + Math.min(1.85, age * 0.022);
            double swayX = Math.sin((age + flare.phase) * 0.12) * 0.42;
            double swayZ = Math.cos((age + flare.phase) * 0.095) * 0.36;

            // Bright, almost-white centre at the base, surrounded by saturated red.
            world.spawnParticles(WHITE_CORE, true, true,
                    flare.x, flare.y + 1.0, flare.z,
                    flare.density * 5, 0.38, 0.48, 0.38, 0.012);
            world.spawnParticles(ParticleTypes.CLOUD, true, true,
                    flare.x, flare.y + 1.3, flare.z,
                    flare.density * 3, 0.62, 0.58, 0.62, 0.006);
            world.spawnParticles(ParticleTypes.WHITE_SMOKE, true, true,
                    flare.x, flare.y + 1.8, flare.z,
                    flare.density * 2, 0.48, 0.72, 0.48, 0.008);
            world.spawnParticles(HOT_SCARLET, true, true,
                    flare.x, flare.y + 1.1, flare.z,
                    flare.density * 8, 0.62, 0.58, 0.62, 0.014);

            // White-hot glow remains concentrated in the lower part of the plume.
            for (int height = 1; height <= 7; height += 3) {
                world.spawnParticles(WHITE_CORE, true, true,
                        flare.x + swayX * 0.45, flare.y + height, flare.z + swayZ * 0.45,
                        flare.density * 2, 0.72, 1.20, 0.72, 0.010);
            }

            // Thick red billows form the main body and overlap at each height.
            for (int height = 2; height <= PLUME_HEIGHT; height += 3) {
                double layerWave = Math.sin((age + flare.phase) * 0.15 + height * 0.32) * 0.24;
                double radius = expansion * (0.72 + height / (double) PLUME_HEIGHT * 0.78);
                DustParticleEffect red = (height / 3) % 2 == 0 ? HOT_SCARLET : DEEP_CRIMSON;
                world.spawnParticles(red, true, true,
                        flare.x + swayX + layerWave, flare.y + height,
                        flare.z + swayZ - layerWave,
                        flare.density * 3, radius, 1.75, radius, 0.018);
            }

            // Grey smoke rises behind and above the red body, giving the plume depth.
            for (int height = 8; height <= PLUME_HEIGHT + 4; height += 6) {
                double radius = expansion * (0.70 + height / (double) PLUME_HEIGHT * 0.65);
                world.spawnParticles(ASH_GREY, true, true,
                        flare.x + swayX * 1.25, flare.y + height, flare.z + swayZ * 1.25,
                        flare.density * 2, radius, 1.65, radius, 0.014);
                world.spawnParticles(SOOT_GREY, true, true,
                        flare.x - swayX * 0.8, flare.y + height + 1.5, flare.z - swayZ * 0.8,
                        flare.density, radius * 0.80, 1.8, radius * 0.80, 0.010);
                world.spawnParticles(ParticleTypes.LARGE_SMOKE, true, true,
                        flare.x + swayX, flare.y + height + 1.0, flare.z + swayZ,
                        flare.density * 2, radius * 0.62, 1.5, radius * 0.62, 0.012);
                world.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, true,
                        flare.x - swayX, flare.y + height, flare.z - swayZ,
                        flare.density, radius * 0.72, 1.8, radius * 0.72, 0.008);
            }

            // A few tall signal-smoke particles connect the overlapping clouds toward the roof.
            world.spawnParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true,
                    flare.x + swayX, flare.y + PLUME_HEIGHT * 0.62, flare.z + swayZ,
                    flare.density * 2, 0.38, 2.0, 0.38, 0.006);
        }

        if (flares.isEmpty()) ACTIVE_FLARES.remove(world);
    }
}
