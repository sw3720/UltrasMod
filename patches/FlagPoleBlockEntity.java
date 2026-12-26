package kr.ultrasmod.block.entity;

import kr.ultrasmod.UltrasMod;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

/** Stores the individually phased, hand-waved motion of a supporter flag. */
public class FlagPoleBlockEntity extends BlockEntity {
    public static final int MOTION_FIGURE_EIGHT = 0;
    public static final int MOTION_OVERHEAD_CIRCLE = 1;

    private boolean swinging = true;
    private int motionMode = MOTION_FIGURE_EIGHT;
    private int customDesignId;

    public FlagPoleBlockEntity(BlockPos pos, BlockState state) {
        super(UltrasMod.FLAG_POLE_BLOCK_ENTITY, pos, state);
    }

    public boolean toggleSwinging() {
        swinging = !swinging;
        markDirty();
        if (getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.getChunkManager().markForUpdate(getPos());
        }
        return swinging;
    }

    public boolean isSwinging() {
        return swinging;
    }

    public int getMotionMode() {
        return motionMode;
    }

    /** Cycle the motion pattern for this flag only; persisted to its block entity. */
    public int cycleMotionMode() {
        motionMode = (motionMode + 1) % 2;
        markDirty();
        if (getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.getChunkManager().markForUpdate(getPos());
        }
        return motionMode;
    }

    public int getCustomDesignId() {
        return customDesignId;
    }

    public void setCustomDesignId(int designId) {
        customDesignId = Math.max(0, designId);
        markDirty();
        if (getWorld() instanceof ServerWorld serverWorld) {
            serverWorld.getChunkManager().markForUpdate(getPos());
        }
    }

    /** Stable per-block seed: nearby flags do not share the same rhythm or starting point. */
    private double getMotionSeed() {
        long value = getPos().asLong();
        value ^= value >>> 33;
        value *= 0xff51afd7ed558ccdL;
        value ^= value >>> 33;
        value *= 0xc4ceb9fe1a85ec53L;
        value ^= value >>> 33;
        return ((value >>> 11) * 0x1.0p-53) * Math.PI * 2.0;
    }

    private double getMotionSpeed() {
        long value = getPos().asLong() * 0x9e3779b97f4a7c15L;
        value ^= value >>> 29;
        double variation = ((value >>> 12) & 0xffffL) / 65535.0;
        // Each planted flag gets a noticeably different hand-swing pace.
        return 0.82 + variation * 0.15;
    }

    /** Shared phase for the pole and fabric, with a subtle uneven human rhythm. */
    public double getMotionPhase(float tickDelta) {
        if (getWorld() == null) return getMotionSeed();
        double seed = getMotionSeed();
        double raw = (getWorld().getTime() + tickDelta) * 0.068 * getMotionSpeed() + seed;
        // A hand rhythm is never a perfect metronome: add several uneven corrections.
        return raw;
    }

    /** Secondary axis gives the upright/lowered pole stroke a restrained figure-eight path. */
    public float getSwingSideAngle(float tickDelta) {
        if (!swinging || getWorld() == null || motionMode != MOTION_FIGURE_EIGHT) return 0.0f;
        double p = getMotionPhase(tickDelta);
        return (float) (8.5 * Math.sin(2.0 * p));
    }

    /**
     * Main planted-base stroke: 0° is fully raised/upright and 80° is the lowered,
     * near-horizontal position. The pole returns to the exact upright position each cycle.
     */
    public float getSwingDepthAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        if (motionMode == MOTION_OVERHEAD_CIRCLE) return 30.0f;
        double p = getMotionPhase(tickDelta);
        return (float) (40.0 * (1.0 - Math.cos(p)));
    }

    /** Small installed pennants use their own gentler mast motion. */
    public float getCompactSwayAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        return (float) (5.0 * Math.sin(getMotionPhase(tickDelta)));
    }

    public float getCompactSideSwayAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        return (float) (2.4 * Math.sin(getMotionPhase(tickDelta) * 2.0 + 0.35));
    }

    /** Azimuth of the overhead O-shaped motion. */
    public float getOverheadOrbitAngle(float tickDelta) {
        if (!swinging || getWorld() == null || motionMode != MOTION_OVERHEAD_CIRCLE) return 0.0f;
        return (float) Math.toDegrees(getMotionPhase(tickDelta));
    }

    /** Inertial lift: during the downstroke the loose edge continues upward. */
    public float getClothInertiaLift(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getMotionPhase(tickDelta);
        if (motionMode == MOTION_OVERHEAD_CIRCLE) {
            return (float) (1.0 + 0.18 * Math.sin(p));
        }
        // Cloth momentum builds smoothly as the pole approaches either end of its stroke.
        // The lift peaks slightly after the pole leans, then fades rather than snapping off.
        return (float) (0.16 + 1.45 * Math.abs(Math.sin(p - 0.32)));
    }

    /** No axial spin: prevents the cloth from winding around the pole. */
    public float getPoleRollAngle(float tickDelta) {
        return 0.0f;
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        nbt.putBoolean("Swinging", swinging);
        nbt.putInt("MotionMode", motionMode);
        nbt.putInt("CustomDesignId", customDesignId);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        swinging = !nbt.contains("Swinging") || nbt.getBoolean("Swinging");
        motionMode = Math.floorMod(nbt.getInt("MotionMode"), 2);
        customDesignId = Math.max(0, nbt.getInt("CustomDesignId"));
    }

    @Override
    public NbtCompound toInitialChunkDataNbt(RegistryWrapper.WrapperLookup registries) {
        return createNbt(registries);
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }
}
