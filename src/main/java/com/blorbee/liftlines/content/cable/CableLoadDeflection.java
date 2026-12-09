package com.blorbee.liftlines.content.cable;

import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.ArrayList;
import java.util.List;

public class CableLoadDeflection {
    private static final double DEFLECTION_PER_MASS_BLOCK = 0.005;
    private static final double DISTANCE_SAG_START = 8.0;
    private static final double DISTANCE_SAG_PER_BLOCK = 0.0125;
    private static final double RESPONSE = 0.2;
    private double[] deflection = new double[0];

    public record Load(Vector3dc position, double mass) {}

    public List<Vector3d> apply(List<Vector3d> points, List<Load> loads, CableStrength strength) {
        if (points.size() < 2)
            return points;
        if (deflection.length != points.size())
            deflection = new double[points.size()];

        Vector3d start = points.getFirst();
        Vector3d end = points.getLast();
        double dx = end.x - start.x;
        double dz = end.z - start.z;
        double horizontalSquared = dx * dx + dz * dz;
        if (horizontalSquared < 1e-8)
            return points;

        double length = start.distance(end);
        double distanceSag = Math.max(0, Math.sqrt(horizontalSquared) - DISTANCE_SAG_START) * DISTANCE_SAG_PER_BLOCK;
        double[] targets = new double[points.size()];
        for (Load load : loads) {
            if (!Double.isFinite(load.mass()) || load.mass() <= 0)
                continue;

            double t = ((load.position().x() - start.x) * dx + (load.position().z() - start.z) * dz) / horizontalSquared;
            if (t <= 0 || t >= 1)
                continue;

            double offsetX = load.position().x() - (start.x + dx * t);
            double offsetZ = load.position().z() - (start.z + dz * t);
            if (offsetX * offsetX + offsetZ * offsetZ > 1)
                continue;

            for (int i = 1; i < points.size() - 1; i++) {
                double u = (double) i / (points.size() - 1);
                double influence = 4 * Math.min(u, t) * (1 - Math.max(u, t));
                targets[i] += load.mass() * length * DEFLECTION_PER_MASS_BLOCK * strength.deflectionMultiplier() * influence;
            }
        }

        List<Vector3d> result = new ArrayList<>(points.size());
        for (int i = 0; i < points.size(); i++) {
            double position = (double) i / (points.size() - 1);
            double unloadedSag = distanceSag * 4 * position * (1 - position);
            double target = unloadedSag + Math.min(targets[i], length * strength.maxDeflectionFraction());
            deflection[i] += (target - deflection[i]) * RESPONSE;
            result.add(new Vector3d(points.get(i)).add(0, -deflection[i], 0));
        }
        return result;
    }

    public void clear() {
        deflection = new double[0];
    }
}
