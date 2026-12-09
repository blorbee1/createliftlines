package com.blorbee.liftlines.content.cable;

public enum CableStrength {
    IRON(64, 1.0),
    REINFORCED(200, 0.45);

    private final double capacity;

    private final double deflectionMultiplier;

    CableStrength(double capacity, double deflectionMultiplier) {
        this.capacity = capacity;
        this.deflectionMultiplier = deflectionMultiplier;
    }

    public double deflectionMultiplier() {
        return deflectionMultiplier;
    }

    public double capacity() {
        return capacity;
    }
}
