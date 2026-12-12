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

    /** Side-to-side component of the figure-eight pole-tip path. */
    public float getSwingSideAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        return (float) (Math.sin(getSwingPhase(tickDelta)) * 27.0);
    }

    /** Perpendicular component at twice the frequency completes the figure-eight path. */
    public float getSwingDepthAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        return (float) (Math.sin(getSwingPhase(tickDelta) * 2.0) * 18.0);
    }

    /** Continuous axial roll makes the pole turn over and carries the cloth's pinned seam around it. */
    public float getPoleRollAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        // Faster axial roll plus a small oscillation makes the pole turn the cloth over decisively.
        double phase = getSwingPhase(tickDelta);
        return (float) Math.toDegrees(phase * 1.65 + Math.sin(phase * 2.0) * 0.34);
    }

    /** Vertical travel synchronized with the second lobe of the figure-eight swing. */
    public float getSwingVerticalOffset(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        // Add a pronounced vertical beat to the sideways figure-eight pole path.
        return (float) (Math.sin(getSwingPhase(tickDelta) * 2.0 + 0.45) * 0.88);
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
