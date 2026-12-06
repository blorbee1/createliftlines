package com.blorbee.liftlines.content.cable;

import dev.ryanhcode.sable.api.physics.object.rope.RopeHandle;
import dev.ryanhcode.sable.api.physics.object.rope.RopePhysicsObject;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.List;

public final class CablePhysicsObject extends RopePhysicsObject {
    private static final double SEGMENT_LENGTH = 1.0;
    private static final double COLLISION_RADIUS = 0.125;
    private final Vector3d start;
    private final Vector3d end;
    private final double firstSegmentLength;

    public CablePhysicsObject(Vector3dc start, Vector3dc end, double slack) {
        super(makePoints(start, end, slack), COLLISION_RADIUS);
        this.start = new Vector3d(start);
        this.end = new Vector3d(end);
        double distance = start.distance(end);
        double restLength = distance - Math.min(0.95, distance * 0.076);
        int segments = Math.max(1, (int) Math.ceil(restLength));
        this.firstSegmentLength = restLength - (segments - 1) * SEGMENT_LENGTH;
    }

    private static List<Vector3d> makePoints(Vector3dc start, Vector3dc end, double slack) throws IllegalArgumentException {
        double distance = start.distance(end);
        if (!Double.isFinite(distance) || distance < 0.001 || !Double.isFinite(slack) || slack < 0 || distance > 256 || slack > 64)
            throw new IllegalArgumentException("Invalid cable endpoints or slack");

        double restLength = distance - Math.min(0.95, distance * 0.076);
        int segments = Math.max(1, (int) Math.ceil(restLength / SEGMENT_LENGTH));

        List<Vector3d> points = new ArrayList<>(segments + 1);
        double initialSag = Math.min(0.35, distance * 0.005);
        for (int i = 0; i <= segments; i++) {
            double position = (double) i / segments;
            Vector3d point = new Vector3d(start).lerp(end, position);
            point.y -= initialSag * 4 * position * (1 - position);
            points.add(point);
        }
        return points;
    }

    @Override
    public void onAddition(SubLevelPhysicsSystem physicsSystem) {
        super.onAddition(physicsSystem);
        setFirstSegmentLength(firstSegmentLength);
        setAttachment(RopeHandle.AttachmentPoint.START, start, null);
        setAttachment(RopeHandle.AttachmentPoint.END, end, null);
    }

    public void updateFromPhysics() {
        if (isActive())
            updatePose();
    }
}






