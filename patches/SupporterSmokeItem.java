package kr.ultrasmod.item;

import kr.ultrasmod.UltrasMod;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A game-only supporter flare effect. It creates no fire blocks, damage,
 * explosions, or changes to the Minecraft world.
 *
 * Right-clicking triggers only pre-placed supporter stands that are visible
 * to the player. The plume always originates at those fixed stand locations.
 */
public class SupporterSmokeItem extends Item {
    private static final long DURATION_TICKS = 20L * 20L;
    private static final int PLUME_HEIGHT = 28;
    private static final double VIEW_RANGE = 128.0;
    private static final double MIN_VIEW_DOT = 0.70;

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

    public SupporterSmokeItem(Settings settings) {
        super(settings);
    }

    /** Right-click activation. The standard item-use packet runs this on the server. */
    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }

        if (user instanceof ServerPlayerEntity serverPlayer) {
            int triggered = triggerVisibleSupporters(serverPlayer);
            if (triggered > 0 && !serverPlayer.getAbilities().creativeMode) {
                stack.decrement(1);
            }
        }
        return ActionResult.SUCCESS;
    }

    /**
     * Every installed supporter armor stand in the player's view cone and with
     * an unobstructed line of sight becomes a fixed flare point. Nothing is
     * spawned at the player or at arbitrary clicked coordinates.
     */
    private static int triggerVisibleSupporters(ServerPlayerEntity user) {
        if (!(user.getWorld() instanceof ServerWorld world)) return 0;

        Vec3d eye = user.getEyePos();
        Vec3d look = user.getRotationVec(1.0F).normalize();
        Box searchArea = user.getBoundingBox().expand(VIEW_RANGE);

        List<ArmorStandEntity> visible = world.getEntitiesByType(
                EntityType.ARMOR_STAND, searchArea,
                stand -> stand.getCommandTags().contains("ultrasmod_supporter")
                        && isVisibleToPlayer(world, user, eye, look, stand)
        );

        if (visible.isEmpty()) {
            user.sendMessage(Text.literal("시야 안에 설치된 응원 거치대가 없습니다. 홍염은 응원 거치대 위치에서만 점화됩니다."), true);
            return 0;
        }

        int density = Math.max(1, Math.min(2,
                10 / (int) Math.ceil(Math.sqrt(visible.size()))));
        int interval = Math.min(5, 2 + visible.size() / 28);
        long now = world.getTime();
        List<Flare> active = ACTIVE_FLARES.computeIfAbsent(world, key -> new ArrayList<>());

        for (ArmorStandEntity stand : visible) {
            active.add(new Flare(stand, now, density, interval));
        }

        user.sendMessage(Text.literal(
                "홍염 점화 · 지정된 응원 위치 " + visible.size() + "곳"
        ), true);
        return visible.size();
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

    /** Called once per server-world tick. All visible effects use mod-owned particles. */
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

            double expansion = 0.18 + Math.min(1.35, age * 0.006);
            double swayX = Math.sin((age + flare.phase) * 0.105) * 0.28;
            double swayZ = Math.cos((age + flare.phase) * 0.087) * 0.24;

            // Bright, compact hot centre at the exact installed stand position.
            world.spawnParticles(UltrasMod.RED_FLARE_CORE, true, true,
                    flare.x, flare.y + 0.62, flare.z,
                    flare.density * 3, 0.14, 0.20, 0.14, 0.012);

            // Dense red smoke rises in overlapping billows rather than a firework burst.
            for (int height = 1; height <= PLUME_HEIGHT; height += 3) {
                double heightProgress = height / (double) PLUME_HEIGHT;
                double layerWave = Math.sin((age + flare.phase) * 0.105 + height * 0.24) * 0.12;
                double radius = expansion * (0.34 + heightProgress * 0.56);
                int count = flare.density * (heightProgress < 0.55 ? 5 : 4);
                world.spawnParticles(UltrasMod.RED_FLARE_SMOKE, true, true,
                        flare.x + swayX + layerWave,
                        flare.y + height,
                        flare.z + swayZ - layerWave,
                        count, radius, 1.05, radius, 0.020);
            }

            // Dark ash-grey smoke gradually replaces the red body near the top.
            for (int height = 10; height <= PLUME_HEIGHT + 5; height += 5) {
                double heightProgress = height / (double) (PLUME_HEIGHT + 5);
                double radius = expansion * (0.42 + heightProgress * 0.72);
                world.spawnParticles(UltrasMod.RED_FLARE_ASH, true, true,
                        flare.x + swayX * 1.25,
                        flare.y + height,
                        flare.z + swayZ * 1.25,
                        flare.density * 3, radius, 1.45, radius, 0.014);
            }
        }

        if (flares.isEmpty()) ACTIVE_FLARES.remove(world);
    }
}
