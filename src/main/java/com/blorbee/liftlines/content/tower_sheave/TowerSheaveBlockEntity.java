package com.blorbee.liftlines.content.tower_sheave;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.phys.AABB;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

public class TowerSheaveBlockEntity extends SmartBlockEntity {
    @Nullable private BlockPos owner;
    @Nullable private UUID cableId;

    public TowerSheaveBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    @Nullable
    public BlockPos getOwner() {
        return owner;
    }

    public boolean isAvailable() {
        return cableId == null;
    }

    public boolean belongsTo(@Nullable UUID id) {
        return id != null && id.equals(cableId);
    }

    public void claim(BlockPos wheel, UUID id) {
        owner = wheel.immutable();
        cableId = id;
        setChanged();
        sendData();
    }

    public void release(UUID id) {
        if (!belongsTo(id))
            return;

        owner = null;
        cableId = null;
        setChanged();
        sendData();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || owner == null || cableId == null || !level.isLoaded(owner))
            return;

        if (
            !(level.getBlockEntity(owner) instanceof CableWheelBlockEntity wheel)
                || !belongsTo(wheel.getCableId())
                || wheel.getSheaves().stream().noneMatch(pair -> pair.contains(worldPosition))
        )
            release(cableId);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (owner != null && cableId != null) {
            tag.putLong("CableOwner", owner.asLong());
            tag.putUUID("CableId", cableId);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        owner = tag.contains("CableOwner") ? BlockPos.of(tag.getLong("CableOwner")) : null;
        cableId = tag.hasUUID("CableId") ? tag.getUUID("CableId") : null;
    }
}
