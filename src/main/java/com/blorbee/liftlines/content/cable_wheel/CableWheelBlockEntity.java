package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.content.cable.CablePhysicsObject;
import com.blorbee.liftlines.content.cable_wheel.client.CableRenderEvents;
import net.createmod.catnip.platform.CatnipServices;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.network.chat.Component;
import com.simibubi.create.foundation.utility.CreateLang;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class CableWheelBlockEntity extends KineticBlockEntity {
    public static final double CABLE_RADIUS = 2.10;
    public static final double GUIDE_LENGTH = 0.75;
    private static final int MAX_DISTANCE = 128;

    @Nullable private BlockPos linkedPos;
    private boolean cableOwner;
    private String cableType = "";
    private double cablePhase;

    private CablePhysicsObject left;
    private CablePhysicsObject right;
    private List<Vector3d> leftPoints = List.of();
    private List<Vector3d> rightPoints = List.of();
    private List<Vector3d> previousLeftPoints = List.of();
    private List<Vector3d> previousRightPoints = List.of();

    private long snapshotTimeNanos;

    public CableWheelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private float getCableLoad() {
        return 1.0f;
    }

    @Override
    public float calculateStressApplied() {
        float impact = linkedPos == null || cableOwner ? 2.0f * getCableLoad() : 0;
        lastStressApplied = impact;
        return impact;
    }

    @Override
    public void initialize() {
        super.initialize();
        if (level == null || level.isClientSide)
            return;

        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0)
                    continue;

                BlockPos partPos = worldPosition.offset(x, 0, z);
                if (!level.isLoaded(partPos))
                    return;

                BlockState state = level.getBlockState(partPos);
                if (state.getBlock() instanceof CableWheelPartBlock && CableWheelPartBlock.getWheelPos(partPos, state).equals(worldPosition))
                    continue;
                if (!state.canBeReplaced())
                    return;
            }
        }

        level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    public boolean isLinked() {
        return linkedPos != null;
    }
    public boolean hasActiveSpans() {
        return left != null && left.isActive() && right != null && right.isActive();
    }
    public boolean ownsCable() {
        return cableOwner;
    }
    @Nullable
    public BlockPos getLinkedPos() {
        return linkedPos;
    }
    public double getCablePhase() {
        return cablePhase;
    }
    public List<Vector3d> getLeftPoints() {
        return leftPoints;
    }
    public List<Vector3d> getRightPoints() {
        return rightPoints;
    }
    public List<Vector3d> getInterpolatedLeftPoints(float partialTick) {
        return interpolate(previousLeftPoints, leftPoints, snapshotInterpolation());
    }
    public List<Vector3d> getInterpolatedRightPoints(float partialTick) {
        return interpolate(previousRightPoints, rightPoints, snapshotInterpolation());
    }

    private float snapshotInterpolation() {
        if (snapshotTimeNanos == 0)
            return 1;
        return (float) Math.clamp((System.nanoTime() - snapshotTimeNanos) / 50000000.0, 0.0, 1.0);
    }

    private static List<Vector3d> interpolate(List<Vector3d> previous, List<Vector3d> current, float partialTick) {
        if (previous.size() != current.size())
            return current;
        List<Vector3d> result = new ArrayList<>(current.size());
        for (int i = 0; i < current.size(); i++)
            result.add(new Vector3d(previous.get(i)).lerp(current.get(i), partialTick));
        return result;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        if (linkedPos == null || cableOwner)
            return super.addToGoggleTooltip(tooltip, sneaking);
        if (!IRotate.StressImpact.isEnabled())
            return false;

        CreateLang.translate("gui.goggles.kinetic_stats").forGoggles(tooltip);
        addStressImpactStats(tooltip, 2.0f * getCableLoad());

        return true;
    }

    public boolean connect(CableWheelBlockEntity other, String itemId) {
        if (level == null || level.isClientSide || other == this || other.getLevel() != level || isLinked() || other.isLinked())
            return false;

        if (
            !getBlockState().getBlock().equals(other.getBlockState().getBlock()) ||
            !((CableWheelBlock) getBlockState().getBlock()).canConnectCable(level, worldPosition, getBlockState()) ||
            !((CableWheelBlock) other.getBlockState().getBlock()).canConnectCable(level, other.worldPosition, other.getBlockState())
        )
            return false;

        double horizontal = Math.hypot(other.worldPosition.getX() - worldPosition.getX(), other.worldPosition.getZ() - worldPosition.getZ());
        if (horizontal < CABLE_RADIUS * 2 + GUIDE_LENGTH * 2 || worldPosition.distSqr(other.worldPosition) > MAX_DISTANCE * MAX_DISTANCE)
            return false;
        if (getSpeed() != 0 && other.getSpeed() != 0 && getSpeed() != other.getSpeed())
            return false;

        detachKinetics();
        other.detachKinetics();

        cableType = itemId;
        other.cableType = itemId;

        linkedPos = other.worldPosition.immutable();
        other.linkedPos = worldPosition.immutable();

        cableOwner = true;
        other.cableOwner = false;

        setChanged();
        other.setChanged();

        sendData();
        other.sendData();

        attachKinetics();
        other.attachKinetics();

        return true;
    }

    @Override
    public List<BlockPos> addPropagationLocations(IRotate block, BlockState state, List<BlockPos> neighbours) {
        if (linkedPos != null && level != null && level.isLoaded(linkedPos))
            neighbours.add(linkedPos);
        return super.addPropagationLocations(block, state, neighbours);
    }

    @Override
    public float propagateRotationTo(KineticBlockEntity target, BlockState from, BlockState to, BlockPos diff, boolean axes, boolean cogs) {
        if (target instanceof CableWheelBlockEntity && target.getBlockPos().equals(linkedPos))
            return 1;
        return super.propagateRotationTo(target, from, to, diff, axes, cogs);
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null)
            return;

        if (level.isClientSide) {
            CatnipServices.PLATFORM.executeOnClientOnly(() -> () -> CableRenderEvents.track(this));
            if (!cableOwner || linkedPos == null)
                return;

            cablePhase = (cablePhase + getSpeed() * Math.PI / 600 * CABLE_RADIUS) % 1.0;
            return;
        }

        if (!cableOwner || linkedPos == null)
            return;

        if (!level.isLoaded(linkedPos)) {
            stopPhysics();
            return;
        }

        if (!(level.getBlockEntity(linkedPos) instanceof CableWheelBlockEntity other) || !worldPosition.equals(other.linkedPos)) {
            disconnect();
            return;
        }

        SubLevelPhysicsSystem system = SubLevelPhysicsSystem.get(level);
        if (system == null)
            return;

        if (left == null || right == null || !left.isActive() || !right.isActive()) {
            stopPhysics();
            Vector3d a = center(worldPosition);
            Vector3d b = center(linkedPos);

            Vector3d forward = new Vector3d(b.x - a.x, 0, b.z - a.z).normalize();
            Vector3d side = new Vector3d(-forward.z, 0, forward.x).mul(CABLE_RADIUS);
            Vector3d start = new Vector3d(a).fma(GUIDE_LENGTH, forward);
            Vector3d end = new Vector3d(b).fma(-GUIDE_LENGTH, forward);

            left = new CablePhysicsObject(new Vector3d(start).add(side), new Vector3d(end).add(side), 0);
            right = new CablePhysicsObject(new Vector3d(start).sub(side), new Vector3d(end).sub(side), 0);

            if (
                !system.getTicketManager().wouldBeLoaded(level, left) ||
                !system.getTicketManager().wouldBeLoaded(level, right)
            ) {
                left = null; right = null;
                return;
            }

            system.addObject(left);
            system.addObject(right);
        }

        cablePhase = (cablePhase + getSpeed() * Math.PI / 600 * CABLE_RADIUS) % 1.0;
        if (level.getGameTime() % 20 == 0)
            setChanged();

        left.updateFromPhysics();
        right.updateFromPhysics();

        leftPoints = copyPoints(left.getPoints());
        rightPoints = copyPoints(right.getPoints());

        sendCableSnapshot();
    }

    private void sendCableSnapshot() {
        if (!(level instanceof ServerLevel server))
            return;

        CompoundTag tag = new CompoundTag();
        tag.putBoolean("CableSnapshotOnly", true);
        tag.put("LeftCable", writePoints(leftPoints));
        tag.put("RightCable", writePoints(rightPoints));

        ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this, (ignored, registries) -> tag);
        for (ServerPlayer player : server.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false))
            player.connection.send(packet);
    }

    private void readCableSnapshot(CompoundTag tag) {
        List<Vector3d> nextLeft = readPoints(tag.getList("LeftCable", Tag.TAG_COMPOUND));
        List<Vector3d> nextRight = readPoints(tag.getList("RightCable", Tag.TAG_COMPOUND));

        previousLeftPoints = leftPoints.size() == nextLeft.size() ? leftPoints : nextLeft;
        previousRightPoints = rightPoints.size() == nextRight.size() ? rightPoints : nextRight;
        leftPoints = nextLeft;
        rightPoints = nextRight;
        snapshotTimeNanos = System.nanoTime();
    }

    private static Vector3d center(BlockPos pos) {
        return new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    private static List<Vector3d> copyPoints(List<Vector3d> points) {
        List<Vector3d> copy = new ArrayList<>(points.size());
        for (Vector3dc point : points)
            copy.add(new Vector3d(point));
        return copy;
    }

    private void stopPhysics() {
        if (level != null && !level.isClientSide) {
            SubLevelPhysicsSystem system = SubLevelPhysicsSystem.get(level);
            if (system != null) {
                if (left != null && left.isActive())
                    system.removeObject(left);
                if (right != null && right.isActive())
                    system.removeObject(right);
            }
        }
        left = null; right = null;
    }

    public void disconnect() {
        if (level == null || level.isClientSide)
            return;

        BlockPos previous = linkedPos;
        stopPhysics();
        detachKinetics();

        linkedPos = null;
        cableOwner = false;
        cableType = "";

        leftPoints = List.of();
        rightPoints = List.of();

        setChanged();
        sendData();

        if (previous != null && level.isLoaded(previous) && level.getBlockEntity(previous) instanceof CableWheelBlockEntity other && worldPosition.equals(other.linkedPos)) {
            other.detachKinetics();
            other.linkedPos = null;
            other.cableOwner = false;
            other.cableType = "";

            other.stopPhysics();
            other.setChanged();
            other.sendData();
            other.attachKinetics();
        }

        attachKinetics();
    }
    @Override
    public void remove() {
        stopPhysics();
        super.remove();
    }

    @Override
    public void invalidate() {
        stopPhysics();
        super.invalidate();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (linkedPos != null)
            tag.putLong("CableWheel", linkedPos.asLong());
        tag.putBoolean("CableOwner", cableOwner);
        tag.putString("CableType", cableType);
        tag.putDouble("CablePhase", cablePhase);
        if (clientPacket && cableOwner) {
            tag.put("LeftCable", writePoints(leftPoints));
            tag.put("RightCable", writePoints(rightPoints));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (clientPacket && tag.getBoolean("CableSnapshotOnly")) {
            readCableSnapshot(tag);
            return;
        }

        super.read(tag, registries, clientPacket);
        linkedPos = tag.contains("CableWheel") ? BlockPos.of(tag.getLong("CableWheel")) : null;
        cableOwner = tag.getBoolean("CableOwner");
        cableType = tag.getString("CableType");
        cablePhase = tag.getDouble("CablePhase");
        if (clientPacket) {
            readCableSnapshot(tag);
        }
    }

    private static ListTag writePoints(List<Vector3d> points) {
        ListTag list = new ListTag();
        for (Vector3dc p : points) {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("x", p.x());
            tag.putDouble("y", p.y());
            tag.putDouble("z", p.z());
            list.add(tag);
        }
        return list;
    }

    private static List<Vector3d> readPoints(ListTag list) {
        List<Vector3d> result = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag p = list.getCompound(i);
            result.add(new Vector3d(p.getDouble("x"), p.getDouble("y"), p.getDouble("z")));
        }
        return result;
    }

    public AABB getWheelRenderBoundingBox() {
        return new AABB(worldPosition).inflate(CABLE_RADIUS + 0.7, 1.0, CABLE_RADIUS + 0.7);
    }

    @Override
    public AABB getRenderBoundingBox() {
        AABB box = getWheelRenderBoundingBox();
        if (!cableOwner || linkedPos == null)
            return box;

        box = box.minmax(new AABB(linkedPos).inflate(CABLE_RADIUS + 0.7, 1.0, CABLE_RADIUS + 0.7));
        for (Vector3dc point : leftPoints)
            box = box.minmax(new AABB(point.x() - 0.25, point.y() - 0.25, point.z() - 0.25, point.x() + 0.25, point.y() + 0.25, point.z() + 0.25));
        for (Vector3dc point : rightPoints)
            box = box.minmax(new AABB(point.x() - 0.25, point.y() - 0.25, point.z() - 0.25, point.x() + 0.25, point.y() + 0.25, point.z() + 0.25));

        return box;
    }
}














