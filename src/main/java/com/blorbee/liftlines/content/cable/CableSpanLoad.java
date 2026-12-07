package com.blorbee.liftlines.content.cable;

import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CableSpanLoad {
    private static final double REFERENCE_SPAN = 16;
    private static final double MAX_HORIZONTAL_OFFSET_SQUARED = 1;

    public record Span(Vector3dc start, Vector3dc end) {}
    public record Grip(UUID carriageId, Vector3dc position, double mass) {}
    public record Result(double load, Vector3dc position) {}

    public static List<Result> calculate(List<Span> spans, List<Grip> grips) {
        double[] loads = new double[spans.size()];
        double[] largest = new double[spans.size()];
        Vector3d[] positions = new Vector3d[spans.size()];
        Map<UUID, Integer> gripCounts = new HashMap<>();

        for (Grip grip : grips)
            if (Double.isFinite(grip.mass()) && grip.mass() > 0)
                gripCounts.merge(grip.carriageId(), 1, Integer::sum);

        for (Grip grip : grips) {
            if (!Double.isFinite(grip.mass()) || grip.mass() <= 0)
                continue;

            int best = -1;
            double bestDistance = MAX_HORIZONTAL_OFFSET_SQUARED;
            double bestT = 0;
            for (int i = 0; i < spans.size(); i++) {
                Span span = spans.get(i);
                double dx = span.end().x() - span.start().x();
                double dz = span.end().z() - span.start().z();
                double horizontalSquared = dx * dx + dz * dz;

                if (horizontalSquared < 1e-8)
                    continue;

                double t = ((grip.position().x() - span.start().x()) * dx + (grip.position().z() - span.start().z()) * dz) / horizontalSquared;
                if (t < 0 || t > 1)
                    continue;

                double x = grip.position().x() - (span.start().x() + dx * t);
                double z = grip.position().z() - (span.start().z() + dz * t);
                double distance = x * x + z * z;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = i;
                    bestT = t;
                }
            }

            if (best < 0)
                continue;

            Span span = spans.get(best);
            double length = span.start().distance(span.end());
            double contribution = grip.mass() / gripCounts.get(grip.carriageId()) * length / REFERENCE_SPAN * 4 * bestT * (1 - bestT);

            loads[best] += contribution;
            if (contribution > largest[best]) {
                largest[best] = contribution;
                positions[best] = new Vector3d(grip.position());
            }
        }

        List<Result> result = new ArrayList<>(spans.size());
        for (int i = 0; i < spans.size(); i++) {
            Vector3dc point = positions[i] != null ? positions[i] : new Vector3d(spans.get(i).start()).lerp(spans.get(i).end(), .5);
            result.add(new Result(loads[i], point));
        }

        return result;
    }
}
