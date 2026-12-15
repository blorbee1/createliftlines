package com.blorbee.liftlines.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public class ServerConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue DROP_CABLE_ON_SNAP = BUILDER
        .comment("Return the cable items at the overloaded span when a cable snaps. If false, snapping destroys them.")
        .define("dropCableOnSnap", false);

    public static final ModConfigSpec.DoubleValue MAX_SUPPORT_MOVEMENT = BUILDER
        .comment("Maximum permitted movement of a cable support relative to the owner wheel, in blocks.")
        .defineInRange("maxCableSupportMovement", 1.0, 0.01, 64.0);

    public static final ModConfigSpec.IntValue MAX_IRON_CABLE_SPAN = BUILDER
        .comment("Maximum iron cable length in blocks between consecutive cable supports.")
        .defineInRange("maxCableSpanLength", 64, 1, 256);
    public static final ModConfigSpec.IntValue MAX_REINFORCED_CABLE_SPAN = BUILDER
        .comment("Maximum reinforced cable length in blocks between consecutive supports.")
        .defineInRange("maxReinforcedCableSpanLength", 64, 1, 256);
    public static final ModConfigSpec.IntValue MAX_FLEXIBLE_CABLE_SPAN = BUILDER
        .comment("Maximum flexible cable length in blocks between consecutive supports.")
        .defineInRange("maxFlexibleCableSpanLength", 256, 1, 256);

    public static final ModConfigSpec.DoubleValue MIN_CABLE_SPAN = BUILDER
        .comment("Minimum horizontal distance in blocks between consecutive cable supports.")
        .defineInRange("minCableSpanLength", 3.0, 0.25, 64.0);
    public static final ModConfigSpec.DoubleValue CABLE_LENGTH_PER_ITEM = BUILDER
        .comment("Cable loop length in blocks supplied by one cable item; defaults to Create's chain ratio.")
        .defineInRange("cableLengthPerItem", 2.5, 0.125, 128.0);
    public static final ModConfigSpec.IntValue MAX_SHEAVE_PAIRS = BUILDER
        .comment("Maximum number of sheave pairs in one cable loop.")
        .defineInRange("maxSheavePairs", 64, 0, 256);
    public static final ModConfigSpec.DoubleValue MAX_CABLE_TURN = BUILDER
        .comment("Maximum horizontal turn in degrees at a sheave pair.")
        .defineInRange("maxCableTurnDegrees", 45.0, 0.0, 89.0);
    public static final ModConfigSpec.DoubleValue MAX_SHEAVE_ALIGNMENT = BUILDER
        .comment("Maximum angle in degrees between the cable direction and perpendicular to the sheave pair.")
        .defineInRange("maxSheaveAlignmentDegrees", 30.0, 0.0, 89.0);
    public static final ModConfigSpec.DoubleValue MAX_CABLE_INCLINE = BUILDER
        .comment("Maximum cable incline in degrees.")
        .defineInRange("maxCableInclineDegrees", 45.0, 0.0, 89.0);

    private static final ModConfigSpec SPEC = BUILDER.build();

    public static ModConfigSpec getSpec() {
        return SPEC;
    }
}
