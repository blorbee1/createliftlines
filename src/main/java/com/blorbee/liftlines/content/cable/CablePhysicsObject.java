package com.blorbee.liftlines.content.cable;

import dev.ryanhcode.sable.api.physics.object.rope.RopePhysicsObject;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.List;

public final class CablePhysicsObject extends RopePhysicsObject {
    private static final double SEGMENT_LENGTH = 1.0;
    private static final double BOUNDS_RADIUS = 0.125;
    private static final double GRAVITY_PER_TICK = 0.00005;
    private static final double VELOCITY_RETENTION = 0.8;
    private static final int CONSTRAINT_ITERATIONS = 32;
    private final Vector3d start;
    private final Vector3d end;
    private final double segmentRestLength;
    private final List<Vector3d> previousPoints;

    public CablePhysicsObject(Vector3dc start, Vector3dc end, double slack) {
        super(makePoints(start, end, slack), BOUNDS_RADIUS);
        this.start = new Vector3d(start);
        this.end = new Vector3d(end);
        double distance = start.distance(end);
        double restLength = distance - Math.min(0.95, distance * 0.076) + slack;
        this.segmentRestLength = restLength / (points.size() - 1);
        this.previousPoints = new ArrayList<>(points.size());
        for (Vector3d point : points)
            previousPoints.add(new Vector3d(point));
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

    public boolean setEndpoints(Vector3dc start, Vector3dc end) {
        double distance = start.distance(end);
        if (!start.isFinite() || !end.isFinite() || !Double.isFinite(distance) || distance < .001 || distance > 256)
            return false;

        this.start.set(start);
        this.end.set(end);
        return true;
    }

    @Override
    public void onAddition(SubLevelPhysicsSystem physicsSystem) {
        active = true;
    }

    @Override
    public void wakeUp() {}

    @Override
    protected void remove() {
        active = false;
    }

    public void updateFromPhysics() {
        if (!isActive())
            return;

        int last = points.size() - 1;
        for (int i = 1; i < last; i++) {
            Vector3d point = points.get(i);
            Vector3d velocity = new Vector3d(point).sub(previousPoints.get(i)).mul(VELOCITY_RETENTION);
            previousPoints.get(i).set(point);
            point.add(velocity).add(0, -GRAVITY_PER_TICK, 0);
        }

        for (int iteration = 0; iteration < CONSTRAINT_ITERATIONS; iteration++) {
            points.getFirst().set(start);
            points.getLast().set(end);
            for (int i = 0; i < last; i++) {
                Vector3d first = points.get(i);
                Vector3d second = points.get(i + 1);
                Vector3d delta = new Vector3d(second).sub(first);
                double length = delta.length();
                if (length < 1e-8)
                    continue;

                double error = (length - segmentRestLength) / length;
                if (i == 0)
                    second.fma(-error, delta);
                else if (i + 1 == last)
                    first.fma(error, delta);
                else {
                    first.fma(error * 0.5, delta);
                    second.fma(-error * 0.5, delta);
                }
            }
        }
        points.getFirst().set(start);
        points.getLast().set(end);
    }
}
