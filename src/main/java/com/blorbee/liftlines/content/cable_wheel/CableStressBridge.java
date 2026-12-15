package com.blorbee.liftlines.content.cable_wheel;

final public class CableStressBridge {
    static float localStress(float networkStress, float publishedImpact, float speed, float wheelImpact) {
        float rpm = Math.abs(speed);
        if (!Float.isFinite(networkStress) || !Float.isFinite(publishedImpact) || !Float.isFinite(rpm) || !Float.isFinite(wheelImpact))
            return 0;
        return Math.max(0, networkStress - Math.max(0, publishedImpact) * rpm + Math.max(0, wheelImpact) * rpm);
    }

    static float combinedImpact(float wheelImpact, float remoteStress, float speed) {
        float rpm = Math.abs(speed);
        if (rpm < 1e-4f || !Float.isFinite(rpm) || !Float.isFinite(remoteStress))
            return wheelImpact;
        return wheelImpact + Math.max(0, remoteStress) / rpm;
    }
}
