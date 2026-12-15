package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.registry.CLLSoundEvents;
import com.blorbee.liftlines.content.cable.CablePhysicsObject;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.blorbee.liftlines.content.cable.CablePath;
import com.blorbee.liftlines.content.cable.CableRoute;
import com.blorbee.liftlines.content.cable.CableItem;
import com.blorbee.liftlines.content.cable.CableStrength;
import com.blorbee.liftlines.config.ServerConfig;
import com.blorbee.liftlines.data.CLLAdvancements;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.content.cable.CableSpanLoad;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlockEntity;
import com.blorbee.liftlines.content.cable.CableLoopPosition;
import net.minecraft.ChatFormatting;
import com.blorbee.liftlines.content.cable.CableLoadDeflection;
import com.blorbee.liftlines.content.cable.CableWorldCollision;
import com.blorbee.liftlines.content.cable_grip.CableGripBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.client.CableRenderEvents;
import net.createmod.catnip.platform.CatnipServices;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;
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
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.List;
import java.util.Set;
import java.util.Collections;
import java.util.WeakHashMap;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.world.level.Level;

public class CableWheelBlockEntity extends GeneratingKineticBlockEntity {
    public static final double CABLE_RADIUS = 2.10;
    public static final double GUIDE_LENGTH = 0.75;

    private static final double REFERENCE_WEIGHT = 12;
    private static final double LOAD_SENSITIVITY = 12;
    private static final double LOAD_EXPONENT = 1.25;
    private static final int OVERLOAD_TICKS_TO_SNAP = 10;
    public static final double MIN_GRIP_SPACING = 1.0;

    @Nullable private BlockPos linkedPos;
    @Nullable private UUID linkedSubLevelId;
    private boolean receivingLinkedRotation;
    private float linkedRotationSpeed;
    private float linkedRotationCapacity;
    private float linkedRemoteStress;
    @Nullable private Long observedBridgeNetwork;
    private boolean cableOwner;
    private String cableType = "";
    private int cableCost;
    private double cablePhase;
    private double cableTravel;
    private UUID liftBuilder;
    private boolean blockedByGrip;
    private float cableLoad = 1;
    private float publishedImpact = Float.NaN;
    @Nullable private UUID cableId;
    private static final Set<CableWheelBlockEntity> LOADED_WHEELS = Collections.newSetFromMap(new WeakHashMap<>());

    private final List<CablePhysicsObject> leftSpans = new ArrayList<>();
    private final List<CablePhysicsObject> rightSpans = new ArrayList<>();
    private List<Vector3d> leftPoints = List.of();
    private List<Vector3d> rightPoints = List.of();
    private List<Vector3d> previousLeftPoints = List.of();
    private List<Vector3d> previousRightPoints = List.of();

    private long snapshotTimeNanos;

    public static List<CableWheelBlockEntity> loadedCableOwners(Level level) {
        return LOADED_WHEELS.stream().filter(wheel -> wheel.level == level && !wheel.isRemoved() && wheel.cableOwner).toList();
    }

    @Nullable
    public UUID getCableId() {
        return cableId;
    }

    private record GripLoad(UUID carriageId, Vector3d position, double mass, long tick, double travel, boolean blocked) {}
    private final Map<CableGripBlockEntity, GripLoad> gripLoads = new WeakHashMap<>();
    private final List<CableLoadDeflection> leftLoads = new ArrayList<>();
    private final List<CableLoadDeflection> rightLoads = new ArrayList<>();
    private int[] overloadTicks = new int[0];
    private List<CableRoute.Pair> sheaves = List.of();
    private List<CableRoute.Pair> indexedSheaves;
    private boolean pendingSheaveReprojection;
    private List<Vector3d> supportOffsets = List.of();
    private int supportMovementTicks;

    public void reportGripLoad(CableGripBlockEntity grip, UUID carriageId, Vector3dc position, double mass, boolean blocked) {
        if (level != null && !level.isClientSide && cableOwner)
            gripLoads.put(grip, new GripLoad(carriageId, new Vector3d(position), mass, level.getGameTime(), cableTravel, blocked));
    }

    private List<CableLoadDeflection.Load> currentGripLoads() {
        gripLoads.entrySet().removeIf(entry -> entry.getKey().isRemoved() || level.getGameTime() - entry.getValue().tick() > 2);
        Map<UUID, Integer> counts = new HashMap<>();
        for (GripLoad load : gripLoads.values())
            if (Double.isFinite(load.mass()) && load.mass() > 0)
                counts.merge(load.carriageId(), 1, Integer::sum);

        List<CableLoadDeflection.Load> loads = new ArrayList<>();
        for (GripLoad load : gripLoads.values())
            if (Double.isFinite(load.mass()) && load.mass() > 0)
                loads.add(new CableLoadDeflection.Load(load.position(), load.mass() / counts.get(load.carriageId())));

        return loads;
    }

    public boolean hasGripNear(CablePath path, double position, @Nullable CableGripBlockEntity excluded) {
        if (path.length() <= 0)
            return false;
        for (var entry : gripLoads.entrySet()) {
            if (entry.getKey() == excluded || entry.getKey().isRemoved() || level.getGameTime() - entry.getValue().tick() > 2)
                continue;
            double other = CableLoopPosition.advance(path.closestDistance(entry.getValue().position()), cableTravel - entry.getValue().travel(), path.length());
            double separation = Math.abs(CableLoopPosition.wrap(position, path.length()) - other);
            if (Math.min(separation, path.length() - separation) < MIN_GRIP_SPACING)
                return true;
        }
        return false;
    }

    public static float calculateLoad(double effectiveWeight) {
        return (float) (1 + LOAD_SENSITIVITY * Math.pow(Math.max(0, effectiveWeight) / REFERENCE_WEIGHT, LOAD_EXPONENT));
    }

    public double getCableTravel() {
        return cableTravel;
    }

    private void updateGripState(CableWheelBlockEntity other) {
        gripLoads.entrySet().removeIf(entry -> entry.getKey().isRemoved() || level.getGameTime() - entry.getValue().tick() > 2);
        boolean blocked = gripLoads.values().stream().anyMatch(GripLoad::blocked);

        Map<UUID, Double> carriageWeights = new HashMap<>();
        for (GripLoad load : gripLoads.values()) {
            if (Double.isFinite(load.mass()) && load.mass() > 0)
                carriageWeights.merge(load.carriageId(), load.mass(), Math::max);
        }

        double weight = carriageWeights.values().stream().mapToDouble(Double::doubleValue).sum();
        float newLoad = calculateLoad(weight);
        boolean loadChanged = Float.compare(cableLoad, newLoad) != 0;
        boolean blockedChanged = blockedByGrip != blocked;
        if (!loadChanged && !blockedChanged)
            return;

        cableLoad = newLoad;
        blockedByGrip = blocked;
        other.cableLoad = newLoad;
        other.blockedByGrip = blocked;
        setChanged();
        other.setChanged();
        sendData();
        other.sendData();
    }

    public CableWheelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private float getCableLoad() {
        return cableLoad;
    }

    private float roundedImpact() {
        double loadMultiplier = ((CableWheelBlock) getBlockState().getBlock()).getLoadStressMultiplier();
        double impact = 2.0 * (1 + loadMultiplier * (getCableLoad() - 1));
        double speed = Math.abs(getTheoreticalSpeed());
        return speed == 0 ? (float) Math.round(impact) : (float) (Math.round(impact * speed) / speed);
    }

    @Override
    public float calculateStressApplied() {
        float impact = ownWheelImpact();
        if (isCrossSubLevelLink())
            impact = CableStressBridge.combinedImpact(impact, linkedRemoteStress, getTheoreticalSpeed());
        lastStressApplied = impact;
        return impact;
    }

    private float ownWheelImpact() {
        return linkedPos == null || cableOwner ? roundedImpact() : 0;
    }

    private float unbridgedStress() {
        float published = Float.isFinite(publishedImpact) ? publishedImpact : lastStressApplied;
        return CableStressBridge.localStress(stress, published, getTheoreticalSpeed(), ownWheelImpact());
    }

    @Override
    public float getGeneratedSpeed() {
        return receivingLinkedRotation ? linkedRotationSpeed : 0;
    }

    @Override
    public float calculateAddedStressCapacity() {
        float speed = Math.abs(getGeneratedSpeed());
        lastCapacityProvided = receivingLinkedRotation && speed > 1e-4f ? linkedRotationCapacity / speed : 0;
        return lastCapacityProvided;
    }

    private boolean isCrossSubLevelLink() {
        return level != null && linkedPos != null && !java.util.Objects.equals(linkedSubLevelId, SimulatedHelper.getContainingSubLevelId(this));
    }

    private String kineticEndpointKey() {
        UUID subLevel = SimulatedHelper.getContainingSubLevelId(this);
        return (subLevel == null ? "world" : subLevel.toString()) + ":" + worldPosition.asLong();
    }

    private boolean wouldCreateKineticLoop(CableWheelBlockEntity other) {
        if (other == null)
            return false;

        Set<Long> visitedNetworks = new HashSet<>();
        Set<CableWheelBlockEntity> visitedWheels = new HashSet<>();
        Deque<CableWheelBlockEntity> pending = new ArrayDeque<>();
        visitedWheels.add(this);
        visitedWheels.add(other);
        pending.add(other);
        while (!pending.isEmpty()) {
            CableWheelBlockEntity current = pending.removeFirst();
            if (hasNetwork() && current.hasNetwork() && Objects.equals(network, current.network))
                return true;

            if (current.hasNetwork() && visitedNetworks.add(current.network)) {
                for (CableWheelBlockEntity candidate : LOADED_WHEELS) {
                    if (candidate.level == level && candidate.hasNetwork()
                        && Objects.equals(candidate.network, current.network) && visitedWheels.add(candidate))
                        pending.add(candidate);
                }
            }

            CableWheelBlockEntity linked = current.resolveLinkedWheel();
            if (linked != null && visitedWheels.add(linked))
                pending.add(linked);
        }
        return false;
    }

    private void updateCrossSubLevelRotation() {
        if (!isCrossSubLevelLink()) {
            if (receivingLinkedRotation) {
                receivingLinkedRotation = false;
                linkedRotationSpeed = 0;
                linkedRotationCapacity = 0;
                linkedRemoteStress = 0;
                updateGeneratedRotation();
            }
            return;
        }

        CableWheelBlockEntity other = resolveLinkedWheel();
        if (other == null)
            return;

        boolean ourSource = hasSource() && !receivingLinkedRotation;
        boolean otherSource = other.hasSource() && !other.receivingLinkedRotation;
        boolean receive = !ourSource && otherSource;
        if (ourSource && otherSource) {
            float ourSpeed = getTheoreticalSpeed();
            float otherSpeed = other.getTheoreticalSpeed();
            receive = Math.abs(otherSpeed) > Math.abs(ourSpeed) + 1e-4f || Math.abs(Math.abs(otherSpeed) - Math.abs(ourSpeed)) <= 1e-4f && kineticEndpointKey().compareTo(other.kineticEndpointKey()) > 0;

            if (Math.signum(ourSpeed) != Math.signum(otherSpeed)) {
                CableWheelBlockEntity loser = receive ? this : other;
                if (loser.source != null && !loser.source.equals(loser.getBlockPos())
                    && !(level.getBlockState(loser.source).getBlock() instanceof CableWheelBlock)
                    && !(level.getBlockState(loser.source).getBlock() instanceof CableWheelPartBlock))
                    level.destroyBlock(loser.source, true);
                return;
            }
        }

        float nextSpeed = receive ? other.getTheoreticalSpeed() : 0;
        float nextCapacity = receive ? Math.max(0, other.capacity) : 0;
        float nextRemoteStress = receive || other.receivingLinkedRotation ? other.unbridgedStress() : 0;
        boolean speedChanged = receive != receivingLinkedRotation || Math.abs(nextSpeed - linkedRotationSpeed) > 1e-4f;
        boolean capacityChanged = Math.abs(nextCapacity - linkedRotationCapacity) > .01f;
        boolean stressChanged = Math.abs(nextRemoteStress - linkedRemoteStress) > .01f;
        if (!speedChanged && !capacityChanged && !stressChanged)
            return;

        receivingLinkedRotation = receive;
        linkedRotationSpeed = nextSpeed;
        linkedRotationCapacity = nextCapacity;
        linkedRemoteStress = nextRemoteStress;
        if (speedChanged)
            updateGeneratedRotation();
        else if (capacityChanged && hasNetwork())
            notifyStressCapacityChange(calculateAddedStressCapacity());
        if (stressChanged)
            updateNetworkImpact();

        setChanged();
        if (speedChanged || capacityChanged)
            sendData();
    }

    private void updateNetworkImpact() {
        if (!hasNetwork()) {
            publishedImpact = Float.NaN;
            return;
        }

        float impact = calculateStressApplied();
        if (Float.compare(publishedImpact, impact) == 0)
            return;

        publishedImpact = impact;
        getOrCreateNetwork().updateStressFor(this, impact);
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
        return !leftSpans.isEmpty() && rightSpans.size() == leftSpans.size() && leftPoints.size() >= 2 && rightPoints.size() >= 2;
    }

    public boolean ownsCable() {
        return cableOwner;
    }
    @Nullable
    public BlockPos getLinkedPos() {
        return linkedPos;
    }
    public boolean isCableBlocked() {
        return blockedByGrip;
    }
    public double getCablePhase() {
        return cablePhase;
    }
    public List<CableRoute.Pair> getSheaves() {
        return sheaves;
    }
    public CablePath getCablePath() {
        return createCablePath(leftPoints, rightPoints);
    }

    public CableStrength getCableStrength() {
        ResourceLocation type = ResourceLocation.tryParse(cableType);
        return type != null && BuiltInRegistries.ITEM.get(type) instanceof CableItem cable
            ? cable.getStrength() : CableStrength.IRON;
    }

    // used for ponders
    public void setVirtualCableType(String itemId) {
        if (isVirtual())
            cableType = itemId;
    }

    public void setVirtualCable(@Nullable BlockPos other, boolean owner, List<CableRoute.Pair> route) {
        if (!isVirtual())
            return;

        linkedPos = other;
        cableOwner = owner && other != null;
        sheaves = route;
        leftPoints = rightPoints = List.of();
        if (!cableOwner)
            return;

        CableRoute.Spans spans = CableRoute.spans(worldPosition, other, route, getCableRadius());
        leftPoints = virtualPoints(spans.left());
        rightPoints = virtualPoints(spans.right());
        if (!route.isEmpty()) {
            if (cableId == null)
                cableId = UUID.randomUUID();

            for (CableRoute.Pair pair : route) {
                for (boolean left : new boolean[]{true, false}) {
                    for (BlockPos pos : pair.row(left)) {
                        if (level.getBlockEntity(pos) instanceof TowerSheaveBlockEntity sheave)
                            sheave.claim(this, cableId);
                    }
                }
            }
        }
    }

    public void setVirtualPoints(List<Vector3d> left, List<Vector3d> right) {
        if (isVirtual() && cableOwner) {
            leftPoints = left;
            rightPoints = right;
        }
    }

    public void setVirtualRightPoints(List<Vector3d> points) {
        if (isVirtual() && cableOwner)
            rightPoints = points;
    }

    private static List<Vector3d> virtualPoints(List<CableRoute.Span> spans) {
        List<Vector3d> points = new ArrayList<>();
        for (CableRoute.Span span : spans) {
            points.add(span.start());
            points.add(span.end());
        }
        return points;
    }

    public CablePath createCablePath(List<Vector3d> left, List<Vector3d> right) {
        if (isVirtual())
            return linkedPos == null ? CablePath.empty() : CablePath.create(worldPosition, linkedPos, sheaves, left, right, getCableRadius());

        CableWheelBlockEntity other = resolveLinkedWheel();
        if (other == null) {
            if (linkedSubLevelId != null)
                return CablePath.empty();
            return CablePath.create(worldPosition, linkedPos, sheaves, left, right, getCableRadius());
        }

        for (CableRoute.Pair pair : sheaves) {
            if (pair.subLevelId() != null
                && SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pair.row(true).getFirst(), TowerSheaveBlockEntity.class) == null)
                return CablePath.empty();
        }

        return CablePath.createWorld(level, this, other, sheaves, left, right, getCableRadius());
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
        return interpolate(previousRightPoints, rightPoints, isVirtual() ? partialTick : snapshotInterpolation());
    }
    public double getCableRadius() {
        return ((CableWheelBlock) getBlockState().getBlock()).getCableRadius();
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
        boolean added = false;
        if (IRotate.StressImpact.isEnabled()) {
            CreateLang.translate("gui.goggles.kinetic_stats").forGoggles(tooltip);
            addStressImpactStats(tooltip, roundedImpact());
            added = true;
        }
        if (blockedByGrip) {
            tooltip.add(Component.empty());
            CreateLang.builder().add(Component.translatable("liftlines.gui.goggles.cable_blocked").withStyle(ChatFormatting.RED)).forGoggles(tooltip);
            added = true;
        }
        return added;
    }

    public boolean connect(CableWheelBlockEntity other, String itemId) {
        return connect(other, itemId, List.of(), 0);
    }

    public boolean connect(CableWheelBlockEntity other, String itemId, List<BlockPos> selections) {
        return connect(other, itemId, selections, 0);
    }

    public boolean connect(CableWheelBlockEntity other, String itemId, List<BlockPos> selections, int paidCost) {
        if (level == null || level.isClientSide || other == this || other.getLevel() != level || isLinked() || other.isLinked())
            return false;

        if (
            !getBlockState().getBlock().equals(other.getBlockState().getBlock()) ||
            !((CableWheelBlock) getBlockState().getBlock()).canConnectCable(level, worldPosition, getBlockState()) ||
            !((CableWheelBlock) other.getBlockState().getBlock()).canConnectCable(level, other.worldPosition, other.getBlockState())
        )
            return false;

        ResourceLocation cableLocation = ResourceLocation.tryParse(itemId);
        if (cableLocation == null || !(BuiltInRegistries.ITEM.get(cableLocation) instanceof CableItem cable))
            return false;

        Vector3d firstCenter = CableRoute.worldPosition(this, CableRoute.wheelCenter(worldPosition));
        Vector3d otherCenter = CableRoute.worldPosition(other, CableRoute.wheelCenter(other.worldPosition));
        double horizontal = Math.hypot(otherCenter.x - firstCenter.x, otherCenter.z - firstCenter.z);
        List<CableRoute.Pair> route = CableRoute.validate(level, worldPosition, selections, other.worldPosition, cable.getStrength());

        if (route == null || route.isEmpty() && horizontal < getCableRadius() * 2 + GUIDE_LENGTH * 2)
            return false;
        if (getSpeed() != 0 && other.getSpeed() != 0 && getSpeed() != other.getSpeed())
            return false;

        if (!Objects.equals(SimulatedHelper.getContainingSubLevelId(this), SimulatedHelper.getContainingSubLevelId(other))
            && wouldCreateKineticLoop(other))
            return false;

        for (CableRoute.Pair pair : route) {
            for (boolean left : new boolean[] {true, false}) {
                for (BlockPos pos : pair.row(left)) {
                    TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                    if (sheave == null || !sheave.isAvailable())
                        return false;
                }
            }
        }

        detachKinetics();
        other.detachKinetics();

        cableType = itemId;
        cableCost = Math.max(0, paidCost);
        other.cableType = itemId;
        other.cableCost = 0;
        cableId = UUID.randomUUID();
        other.cableId = cableId;

        linkedPos = other.worldPosition.immutable();
        linkedSubLevelId = SimulatedHelper.getContainingSubLevelId(other);
        other.linkedPos = worldPosition.immutable();
        other.linkedSubLevelId = SimulatedHelper.getContainingSubLevelId(this);

        indexedSheaves = null;
        cableOwner = true;
        other.cableOwner = false;
        sheaves = List.copyOf(route);
        other.sheaves = List.of();
        indexRoute();
        other.cableTravel = cableTravel;
        other.cableLoad = cableLoad;
        other.blockedByGrip = false;

        for (CableRoute.Pair pair : sheaves) {
            Direction.Axis axis = pair.left().getX() != pair.right().getX() ? Direction.Axis.X : Direction.Axis.Z;
            List<BlockPos> rollers = new ArrayList<>(pair.row(true));
            rollers.addAll(pair.row(false));
            for (BlockPos pos : rollers) {
                TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                BlockState sheaveState = sheave.getBlockState();
                level.setBlockAndUpdate(pos, sheaveState.setValue(com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock.AXIS, axis));
                sheave.claim(this, cableId);
            }
        }

        setChanged();
        other.setChanged();

        sendData();
        other.sendData();

        attachKinetics();
        other.attachKinetics();

        return true;
    }

    public void removeSheave(BlockPos pos) {
        if (level == null || level.isClientSide || !cableOwner || cableId == null)
            return;

        List<CableRoute.Pair> updated = new ArrayList<>(sheaves);
        for (int i = 0; i < updated.size(); i++) {
            CableRoute.Pair pair = updated.get(i);
            if (!pair.contains(pos))
                continue;

            CableRoute.Pair remaining = pair.without(pos);
            if (remaining.row(true).isEmpty() || remaining.row(false).isEmpty()) {
                disconnect(pos);
                return;
            }

            updated.set(i, remaining);
            CableWheelBlockEntity other = resolveLinkedWheel();
            if (other == null || !CableRoute.validWorldSpanGeometry(level, this, other, updated, getCableRadius())) {
                disconnect(pos);
                return;
            }

            sheaves = List.copyOf(updated);
            supportOffsets = List.of();
            supportMovementTicks = 0;
            pendingSheaveReprojection = true;
            stopPhysics();
            setChanged();
            sendData();
            return;
        }
    }

    public void refreshSheaveRows() {
        if (level == null || level.isClientSide || !cableOwner || cableId == null)
            return;

        for (CableRoute.Pair pair : sheaves) {
            for (BlockPos pos : pair.row(true))
                if (SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class) == null)
                    return;
            for (BlockPos pos : pair.row(false))
                if (SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class) == null)
                    return;
        }

        List<CableRoute.Pair> updated = new ArrayList<>(sheaves.size());
        for (CableRoute.Pair pair : sheaves)
            updated.add(CableRoute.discoverRows(level, pair, cableId));

        CableWheelBlockEntity other = resolveLinkedWheel();
        if (updated.equals(sheaves) || other == null || !CableRoute.validWorldSpanGeometry(level, this, other, updated, getCableRadius()))
            return;

        Set<BlockPos> claimed = new HashSet<>();
        for (CableRoute.Pair pair : updated) {
            List<BlockPos> rollers = new ArrayList<>(pair.row(true));
            rollers.addAll(pair.row(false));
            for (BlockPos pos : rollers) {
                TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                if (!claimed.add(pos) || sheave == null || !(sheave.isAvailable() || sheave.belongsTo(cableId)))
                    return;
            }
        }

        for (CableRoute.Pair pair : updated) {
            Direction.Axis axis = pair.left().getX() != pair.right().getX() ? Direction.Axis.X : Direction.Axis.Z;
            List<BlockPos> rollers = new ArrayList<>(pair.row(true));
            rollers.addAll(pair.row(false));
            for (BlockPos pos : rollers) {
                TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                if (sheave.isAvailable()) {
                    level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock.AXIS, axis));
                    sheave.claim(this, cableId);
                }
            }
        }

        sheaves = List.copyOf(updated);
        supportOffsets = List.of();
        supportMovementTicks = 0;
        pendingSheaveReprojection = true;
        stopPhysics();
        setChanged();
        sendData();
    }

    @Nullable
    private CableWheelBlockEntity resolveLinkedWheel() {
        if (level == null || linkedPos == null)
            return null;

        CableWheelBlockEntity wheel = SimulatedHelper.findBlockEntity(level, linkedSubLevelId, linkedPos, CableWheelBlockEntity.class);
        if (wheel == null || !java.util.Objects.equals(linkedSubLevelId, SimulatedHelper.getContainingSubLevelId(wheel)))
            return null;

        return wheel;
    }

    @Override
    public List<BlockPos> addPropagationLocations(IRotate block, BlockState state, List<BlockPos> neighbours) {
        if (linkedPos != null && level != null && level.isLoaded(linkedPos)
            && java.util.Objects.equals(linkedSubLevelId, SimulatedHelper.getContainingSubLevelId(this)))
            neighbours.add(linkedPos);
        return super.addPropagationLocations(block, state, neighbours);
    }

    @Override
    public float propagateRotationTo(KineticBlockEntity target, BlockState from, BlockState to, BlockPos diff, boolean axes, boolean cogs) {
        if (target instanceof CableWheelBlockEntity && target.getBlockPos().equals(linkedPos)
            && java.util.Objects.equals(linkedSubLevelId, SimulatedHelper.getContainingSubLevelId(target)))
            return 1;
        return super.propagateRotationTo(target, from, to, diff, axes, cogs);
    }

    public void trackLiftBuilder(Player player) {
        if (cableOwner && player instanceof ServerPlayer && !(player instanceof FakePlayer)) {
            liftBuilder = player.getUUID();
            setChanged();
        }
    }

    private void awardMovingLift() {
        Player player = level.getPlayerByUUID(liftBuilder);
        if (player == null)
            return;

        CLLAdvancements.POWER.award(player);
        if (getBlockState().is(CLLBlocks.LARGE_CABLE_WHEEL.get()))
            CLLAdvancements.LARGE.award(player);
        liftBuilder = null;
        setChanged();
    }

    private void indexRoute() {
        if (indexedSheaves != sheaves && level instanceof ServerLevel server) {
            indexedSheaves = sheaves;
            if (linkedSubLevelId == null && SimulatedHelper.getContainingSubLevelId(this) == null && sheaves.stream().allMatch(pair -> pair.subLevelId() == null))
                CableRoutes.get(server).remember(this);
            else
                CableRoutes.get(server).forget(cableId);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null)
            return;

        if (level.isClientSide) {
            if (isVirtual())
                previousRightPoints = rightPoints;
            else
                CatnipServices.PLATFORM.executeOnClientOnly(() -> () -> CableRenderEvents.track(this));

            if (linkedPos == null)
                return;

            if (!blockedByGrip) {
                double step = getSpeed() * Math.PI / 600 * getCableRadius();
                cableTravel += step;
                if (cableOwner)
                    cablePhase = (cablePhase + step) % 1.0;
            }
            return;
        }

        LOADED_WHEELS.add(this);
        Long currentNetwork = hasNetwork() ? network : null;
        if (isCrossSubLevelLink() && !Objects.equals(observedBridgeNetwork, currentNetwork)) {
            observedBridgeNetwork = currentNetwork;
            CableWheelBlockEntity other = resolveLinkedWheel();
            if (other != null && wouldCreateKineticLoop(other)) {
                disconnect();
                return;
            }
        } else if (!isCrossSubLevelLink()) {
            observedBridgeNetwork = null;
        }

        updateCrossSubLevelRotation();
        if (!cableOwner && isCrossSubLevelLink())
            updateNetworkImpact();

        if (!cableOwner && linkedPos != null && cableId != null && linkedSubLevelId == null
            && level instanceof ServerLevel server && server.getGameTime() % 20 == 0
            && SimulatedHelper.getContainingSubLevelId(this) == null)
            CableRoutes.get(server).wakeOwner(server, cableId, linkedPos);

        if (!cableOwner || linkedPos == null)
            return;

        if (cableId == null) {
            cableId = UUID.randomUUID();
            setChanged();
        }

        indexRoute();

        if (!SimulatedHelper.isSupportLoaded(level, linkedSubLevelId, linkedPos)) {
            stopPhysics();
            return;
        }

        CableWheelBlockEntity other = resolveLinkedWheel();
        if (other == null || !worldPosition.equals(other.linkedPos) || !cableId.equals(other.cableId)
            || !Objects.equals(SimulatedHelper.getContainingSubLevelId(this), other.linkedSubLevelId)) {
            disconnect();
            return;
        }

        for (CableRoute.Pair pair : sheaves) {
            List<BlockPos> rollers = new ArrayList<>(pair.row(true));
            rollers.addAll(pair.row(false));
            for (BlockPos pos : rollers) {
                if (pair.subLevelId() == null && !level.isLoaded(pos)) {
                    stopPhysics();
                    return;
                }

                TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                if (sheave == null && pair.subLevelId() != null) {
                    stopPhysics();
                    return;
                }

                if (sheave == null || !sheave.belongsTo(cableId)) {
                    disconnect();
                    return;
                }
            }
        }

        if (leftSpans.isEmpty()) {
            stopPhysics();
            CableRoute.Spans spans = CableRoute.worldSpans(level, this, other, sheaves, getCableRadius());

            for (CableRoute.Span span : spans.left())
                leftSpans.add(new CablePhysicsObject(span.start(), span.end(), 0));
            for (CableRoute.Span span : spans.right())
                rightSpans.add(new CablePhysicsObject(span.start(), span.end(), 0));

            while (leftLoads.size() < leftSpans.size())
                leftLoads.add(new CableLoadDeflection());
            while (rightLoads.size() < rightSpans.size())
                rightLoads.add(new CableLoadDeflection());
        }

        updateGripState(other);
        updateNetworkImpact();

        double step = blockedByGrip ? 0 : getSpeed() * Math.PI / 600 * getCableRadius();
        cableTravel += step;
        other.cableTravel = cableTravel;
        cablePhase = (cablePhase + step) % 1.0;

        if (level.getGameTime() % 20 == 0)
            setChanged();

        CableRoute.Spans currentSpans = CableRoute.worldSpans(level, this, other, sheaves, getCableRadius());
        for (int i = 0; i < leftSpans.size(); i++) {
            CableRoute.Span left = currentSpans.left().get(i);
            CableRoute.Span right = currentSpans.right().get(i);
            if (!leftSpans.get(i).setEndpoints(left.start(), left.end()) || !rightSpans.get(i).setEndpoints(right.start(), right.end())) {
                stopPhysics();
                return;
            }
        }

        List<CableLoadDeflection.Load> loads = currentGripLoads();
        leftPoints = updateSpans(leftSpans, leftLoads, loads);
        rightPoints = updateSpans(rightSpans, rightLoads, loads);

        if (pendingSheaveReprojection) {
            CablePath path = getCablePath();
            if (path.length() > 0) {
                for (var entry : gripLoads.entrySet())
                    entry.getKey().reprojectOnCable(path, entry.getValue().position(), cableTravel);
                pendingSheaveReprojection = false;
            }
        }

        if (checkSupportMovement(other) || checkForSnap())
            return;

        if (liftBuilder != null && step != 0 && other.getSpeed() != 0)
            awardMovingLift();

        sendCableSnapshot();
    }

    @Nullable
    private List<Vector3d> supportPositions(CableWheelBlockEntity other) {
        List<BlockEntity> supports = new ArrayList<>();
        for (CableRoute.Pair pair : sheaves) {
            BlockPos left = pair.row(true).getFirst();
            BlockPos right = pair.row(false).getFirst();
            TowerSheaveBlockEntity leftSheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), left, TowerSheaveBlockEntity.class);
            TowerSheaveBlockEntity rightSheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), right, TowerSheaveBlockEntity.class);
            if (leftSheave == null || rightSheave == null)
                return null;

            supports.add(leftSheave);
            supports.add(rightSheave);
        }
        supports.add(other);

        Vec3 origin = SimulatedHelper.toGlobalWorldPosition(this, Vec3.atCenterOf(worldPosition));
        SubLevel ownerSubLevel = SimulatedHelper.getContainingSubLevel(this);
        List<Vector3d> offsets = new ArrayList<>(supports.size());
        for (BlockEntity support : supports) {
            Vec3 world = SimulatedHelper.toGlobalWorldPosition(support, Vec3.atCenterOf(support.getBlockPos()));
            Vec3 offset = world.subtract(origin);
            if (ownerSubLevel != null)
                offset = ownerSubLevel.logicalPose().transformNormalInverse(offset);
            offsets.add(new Vector3d(offset.x, offset.y, offset.z));
        }
        return offsets;
    }

    private boolean checkSupportMovement(CableWheelBlockEntity other) {
        List<Vector3d> current = supportPositions(other);
        if (current == null)
            return false;
        if (supportOffsets.size() != current.size()) {
            supportOffsets = current;
            supportMovementTicks = 0;
            setChanged();
            return false;
        }

        double threshold = ServerConfig.MAX_SUPPORT_MOVEMENT.get();
        int moved = -1;
        double maxDistance = threshold * threshold;
        for (int i = 0; i < current.size(); i++) {
            double distance = current.get(i).distanceSquared(supportOffsets.get(i));
            if (distance > maxDistance) {
                maxDistance = distance;
                moved = i;
            }
        }
        if (moved < 0) {
            supportMovementTicks = 0;
            return false;
        }
        if (++supportMovementTicks < OVERLOAD_TICKS_TO_SNAP)
            return false;

        Vec3 origin = SimulatedHelper.toGlobalWorldPosition(this, Vec3.atCenterOf(worldPosition));
        Vec3 offset = new Vec3(current.get(moved).x, current.get(moved).y, current.get(moved).z);
        SubLevel ownerSubLevel = SimulatedHelper.getContainingSubLevel(this);
        if (ownerSubLevel != null)
            offset = ownerSubLevel.logicalPose().transformNormal(offset);

        Vec3 point = origin.add(offset);
        BlockPos pos = BlockPos.containing(point);
        disconnect(pos, ServerConfig.DROP_CABLE_ON_SNAP.get(), new Vector3d(point.x, point.y, point.z));

        return true;
    }

    private boolean checkForSnap() {
        ResourceLocation id = ResourceLocation.tryParse(cableType);
        if (id == null || !(BuiltInRegistries.ITEM.get(id) instanceof CableItem cable))
            return false;

        List<CableSpanLoad.Span> spans = new ArrayList<>();
        for (CablePhysicsObject rope : leftSpans)
            spans.add(new CableSpanLoad.Span(rope.getPoints().getFirst(), rope.getPoints().getLast()));
        for (CablePhysicsObject rope : rightSpans)
            spans.add(new CableSpanLoad.Span(rope.getPoints().getFirst(), rope.getPoints().getLast()));
        if (overloadTicks.length != spans.size())
            overloadTicks = new int[spans.size()];

        List<CableSpanLoad.Grip> grips = new ArrayList<>();
        for (GripLoad load : gripLoads.values())
            grips.add(new CableSpanLoad.Grip(load.carriageId(), load.position(), load.mass()));

        List<CableSpanLoad.Result> loads = CableSpanLoad.calculate(spans, grips);
        for (int i = 0; i < loads.size(); i++) {
            CableSpanLoad.Result load = loads.get(i);
            if (load.load() <= cable.getStrength().capacity()) {
                overloadTicks[i] = 0;
                continue;
            }

            if (++overloadTicks[i] >= OVERLOAD_TICKS_TO_SNAP) {
                Vector3dc point = load.position();
                BlockPos snapPos = BlockPos.containing(point.x(), point.y(), point.z());
                disconnect(snapPos, ServerConfig.DROP_CABLE_ON_SNAP.get(), point);
                return true;
            }
        }

        return false;
    }

    private List<Vector3d> updateSpans(List<CablePhysicsObject> spans, List<CableLoadDeflection> deflections, List<CableLoadDeflection.Load> loads) {
        List<Vector3d> points = new ArrayList<>();
        CableStrength strength = getCableStrength();

        Set<UUID> carriages = new HashSet<>();
        for (GripLoad load : gripLoads.values())
            carriages.add(load.carriageId());

        for (int i = 0; i < spans.size(); i++) {
            CablePhysicsObject span = spans.get(i);
            span.updateFromPhysics();
            List<Vector3d> base = copyPoints(span.getPoints());
            List<Vector3d> sagged = deflections.get(i).apply(base, loads, strength);
            points.addAll(CableWorldCollision.resolve((ServerLevel) level, base, sagged, carriages));
        }
        return points;
    }

    private void sendCableSnapshot() {
        if (!(level instanceof ServerLevel server))
            return;

        CompoundTag tag = new CompoundTag();
        tag.putBoolean("CableSnapshotOnly", true);
        tag.putDouble("CableTravel", cableTravel);
        tag.putDouble("CablePhase", cablePhase);
        tag.put("LeftCable", writePoints(leftPoints));
        tag.put("RightCable", writePoints(rightPoints));

        ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this, (ignored, registries) -> tag);
        Set<ServerPlayer> players = new HashSet<>(server.getChunkSource().chunkMap.getPlayers(new ChunkPos(worldPosition), false));
        if (SimulatedHelper.getContainingSubLevel(this) instanceof ServerSubLevel subLevel) {
            for (UUID playerId : subLevel.getTrackingPlayers()) {
                ServerPlayer player = server.getServer().getPlayerList().getPlayer(playerId);
                if (player != null)
                    players.add(player);
            }
        }

        for (ServerPlayer player : players)
            player.connection.send(packet);

        List<Vector3d> loop = null;
        AABB bounds = null;
        for (ServerPlayer player : server.players()) {
            if (players.contains(player))
                continue;

            if (bounds == null)
                bounds = getRenderBoundingBox().inflate(72);
            if (!bounds.contains(player.position()))
                continue;

            if (loop == null)
                loop = getCablePath().points();
            CableView.send(player, this, loop);
        }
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
        leftSpans.clear();
        rightSpans.clear();
        overloadTicks = new int[0];
        leftLoads.clear();
        rightLoads.clear();
    }

    private void sendCableBreakParticles(ServerLevel server) {
        if (!cableOwner || linkedPos == null)
            return;

        List<Vector3d> left = leftPoints;
        List<Vector3d> right = rightPoints;
        if (left.size() < 2 || right.size() < 2) {
            CableRoute.Spans spans = CableRoute.spans(worldPosition, linkedPos, sheaves, getCableRadius());
            left = new ArrayList<>();
            right = new ArrayList<>();
            for (CableRoute.Span span : spans.left()) { left.add(span.start()); left.add(span.end()); }
            for (CableRoute.Span span : spans.right()) { right.add(span.start()); right.add(span.end()); }
        }

        List<Vector3d> points = createCablePath(left, right).points();
        double length = 0;
        for (int i = 1; i < points.size(); i++)
            length += points.get(i).distance(points.get(i - 1));

        if (length <= 0)
            return;

        ResourceLocation itemId = ResourceLocation.tryParse(cableType);
        var item = itemId == null ? Items.IRON_NUGGET : BuiltInRegistries.ITEM.get(itemId);
        if (item == Items.AIR)
            item = Items.IRON_NUGGET;

        ItemParticleOption particle = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(item));
        double spacing = Math.max(1.25, length / 160);
        double next = 0;
        double traversed = 0;

        for (int i = 1; i < points.size(); i++) {
            Vector3d from = points.get(i - 1);
            Vector3d delta = new Vector3d(points.get(i)).sub(from);
            double segment = delta.length();

            if (segment < 1e-6)
                continue;

            while (next <= traversed + segment) {
                Vector3d point = new Vector3d(from).fma((next - traversed) / segment, delta);
                server.sendParticles(particle, point.x, point.y, point.z, 2, .04, .04, .04, .02);
                next += spacing;
            }
            traversed += segment;
        }
    }

    private void dropCable(ServerLevel server, BlockPos dropPos, @Nullable Vector3dc precisePosition) {
        if (!cableOwner || cableCost <= 0)
            return;

        ResourceLocation id = ResourceLocation.tryParse(cableType);
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        int refund = cableCost;
        cableCost = 0;
        setChanged();

        if (item == Items.AIR || !server.getGameRules().getBoolean(GameRules.RULE_DOBLOCKDROPS))
            return;

        while (refund > 0) {
            int count = Math.min(refund, item.getDefaultMaxStackSize());
            ItemStack stack = new ItemStack(item, count);
            if (precisePosition == null) {
                Block.popResource(server, dropPos, stack);
            } else {
                ItemEntity entity = new ItemEntity(server, precisePosition.x(), precisePosition.y(), precisePosition.z(), stack);
                entity.setDefaultPickUpDelay();
                server.addFreshEntity(entity);
            }
            refund -= count;
        }
    }

    private void releaseSheaves() {
        if (level == null || cableId == null)
            return;

        for (CableRoute.Pair pair : sheaves) {
            List<BlockPos> rollers = new ArrayList<>(pair.row(true));
            rollers.addAll(pair.row(false));
            for (BlockPos pos : rollers) {
                TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), pos, TowerSheaveBlockEntity.class);
                if (sheave != null)
                    sheave.release(cableId);
            }
        }
    }

    public void disconnect() {
        disconnect(worldPosition);
    }

    public void disconnect(BlockPos dropPos) {
        disconnect(dropPos, true, null);
    }

    private void disconnect(BlockPos dropPos, boolean dropItems, @Nullable Vector3dc precisePosition) {
        if (level == null || level.isClientSide)
            return;

        CableWheelBlockEntity linkedWheel = resolveLinkedWheel();
        if (linkedWheel != null && (!worldPosition.equals(linkedWheel.linkedPos) || !Objects.equals(cableId, linkedWheel.cableId)))
            linkedWheel = null;

        if (linkedPos != null && level instanceof ServerLevel server) {
            Vec3 soundPos = precisePosition == null
                ? SimulatedHelper.projectOutOfSubLevels(server, Vec3.atCenterOf(dropPos))
                : new Vec3(precisePosition.x(), precisePosition.y(), precisePosition.z());
            CLLSoundEvents.CABLE_BREAK.play(server, soundPos);

            if (cableId != null) {
                CableRoutes.get(server).forget(cableId);
                indexedSheaves = null;
                CableGripBlockEntity.detachFromCable(server, cableId);
            }

            if (cableOwner) {
                sendCableBreakParticles(server);
                if (dropItems)
                    dropCable(server, dropPos, precisePosition);
            } else if (linkedWheel != null && linkedWheel.ownsCable()) {
                linkedWheel.sendCableBreakParticles(server);
                if (dropItems)
                    linkedWheel.dropCable(server, dropPos, precisePosition);
            }
        }

        releaseSheaves();
        stopPhysics();
        detachKinetics();

        linkedPos = null;
        linkedSubLevelId = null;
        receivingLinkedRotation = false;
        linkedRotationSpeed = 0;
        linkedRotationCapacity = 0;
        linkedRemoteStress = 0;
        observedBridgeNetwork = null;
        cableOwner = false;
        cableType = "";
        cableCost = 0;
        cableId = null;
        liftBuilder = null;

        leftPoints = List.of();
        rightPoints = List.of();
        gripLoads.clear();
        pendingSheaveReprojection = false;
        supportOffsets = List.of();
        supportMovementTicks = 0;
        blockedByGrip = false;
        cableLoad = 1;
        sheaves = List.of();

        setChanged();
        sendData();

        if (linkedWheel != null) {
            CableWheelBlockEntity other = linkedWheel;
            other.detachKinetics();
            other.releaseSheaves();
            other.linkedPos = null;
            other.linkedSubLevelId = null;
            other.receivingLinkedRotation = false;
            other.linkedRotationSpeed = 0;
            other.linkedRotationCapacity = 0;
            other.linkedRemoteStress = 0;
            other.observedBridgeNetwork = null;
            other.cableOwner = false;
            other.cableType = "";
            other.cableCost = 0;
            other.cableId = null;
            other.liftBuilder = null;
            other.blockedByGrip = false;
            other.cableLoad = 1;
            other.sheaves = List.of();
            other.leftPoints = List.of();
            other.rightPoints = List.of();
            other.gripLoads.clear();

            other.stopPhysics();
            other.updateGeneratedRotation();
            other.setChanged();
            other.sendData();
            other.attachKinetics();
        }

        updateGeneratedRotation();
        attachKinetics();
    }

    @Override
    public void remove() {
        LOADED_WHEELS.remove(this);
        stopPhysics();
        super.remove();
    }

    @Override
    public void invalidate() {
        LOADED_WHEELS.remove(this);
        stopPhysics();
        super.invalidate();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (linkedPos != null) {
            tag.putLong("CableWheel", linkedPos.asLong());
            if (linkedSubLevelId != null)
                tag.putUUID("CableWheelSubLevel", linkedSubLevelId);
        }

        tag.putBoolean("CableOwner", cableOwner);
        tag.putBoolean("CableReceivesRotation", receivingLinkedRotation);
        tag.putFloat("CableLinkedSpeed", linkedRotationSpeed);
        tag.putFloat("CableLinkedCapacity", linkedRotationCapacity);
        tag.putFloat("CableLinkedRemoteStress", linkedRemoteStress);
        tag.putString("CableType", cableType);
        tag.putInt("CableCost", cableCost);

        ListTag route = new ListTag();
        for (CableRoute.Pair pair : sheaves) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Left", pair.left().asLong());
            entry.putLong("Right", pair.right().asLong());
            if (pair.subLevelId() != null)
                entry.putUUID("SubLevel", pair.subLevelId());
            entry.putInt("LeftNegative", pair.leftNegative());
            entry.putInt("LeftPositive", pair.leftPositive());
            entry.putInt("RightNegative", pair.rightNegative());
            entry.putInt("RightPositive", pair.rightPositive());
            entry.putLongArray("Missing", pair.missing().stream().mapToLong(BlockPos::asLong).toArray());
            route.add(entry);
        }

        tag.put("CableSheaves", route);
        if (cableOwner && !supportOffsets.isEmpty())
            tag.put("CableSupportOffsets", writePoints(supportOffsets));
        if (!clientPacket && liftBuilder != null)
            tag.putUUID("LiftBuilder", liftBuilder);
        tag.putDouble("CablePhase", cablePhase);
        tag.putDouble("CableTravel", cableTravel);
        tag.putBoolean("CableBlocked", blockedByGrip);
        tag.putFloat("CableLoad", cableLoad);

        if (cableId != null)
            tag.putUUID("CableId", cableId);

        if (clientPacket && cableOwner) {
            tag.put("LeftCable", writePoints(leftPoints));
            tag.put("RightCable", writePoints(rightPoints));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        if (clientPacket && tag.getBoolean("CableSnapshotOnly")) {
            if (Math.abs(cableTravel - tag.getDouble("CableTravel")) > Math.max(1, Math.abs(getSpeed()) * Math.PI / 600 * getCableRadius() * 3)) {
                cableTravel = tag.getDouble("CableTravel");
                cablePhase = tag.getDouble("CablePhase");
            }
            readCableSnapshot(tag);
            return;
        }

        super.read(tag, registries, clientPacket);
        linkedPos = tag.contains("CableWheel") ? BlockPos.of(tag.getLong("CableWheel")) : null;
        linkedSubLevelId = linkedPos != null && tag.hasUUID("CableWheelSubLevel") ? tag.getUUID("CableWheelSubLevel") : null;
        cableOwner = tag.getBoolean("CableOwner");
        liftBuilder = cableOwner && tag.hasUUID("LiftBuilder") ? tag.getUUID("LiftBuilder") : null;
        receivingLinkedRotation = tag.getBoolean("CableReceivesRotation");
        linkedRotationSpeed = tag.getFloat("CableLinkedSpeed");
        linkedRotationCapacity = tag.getFloat("CableLinkedCapacity");
        linkedRemoteStress = tag.getFloat("CableLinkedRemoteStress");
        cableType = tag.getString("CableType");
        cableCost = Math.max(0, tag.getInt("CableCost"));

        ListTag route = tag.getList("CableSheaves", Tag.TAG_COMPOUND);
        List<CableRoute.Pair> loadedSheaves = new ArrayList<>();
        for (int i = 0; i < route.size(); i++) {
            CompoundTag entry = route.getCompound(i);
            loadedSheaves.add(new CableRoute.Pair(BlockPos.of(entry.getLong("Left")), BlockPos.of(entry.getLong("Right")),
                Math.clamp(entry.getInt("LeftNegative"), 0, 128), Math.clamp(entry.getInt("LeftPositive"), 0, 128),
                Math.clamp(entry.getInt("RightNegative"), 0, 128), Math.clamp(entry.getInt("RightPositive"), 0, 128),
                java.util.Arrays.stream(entry.getLongArray("Missing")).mapToObj(BlockPos::of).toList(),
                entry.hasUUID("SubLevel") ? entry.getUUID("SubLevel") : null));
        }

        sheaves = List.copyOf(loadedSheaves);
        supportOffsets = readPoints(tag.getList("CableSupportOffsets", Tag.TAG_COMPOUND));
        supportMovementTicks = 0;
        cablePhase = tag.getDouble("CablePhase");
        cableTravel = tag.getDouble("CableTravel");
        blockedByGrip = tag.getBoolean("CableBlocked");
        cableLoad = tag.contains("CableLoad") ? tag.getFloat("CableLoad") : 1;
        cableId = tag.hasUUID("CableId") ? tag.getUUID("CableId") : null;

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
        return new AABB(worldPosition).inflate(getCableRadius() + 0.7, 1.0, getCableRadius() + 0.7);
    }

    @Override
    public AABB getRenderBoundingBox() {
        AABB box = getWheelRenderBoundingBox();
        if (!cableOwner || linkedPos == null)
            return box;

        box = box.minmax(new AABB(linkedPos).inflate(getCableRadius() + 0.7, 1.0, getCableRadius() + 0.7));
        for (Vector3dc point : leftPoints)
            box = box.minmax(new AABB(point.x() - 0.25, point.y() - 0.25, point.z() - 0.25, point.x() + 0.25, point.y() + 0.25, point.z() + 0.25));
        for (Vector3dc point : rightPoints)
            box = box.minmax(new AABB(point.x() - 0.25, point.y() - 0.25, point.z() - 0.25, point.x() + 0.25, point.y() + 0.25, point.z() + 0.25));

        return box;
    }
}














