package com.blorbee.liftlines.content.fixed_grip;

import com.blorbee.liftlines.content.cable.CableLoopPosition;
import com.blorbee.liftlines.content.cable.CablePath;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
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
import java.util.List;
import java.util.EnumSet;
import java.util.UUID;

public class FixedGripBlockEntity extends SmartBlockEntity implements BlockEntitySubLevelActor {
    public static final Vector3d CABLE_ATTACHMENT = new Vector3d(0.5, 1.0, 0.5);
    private static final double STIFFNESS = 50000;
    private static final double DAMPING = 1000;
    private static final double MAX_SWING = Math.toRadians(40);

    @Nullable
    private BlockPos wheelPos;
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
    private final Vector3d constraintRotationPoint = new Vector3d();

    public FixedGripBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {}

    public void attach(BlockPos wheel, UUID id, double position) {
        wheelPos = wheel.immutable();
        cableId = id;
        distance = position;
        hasTravelReference = false;
        blocked = false;
        lagTicks = 0;
        settleTicks = 0;
        setChanged();
    }

    @Override
    public void sable$tick(ServerSubLevel subLevel) {
        if (!(level instanceof ServerLevel server) || wheelPos == null || cableId == null)
            return;
        if (!server.isLoaded(wheelPos))
            return;
        if (!(server.getBlockEntity(wheelPos) instanceof CableWheelBlockEntity wheel) || !cableId.equals(wheel.getCableId())) {
            detach();
            return;
        }
        if (!wheel.hasActiveSpans() || wheel.getLinkedPos() == null)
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

        if (settleTicks++ >= 20) {
            if (blocked) {
                Vector3d travelDirection = new Vector3d(tangent).mul(lastDirection);
                if (
                    Math.abs(lag) < 0.2
                    || direction != 0 && direction != lastDirection
                    || !GripObstruction.isBlocked(server, subLevel, travelDirection)
                ) {
                    blocked = false;
                    lagTicks = 0;
                }
            } else if (direction != 0 && lag * direction > 0.65) {
                if (++lagTicks >= 4 && GripObstruction.isBlocked(server, subLevel, new Vector3d(tangent).mul(direction))) {
                    blocked = true;
                    lastDirection = direction;
                }
            } else {
                lagTicks = 0;
            }
        }

        wheel.reportGripLoad(this, subLevel.getUniqueId(), new Vector3d(anchor.x, anchor.y, anchor.z), mass, blocked);
        // rebuild a constraint that has stopped following the cable in otherwise clear space
        if (!blocked && lagTicks >= 20 && constraint != null && server.getGameTime() - constraintCreated >= 40) {
            clearConstraint();
            lagTicks = 0;
        }
        if (constraint != null && !constraint.isValid()) {
            if (server.getGameTime() - constraintCreated < 5)
                return;
            clearConstraint();
        }

        if (constraint != null && constraintRotationPoint.distanceSquared(subLevel.logicalPose().rotationPoint()) > 1e-8)
            clearConstraint();
        if (constraint == null && !createConstraint(server, subLevel, target))
            return;

        if (Math.abs(step) > 1e-8) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(server);
            if (container != null)
                container.physicsSystem().getPipeline().applyLinearAndAngularImpulse(subLevel, new Vector3d(), new Vector3d(), true);
        }

        Vector3d movement = new Vector3d(target).sub(constraintOrigin);
        constraint.setMotor(ConstraintJointAxis.LINEAR_X, movement.x, STIFFNESS, DAMPING, false, 0);
        constraint.setMotor(ConstraintJointAxis.LINEAR_Y, movement.y, STIFFNESS, DAMPING, false, 0);
        constraint.setMotor(ConstraintJointAxis.LINEAR_Z, movement.z, STIFFNESS, DAMPING, false, 0);

        double angularDamping = Math.max(1, mass * 2);
        constraint.setMotor(ConstraintJointAxis.ANGULAR_X, 0, 0, angularDamping, false, 0);
        constraint.setMotor(ConstraintJointAxis.ANGULAR_Z, 0, 0, angularDamping, false, 0);
        setChanged();
    }

    private boolean createConstraint(ServerLevel server, ServerSubLevel subLevel, Vector3d target) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(server);
        if (container == null)
            return false;

        Vector3d gripAnchor = new Vector3d(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ()).add(CABLE_ATTACHMENT);
        Quaterniond bodyFrame = new Quaterniond(subLevel.logicalPose().orientation()).conjugate();
        GenericConstraintConfiguration config = new GenericConstraintConfiguration(target, gripAnchor,
            new Quaterniond(), bodyFrame, EnumSet.of(ConstraintJointAxis.ANGULAR_Y));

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

    public boolean tryReattach() {
        if (!(level instanceof ServerLevel server) || wheelPos != null)
            return false;

        SubLevel subLevel = Sable.HELPER.getContaining(this);
        if (subLevel == null)
            return false;

        Vec3 attachment = subLevel.logicalPose().transformPosition(new Vec3(
            worldPosition.getX() + CABLE_ATTACHMENT.x,
            worldPosition.getY() + CABLE_ATTACHMENT.y,
            worldPosition.getZ() + CABLE_ATTACHMENT.z));

        Vector3d point = new Vector3d(attachment.x, attachment.y, attachment.z);
        CableWheelBlockEntity closest = null;
        double closestDistance = 1.0;
        double cableDistance = 0;

        for (CableWheelBlockEntity wheel : CableWheelBlockEntity.loadedCableOwners(server)) {
            if (!wheel.hasActiveSpans() || wheel.getCableId() == null || wheel.getLinkedPos() == null)
                continue;

            CablePath path = wheel.getCablePath();
            if (path.length() <= 0)
                continue;

            double distance = path.closestDistance(point);
            double separation = path.position(distance).distanceSquared(point);
            if (separation < closestDistance && !wheel.hasGripNear(path, distance, this)) {
                closest = wheel;
                closestDistance = separation;
                cableDistance = distance;
            }
        }

        if (closest == null)
            return false;

        attach(closest.getBlockPos(), closest.getCableId(), cableDistance);
        return true;
    }

    private void clearConstraint() {
        if (constraint != null && constraint.isValid())
            constraint.remove();

        constraint = null;
        constraintOrigin = null;
    }

    public void detach() {
        clearConstraint();
        wheelPos = null;
        cableId = null;
        setChanged();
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
        distance = tag.getDouble("CableDistance");
        lastCableTravel = tag.getDouble("CableTravelReference");
        hasTravelReference = tag.getBoolean("HasCableTravelReference");
    }
}
