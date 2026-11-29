package kr.ultrasmod.item;

import kr.ultrasmod.UltrasMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.particle.DustParticleEffect;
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

    // Large, saturated reds only: no scattered white sparks.
    private static final DustParticleEffect HOT_SCARLET = new DustParticleEffect(0xFF1008, 4.0f);
    private static final DustParticleEffect DEEP_CRIMSON = new DustParticleEffect(0xD90018, 4.0f);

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
        int density = Math.max(1, 8 / (int) Math.ceil(Math.sqrt(visible.size())));
        int interval = Math.min(10, 3 + visible.size() / 16);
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

            // The plume widens into overlapping red billows as it climbs, like a stadium stand.
            double expansion = 0.70 + Math.min(1.55, age * 0.018);
            double swayX = Math.sin((age + flare.phase) * 0.12) * 0.50;
            double swayZ = Math.cos((age + flare.phase) * 0.095) * 0.38;

            // A concentrated red base joins eight overlapping layers up to the roof line.
            world.spawnParticles(HOT_SCARLET, true, true,
                    flare.x, flare.y + 0.85, flare.z,
                    flare.density * 3, 0.34, 0.62, 0.34, 0.012);

            for (int height = 1; height <= PLUME_HEIGHT; height += 4) {
                double layerWave = Math.sin((age + flare.phase) * 0.15 + height * 0.32) * 0.22;
                double radius = expansion * (0.66 + height / (double) PLUME_HEIGHT * 0.62);
                DustParticleEffect colour = (height / 4) % 2 == 0 ? HOT_SCARLET : DEEP_CRIMSON;
                world.spawnParticles(colour, true, true,
                        flare.x + swayX + layerWave, flare.y + height, flare.z + swayZ - layerWave,
                        flare.density, radius, 1.65, radius, 0.018);
            }
        }

        if (flares.isEmpty()) ACTIVE_FLARES.remove(world);
    }
}
