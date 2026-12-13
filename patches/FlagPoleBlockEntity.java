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
    private boolean swinging = true;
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
        return 0.72 + variation * 0.55;
    }

    /** Shared phase for the pole and fabric, with a subtle uneven human rhythm. */
    public double getMotionPhase(float tickDelta) {
        if (getWorld() == null) return getMotionSeed();
        double seed = getMotionSeed();
        double raw = (getWorld().getTime() + tickDelta) * 0.061 * getMotionSpeed() + seed;
        // A hand rhythm is never a perfect metronome: add several uneven corrections.
        return raw + 0.16 * Math.sin(raw * 0.41 + seed * 0.7)
                + 0.07 * Math.sin(raw * 0.93 + seed * 1.4)
                + 0.035 * Math.sin(raw * 1.71 + seed * 2.2);
    }

    /** Broad side stroke; the second harmonic makes the pole trace a tall figure-eight. */
    public float getSwingSideAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getMotionPhase(tickDelta);
        double seed = getMotionSeed();
        return (float) (25.0 * Math.sin(p + seed * 0.13)
                + 6.5 * Math.sin(2.13 * p + 0.8 + seed * 0.31)
                + 4.5 * Math.sin(0.53 * p + seed * 0.77));
    }

    /** Smaller fore/aft movement keeps the pole from looking like a rigid metronome. */
    public float getSwingDepthAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getMotionPhase(tickDelta);
        double seed = getMotionSeed();
        return (float) (12.0 * Math.sin(0.93 * p + 1.1 + seed * 0.2)
                + 3.5 * Math.sin(1.83 * p + seed * 0.47)
                + 1.8 * Math.sin(0.41 * p + seed));
    }

    /** Limited twist only; no continuous spinning that winds the flag around the pole. */
    public float getPoleRollAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getMotionPhase(tickDelta);
        double seed = getMotionSeed();
        return (float) (8.5 * Math.sin(2.04 * p + seed)
                + 3.0 * Math.sin(3.11 * p + seed * 0.6));
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        nbt.putBoolean("Swinging", swinging);
        nbt.putInt("CustomDesignId", customDesignId);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        swinging = !nbt.contains("Swinging") || nbt.getBoolean("Swinging");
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
