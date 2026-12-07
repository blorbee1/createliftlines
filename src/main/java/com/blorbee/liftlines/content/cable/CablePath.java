package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import net.minecraft.core.BlockPos;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.List;

public final class CablePath {
    private final List<Vector3d> points;
    private final double length;

    private CablePath(List<Vector3d> points) {
        this.points = points;
        double total = 0;
        for (int i = 1; i < points.size(); i++)
            total += points.get(i).distance(points.get(i - 1));
        length = total;
    }

    public static CablePath create(BlockPos first, BlockPos second, List<Vector3d> left, List<Vector3d> right) {
        if (left.size() < 2 || right.size() < 2 || first.getX() == second.getX() && first.getZ() == second.getZ())
            return new CablePath(List.of());

        Vector3d forward = new Vector3d(second.getX() - first.getX(), 0, second.getZ() - first.getZ()).normalize();
        Vector3d side = new Vector3d(-forward.z, 0, forward.x);
        List<Vector3d> startArc = arc(first, side, forward, -1);
        List<Vector3d> endArc = arc(second, side, forward, 1);
        List<Vector3d> loop = new ArrayList<>();
        loop.add(startArc.getFirst());
        for (Vector3dc point : left)
            loop.add(new Vector3d(point));
        loop.addAll(endArc);

        for (int i = right.size() - 1; i >= 0; i--)
            loop.add(new Vector3d(right.get(i)));
        for (int i = startArc.size() - 1; i >= 0; i--)
            loop.add(startArc.get(i));

        return new CablePath(loop);
    }

    private static List<Vector3d> arc(BlockPos wheel, Vector3d side, Vector3d forward, int outward) {
        List<Vector3d> result = new ArrayList<>();
        Vector3d center = new Vector3d(wheel.getX() + 0.5, wheel.getY() + 0.5, wheel.getZ() + 0.5);
        for (int i = 0; i <= 16; i++) {
            double angle = Math.PI * i / 16;
            result.add(new Vector3d(center).fma(CableWheelBlockEntity.CABLE_RADIUS * Math.cos(angle), side)
                .fma(outward * CableWheelBlockEntity.CABLE_RADIUS * Math.sin(angle), forward));
        }
        return result;
    }

    public List<Vector3d> points() {
        return points;
    }

    public double length() {
        return length;
    }

    public Vector3d position(double distance) throws IllegalStateException {
        if (length <= 0)
            throw new IllegalStateException("Cable path is empty");
        double remaining = CableLoopPosition.wrap(distance, length);

        for (int i = 1; i < points.size(); i++) {
            Vector3d from = points.get(i - 1);
            Vector3d to = points.get(i);
            double segmentLength = from.distance(to);
            if (segmentLength == 0)
                continue;
            if (remaining <= segmentLength)
                return new Vector3d(from).lerp(to, remaining / segmentLength);
            remaining -= segmentLength;
        }
        return new Vector3d(points.getFirst());
    }

    public double closestDistance(Vector3dc position) throws IllegalStateException {
        if (length <= 0)
            throw new IllegalStateException("Cable path is empty");

        double bestDistanceSquared = Double.POSITIVE_INFINITY;
        double best = 0;
        double traversed = 0;
        for (int i = 1; i < points.size(); i++) {
            Vector3d from = points.get(i - 1);
            Vector3d segment = new Vector3d(points.get(i)).sub(from);
            double segmentLength = segment.length();
            if (segmentLength == 0)
                continue;

            double fraction = Math.clamp(new Vector3d(position).sub(from).dot(segment) / (segmentLength * segmentLength), 0, 1);
            double distanceSquared = new Vector3d(from).fma(fraction, segment).distanceSquared(position);
            if (distanceSquared < bestDistanceSquared) {
                bestDistanceSquared = distanceSquared;
                best = traversed + fraction * segmentLength;
            }
            traversed += segmentLength;
        }
        return CableLoopPosition.wrap(best, length);
    }
}
