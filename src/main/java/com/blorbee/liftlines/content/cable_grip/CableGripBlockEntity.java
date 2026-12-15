package com.blorbee.liftlines.content.cable_grip;

import com.blorbee.liftlines.content.cable.CableLoopPosition;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import com.blorbee.liftlines.content.cable.CablePath;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import net.minecraft.world.phys.Vec3;
import dev.ryanhcode.sable.api.physics.constraint.ConstraintJointAxis;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.constraint.GenericConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class CableGripBlockEntity extends SmartBlockEntity implements BlockEntitySubLevelActor {
    public static final Vector3d CABLE_ATTACHMENT = new Vector3d(0.5, 0.84375, 0.5);
    private static final double STIFFNESS = 50000;
    private static final double DAMPING = 1000;
    private static final double MAX_SWING = Math.toRadians(25);
    private static final double SWING_DAMPING_PER_MASS = 0.6;
    private static final double YAW_STIFFNESS = 100;
    private static final double YAW_DAMPING = 30;
    private static final double REATTACH_DISTANCE = 0.25;
    private static final int OBSTRUCTION_CONFIRM_TICKS = 10;
    private static final double OBSTRUCTION_IMPULSE_PER_MASS = 8;

    @Nullable
    private BlockPos wheelPos;
    @Nullable
    private UUID wheelSubLevelId;
    @Nullable
    private UUID cableId;
    private double distance;
    private double lastCableTravel;
    private boolean hasTravelReference;
    private boolean blocked;
    private int lagTicks;
    private int settleTicks;
    private double lastDirection;
    @Nullable
    private GenericConstraintHandle constraint;
    @Nullable
    private Vector3d constraintOrigin;
    private long constraintCreated;
    private double constraintInitialYaw;
    private final Vector3d constraintRotationPoint = new Vector3d();

    public CableGripBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public void reprojectOnCable(CablePath path, Vector3d position, double travel) {
        if (wheelPos == null || cableId == null || path.length() <= 0)
            return;
        distance = path.closestDistance(position);
        lastCableTravel = travel;
        hasTravelReference = true;
        setChanged();
    }

    public void attach(BlockPos wheel, UUID id, double position) {
        wheelPos = wheel.immutable();
        cableId = id;
        distance = position;
        CableWheelBlockEntity cableWheel = level != null && level.getBlockEntity(wheel) instanceof CableWheelBlockEntity found
            ? found : level == null ? null : SimulatedHelper.findBlockEntityIncludingSubLevels(level, wheel, CableWheelBlockEntity.class);
        wheelSubLevelId = cableWheel == null ? null : SimulatedHelper.getContainingSubLevelId(cableWheel);

        if (cableWheel != null && id.equals(cableWheel.getCableId())) {
            lastCableTravel = cableWheel.getCableTravel();
            hasTravelReference = true;
        } else {
            hasTravelReference = false;
        }

        blocked = false;
        lagTicks = 0;
        settleTicks = 0;
        updateCollision(true);
        setChanged();
        sendData();
    }

    @Override
    public void sable$tick(ServerSubLevel subLevel) {
        if (!(level instanceof ServerLevel server))
            return;

        if (wheelPos == null || cableId == null) {
            updateCollision(false);
            tryReattach(server, subLevel);
            return;
        }
        updateCollision(true);

        if (!SimulatedHelper.isSupportLoaded(server, wheelSubLevelId, wheelPos))
            return;

        CableWheelBlockEntity wheel = SimulatedHelper.findBlockEntity(server, wheelSubLevelId, wheelPos, CableWheelBlockEntity.class);
        if (wheel == null || !wheel.ownsCable() || !wheel.isLinked() || !cableId.equals(wheel.getCableId())) {
            detach(subLevel);
            return;
        }
        if (!wheel.hasActiveSpans())
            return;

        CablePath path = wheel.getCablePath();
        if (path.length() <= 0)
            return;

        double travel = wheel.getCableTravel();
        if (!hasTravelReference) {
            lastCableTravel = travel;
            hasTravelReference = true;
        }

        double step = travel - lastCableTravel;
        lastCableTravel = travel;
        distance = CableLoopPosition.advance(distance, step, path.length());

        Vector3d target = path.position(distance);
        double mass = Math.max(0, subLevel.getMassTracker().getMass());

        Vec3 anchor = subLevel.logicalPose().transformPosition(
            new Vec3(worldPosition.getX() + CABLE_ATTACHMENT.x,
                worldPosition.getY() + CABLE_ATTACHMENT.y,
                worldPosition.getZ() + CABLE_ATTACHMENT.z
            ));
        Vector3d tangent = path.position(distance + 0.05).sub(path.position(distance - 0.05));

        if (tangent.lengthSquared() > 1e-8)
            tangent.normalize();

        double direction = Math.signum(wheel.getTheoreticalSpeed());
        double lag = new Vector3d(target).sub(anchor.x, anchor.y, anchor.z).dot(tangent);

        boolean moving = Math.abs(wheel.getSpeed()) > 1e-6;
        Vector3d travelDirection = new Vector3d(tangent).mul(direction);
        boolean touchingObstacle = direction != 0 && GripObstruction.isBlocked(server, subLevel, travelDirection);
        double opposingImpulse = 0;
        if (constraint != null && constraint.isValid() && direction != 0) {
            Vector3d linearImpulse = new Vector3d();
            constraint.getJointImpulses(linearImpulse, new Vector3d());
            opposingImpulse = Math.abs(linearImpulse.dot(travelDirection));
        }

        boolean resisting = opposingImpulse > Math.max(10, mass * OBSTRUCTION_IMPULSE_PER_MASS);
        ServerSubLevelContainer container = SubLevelContainer.getContainer(server);
        Vector3d velocity = container != null
            ? container.physicsSystem().getPipeline().getLinearVelocity(subLevel, new Vector3d())
            : null;
        double progress = velocity != null ? velocity.dot(travelDirection) : 0;
        double expectedSpeed = Math.abs(wheel.getSpeed() * Math.PI / 600 * wheel.getCableRadius() * 20);
        boolean stalled = velocity != null && expectedSpeed > 1e-6 && progress < expectedSpeed * 0.15;

        if (settleTicks++ >= 20) {
            if (blocked) {
                if (!moving || direction != lastDirection || (!touchingObstacle && !resisting) || lag * direction < 0.2) {
                    blocked = false;
                    lagTicks = 0;
                }
            } else if (moving && direction != 0 && lag * direction > 0.65 && stalled && (touchingObstacle || resisting)) {
                if (++lagTicks >= OBSTRUCTION_CONFIRM_TICKS) {
                    blocked = true;
                    lastDirection = direction;
                }
            } else {
                lagTicks = 0;
            }
        }

        wheel.reportGripLoad(this, subLevel.getUniqueId(), new Vector3d(anchor.x, anchor.y, anchor.z), mass, blocked);
        if (constraint != null && !constraint.isValid()) {
            if (server.getGameTime() - constraintCreated < 5)
                return;
            clearConstraint();
        }

        if (constraint != null && constraintRotationPoint.distanceSquared(subLevel.logicalPose().rotationPoint()) > 1e-8)
            clearConstraint();
        if (constraint == null && !createConstraint(server, subLevel, target))
            return;

        if (moving && !blocked && container != null)
            container.physicsSystem().getPipeline().wakeUp(subLevel);

        Vector3d movement = new Vector3d(target).sub(constraintOrigin);
        constraint.setMotor(ConstraintJointAxis.LINEAR_X, movement.x, STIFFNESS, DAMPING, false, 0);
        constraint.setMotor(ConstraintJointAxis.LINEAR_Y, movement.y, STIFFNESS, DAMPING, false, 0);
        constraint.setMotor(ConstraintJointAxis.LINEAR_Z, movement.z, STIFFNESS, DAMPING, false, 0);

        if (tangent.x * tangent.x + tangent.z * tangent.z > 1e-8) {
            double desiredYaw = outwardYaw(tangent);
            double yawTarget = Math.IEEEremainder(desiredYaw - constraintInitialYaw, Math.PI * 2);
            constraint.setMotor(ConstraintJointAxis.ANGULAR_Y, yawTarget, YAW_STIFFNESS, YAW_DAMPING, false, 0);
        }

        double angularDamping = Math.max(0.1, mass * SWING_DAMPING_PER_MASS);
        constraint.setMotor(ConstraintJointAxis.ANGULAR_X, 0, 0, angularDamping, false, 0);
        constraint.setMotor(ConstraintJointAxis.ANGULAR_Z, 0, 0, angularDamping, false, 0);
        setChanged();
    }

    public static double outwardYaw(Vector3d tangent) {
        return Math.atan2(tangent.x, tangent.z);
    }

    private boolean createConstraint(ServerLevel server, ServerSubLevel subLevel, Vector3d target) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(server);
        if (container == null)
            return false;

        Vector3d gripAnchor = new Vector3d(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()).add(CABLE_ATTACHMENT);
        Quaterniond worldFrame = new Quaterniond();
        Vector3d forward = subLevel.logicalPose().orientation().transform(new Vector3d(0, 0, 1));
        constraintInitialYaw = Math.atan2(forward.x, forward.z);
        Quaterniond bodyFrame = new Quaterniond().rotateY(-constraintInitialYaw);
        GenericConstraintConfiguration config = new GenericConstraintConfiguration(target, gripAnchor,
            worldFrame, bodyFrame);

        constraint = container.physicsSystem().getPipeline().addConstraint(null, subLevel, config);
        if (constraint == null)
            return false;

        constraint.setLimit(ConstraintJointAxis.ANGULAR_X, -MAX_SWING, MAX_SWING);
        constraint.setLimit(ConstraintJointAxis.ANGULAR_Z, -MAX_SWING, MAX_SWING);
        constraintOrigin = new Vector3d(target);
        constraintRotationPoint.set(subLevel.logicalPose().rotationPoint());
        constraintCreated = server.getGameTime();
        return true;
    }

    private void tryReattach(ServerLevel server, ServerSubLevel subLevel) {
        Vec3 anchor = subLevel.logicalPose().transformPosition(new Vec3(
            worldPosition.getX() + CABLE_ATTACHMENT.x,
            worldPosition.getY() + CABLE_ATTACHMENT.y,
            worldPosition.getZ() + CABLE_ATTACHMENT.z));

        Vector3d point = new Vector3d(anchor.x, anchor.y, anchor.z);
        CableWheelBlockEntity closest = null;
        CablePath closestPath = null;
        double closestDistance = REATTACH_DISTANCE * REATTACH_DISTANCE;
        double cableDistance = 0;

        for (CableWheelBlockEntity wheel : CableWheelBlockEntity.loadedCableOwners(server)) {
            if (!wheel.hasActiveSpans() || wheel.getCableId() == null || wheel.getLinkedPos() == null)
                continue;

            CablePath path = wheel.getCablePath();
            if (path.length() <= 0)
                continue;

            double candidate = path.closestDistance(point);
            double separation = path.position(candidate).distanceSquared(point);
            if (separation > closestDistance || wheel.hasGripNear(path, candidate, this))
                continue;

            closest = wheel;
            closestPath = path;
            closestDistance = separation;
            cableDistance = candidate;
        }

        if (closest != null) {
            attach(closest.getBlockPos(), closest.getCableId(), cableDistance);
            closest.reportGripLoad(this, subLevel.getUniqueId(), closestPath.position(cableDistance),
                Math.max(0, subLevel.getMassTracker().getMass()), false);
        }
    }

    private void updateCollision(boolean attached) {
        if (level != null && getBlockState().getValue(CableGripBlock.ATTACHED) != attached)
            level.setBlock(worldPosition, getBlockState().setValue(CableGripBlock.ATTACHED, attached), 3);
    }

    private void clearConstraint() {
        if (constraint != null && constraint.isValid())
            constraint.remove();

        constraint = null;
        constraintOrigin = null;
    }

    public static void detachFromCable(ServerLevel server, UUID id) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(server);
        if (container == null)
            return;

        List<CableGripBlockEntity> attached = new ArrayList<>();
        for (ServerSubLevel subLevel : container.getAllSubLevels()) {
            if (subLevel.isRemoved())
                continue;

            for (BlockEntitySubLevelActor actor : subLevel.getPlot().getBlockEntityActors())
                if (actor instanceof CableGripBlockEntity grip && !grip.isRemoved() && id.equals(grip.cableId))
                    attached.add(grip);

            for (CableGripBlockEntity grip : attached)
                grip.detach(subLevel);
            attached.clear();
        }
    }

    private void detach(ServerSubLevel subLevel) {
        clearConstraint();
        wheelPos = null;
        wheelSubLevelId = null;
        cableId = null;
        hasTravelReference = false;
        blocked = false;
        updateCollision(false);
        setChanged();
        sendData();

        if (level instanceof ServerLevel server) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(server);
            if (container != null)
                container.physicsSystem().getPipeline().wakeUp(subLevel);
        }
    }

    @Override
    public void remove() {
        clearConstraint();
        super.remove();
    }

    @Override
    public void invalidate() {
        clearConstraint();
        super.invalidate();
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (wheelPos != null && cableId != null) {
            tag.putLong("CableWheel", wheelPos.asLong());
            if (wheelSubLevelId != null)
                tag.putUUID("CableWheelSubLevel", wheelSubLevelId);
            tag.putUUID("CableId", cableId);
            tag.putDouble("CableDistance", distance);
            tag.putDouble("CableTravelReference", lastCableTravel);
            tag.putBoolean("HasCableTravelReference", hasTravelReference);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        wheelPos = tag.contains("CableWheel") ? BlockPos.of(tag.getLong("CableWheel")) : null;
        cableId = tag.hasUUID("CableId") ? tag.getUUID("CableId") : null;
        if (tag.getBoolean("Reattaching")) {
            wheelPos = null;
            cableId = null;
        }
        wheelSubLevelId = wheelPos != null && tag.hasUUID("CableWheelSubLevel") ? tag.getUUID("CableWheelSubLevel") : null;
        distance = tag.getDouble("CableDistance");
        lastCableTravel = tag.getDouble("CableTravelReference");
        hasTravelReference = tag.getBoolean("HasCableTravelReference");
    }
}
