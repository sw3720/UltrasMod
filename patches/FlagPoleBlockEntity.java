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

/** Stores the movement state for the pivoting supporter flag cloth. */
public class FlagPoleBlockEntity extends BlockEntity {
    private boolean swinging = true;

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

    private double getSwingPhase(float tickDelta) {
        return (getWorld() == null ? 0.0 : getWorld().getTime() + tickDelta) * 0.075;
    }

    /** Small irregular sideways tilt; the main movement is vertical, not a figure-eight. */
    public float getSwingSideAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getSwingPhase(tickDelta);
        return (float) (Math.sin(p * 0.71 + 0.35 * Math.sin(p * 0.23)) * 7.5
                + Math.sin(p * 1.37 + 1.8) * 2.2);
    }

    /** Gentle fore/aft pitch layered over the up/down pole stroke. */
    public float getSwingDepthAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getSwingPhase(tickDelta);
        return (float) (Math.sin(p * 0.93 + 0.6 * Math.sin(p * 0.19 + 1.1)) * 5.5);
    }

    /** Irregular axial twist gives the cloth occasional turns without a fixed beat. */
    public float getPoleRollAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getSwingPhase(tickDelta);
        double warped = p + 0.22 * Math.sin(p * 0.31 + 0.4);
        return (float) Math.toDegrees(warped * 0.92 + Math.sin(warped * 0.63 + 1.7) * 0.26);
    }

    /**
     * Main flagpole stroke: broad up/down travel with a deliberately uneven rhythm.
     * The slow phase modulation prevents a mechanical metronome-like loop.
     */
    public float getSwingVerticalOffset(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double p = getSwingPhase(tickDelta);
        double warped = p + 0.24 * Math.sin(p * 0.29 + 0.8)
                + 0.09 * Math.sin(p * 0.53 + 2.1);
        return (float) (0.82 * Math.sin(warped)
                + 0.20 * Math.sin(warped * 1.73 + 0.9)
                + 0.10 * Math.sin(warped * 0.47 + 2.4));
    }

    /** Vertical acceleration in blocks/s²; the cloth reacts in the opposite direction by inertia. */
    public float getSwingVerticalAcceleration(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        final float hTicks = 0.10f;
        float before = getSwingVerticalOffset(tickDelta - hTicks);
        float now = getSwingVerticalOffset(tickDelta);
        float after = getSwingVerticalOffset(tickDelta + hTicks);
        double hSeconds = hTicks / 20.0;
        return (float) ((after - 2.0 * now + before) / (hSeconds * hSeconds));
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        nbt.putBoolean("Swinging", swinging);
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        swinging = !nbt.contains("Swinging") || nbt.getBoolean("Swinging");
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
