package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.config.ServerConfig;

public enum CableStrength {
    IRON(64, 1.0, 0.2),
    REINFORCED(200, 0.45, 0.2),
    FLEXIBLE(800, 8.0, 0.65);

    private final double capacity;
    private final double deflectionMultiplier;
    private final double maxDeflectionFraction;

    CableStrength(double capacity, double deflectionMultiplier, double maxDeflectionFraction) {
        this.capacity = capacity;
        this.deflectionMultiplier = deflectionMultiplier;
        this.maxDeflectionFraction = maxDeflectionFraction;
    }

    public double deflectionMultiplier() {
        return deflectionMultiplier;
    }

    public double maxDeflectionFraction() {
        return maxDeflectionFraction;
    }

    public int maxSpan() {
        return switch (this) {
            case IRON -> ServerConfig.MAX_IRON_CABLE_SPAN.get();
            case REINFORCED -> ServerConfig.MAX_REINFORCED_CABLE_SPAN.get();
            case FLEXIBLE -> ServerConfig.MAX_FLEXIBLE_CABLE_SPAN.get();
        };
    }

    public double capacity() {
        return capacity;
    }
}
