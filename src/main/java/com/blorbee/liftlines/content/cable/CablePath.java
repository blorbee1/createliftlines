package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import net.minecraft.world.level.Level;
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

    public static CablePath empty() {
        return new CablePath(List.of());
    }

    public static CablePath create(BlockPos first, BlockPos second, List<Vector3d> left, List<Vector3d> right) {
        return create(first, second, List.of(), left, right, CableWheelBlockEntity.CABLE_RADIUS);
    }

    public static CablePath create(BlockPos first, BlockPos second, List<CableRoute.Pair> sheaves, List<Vector3d> left, List<Vector3d> right, double radius) {
        if (left.size() < 2 || right.size() < 2 || first.getX() == second.getX() && first.getZ() == second.getZ() && sheaves.isEmpty())
            return new CablePath(List.of());

        Vector3d startCenter = CableRoute.wheelCenter(first);
        Vector3d endCenter = CableRoute.wheelCenter(second);

        Vector3d next = sheaves.isEmpty() ? endCenter : sheaves.getFirst().center();
        Vector3d previous = sheaves.isEmpty() ? startCenter : sheaves.getLast().center();

        Vector3d startForward = new Vector3d(next.x - startCenter.x, 0, next.z - startCenter.z).normalize();
        Vector3d endForward = new Vector3d(endCenter.x - previous.x, 0, endCenter.z - previous.z).normalize();

        Vector3d startSide = new Vector3d(-startForward.z, 0, startForward.x);
        Vector3d endSide = new Vector3d(-endForward.z, 0, endForward.x);

        List<Vector3d> startArc = arc(first, startSide, startForward, -1, radius);
        List<Vector3d> endArc = arc(second, endSide, endForward, 1, radius);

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

    public static CablePath createWorld(Level level, CableWheelBlockEntity first, CableWheelBlockEntity second,
                                        List<CableRoute.Pair> sheaves, List<Vector3d> left, List<Vector3d> right, double radius) {
        if (SimulatedHelper.getContainingSubLevel(first) == null && SimulatedHelper.getContainingSubLevel(second) == null
            && sheaves.stream().allMatch(pair -> pair.subLevelId() == null))
            return create(first.getBlockPos(), second.getBlockPos(), sheaves, left, right, radius);
        if (left.size() < 2 || right.size() < 2)
            return new CablePath(List.of());

        Vector3d start = CableRoute.worldPosition(first, CableRoute.wheelCenter(first.getBlockPos()));
        Vector3d end = CableRoute.worldPosition(second, CableRoute.wheelCenter(second.getBlockPos()));
        Vector3d next = sheaves.isEmpty() ? end : CableRoute.worldPairCenter(level, sheaves.getFirst());
        Vector3d previous = sheaves.isEmpty() ? start : CableRoute.worldPairCenter(level, sheaves.getLast());

        Vector3d startAxis = CableRoute.worldDirection(first, new Vector3d(0, 1, 0));
        Vector3d endAxis = CableRoute.worldDirection(second, new Vector3d(0, 1, 0));

        Vector3d startForward = new Vector3d(next).sub(start);
        startForward.fma(-startForward.dot(startAxis), startAxis).normalize();

        Vector3d endForward = new Vector3d(end).sub(previous);
        endForward.fma(-endForward.dot(endAxis), endAxis).normalize();

        Vector3d startSide = new Vector3d(startForward).cross(startAxis).normalize();
        Vector3d endSide = new Vector3d(endForward).cross(endAxis).normalize();

        List<Vector3d> startArc = arc(start, startSide, startForward, -1, radius);
        List<Vector3d> endArc = arc(end, endSide, endForward, 1, radius);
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

    private static List<Vector3d> arc(Vector3d center, Vector3d side, Vector3d forward, int outward, double radius) {
        List<Vector3d> result = new ArrayList<>();
        for (int i = 0; i <= 16; i++) {
            double angle = Math.PI * i / 16;
            result.add(new Vector3d(center).fma(radius * Math.cos(angle), side).fma(outward * radius * Math.sin(angle), forward));
        }
        return result;
    }

    private static List<Vector3d> arc(BlockPos wheel, Vector3d side, Vector3d forward, int outward, double radius) {
        List<Vector3d> result = new ArrayList<>();
        Vector3d center = new Vector3d(wheel.getX() + 0.5, wheel.getY() + 0.5, wheel.getZ() + 0.5);
        for (int i = 0; i <= 16; i++) {
            double angle = Math.PI * i / 16;
            result.add(new Vector3d(center).fma(radius * Math.cos(angle), side).fma(outward * radius * Math.sin(angle), forward));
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
