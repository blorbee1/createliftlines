package com.blorbee.liftlines.content.cable;

public enum CableStrength {
    IRON(8),
    REINFORCED(20);

    private final double capacity;

    CableStrength(double capacity) {
        this.capacity = capacity;
    }

    public double capacity() {
        return capacity;
    }
}
