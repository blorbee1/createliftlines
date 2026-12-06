package com.blorbee.liftlines.content.cable;

public final class CableLoopPosition {
    public static double wrap(double position, double length) throws IllegalArgumentException {
        if (!Double.isFinite(position) || !Double.isFinite(length) || length <= 0)
            throw new IllegalArgumentException("Cable position and length must be finite, and length must be positive");

        double wrapped = position % length;
        if (wrapped < 0)
            wrapped += length;
        return wrapped >= length || wrapped == 0 ? 0 : wrapped;
    }

    public static double advance(double position, double distance, double length) throws IllegalArgumentException {
        if (!Double.isFinite(distance))
            throw new IllegalArgumentException("Travel distance must be finite");

        double start = wrap(position, length);
        double delta = distance % length;
        if (delta >= 0)
            return start >= length - delta ? start - (length - delta) : start + delta;
        return start < -delta ? length - (-delta - start) : start + delta;
    }
}
