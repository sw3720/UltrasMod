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

    public float getSwingAngle(float tickDelta) {
        if (!swinging || getWorld() == null) return 0.0f;
        double time = getWorld().getTime() + tickDelta;
        return (float) (Math.sin(time * 0.13) * 34.0);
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
