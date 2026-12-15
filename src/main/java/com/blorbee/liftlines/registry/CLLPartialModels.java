package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.CreateLiftLines;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;

public final class CLLPartialModels {
    public static final PartialModel TOWER_SHEAVE =
        PartialModel.of(CreateLiftLines.path("block/tower_sheave/tower_sheave"));

    public static final PartialModel SHEAVE_BEARING =
        PartialModel.of(CreateLiftLines.path("block/tower_sheave/bearing"));

    public static final PartialModel CABLE_STRAND =
        PartialModel.of(CreateLiftLines.path("block/cable/strand"));
    public static final PartialModel CABLE_KNOT =
        PartialModel.of(CreateLiftLines.path("block/cable/knot"));

    public static final PartialModel REINFORCED_KNOT =
        PartialModel.of(CreateLiftLines.path("block/cable/reinforced_knot"));
    public static final PartialModel FLEXIBLE_KNOT =
        PartialModel.of(CreateLiftLines.path("block/cable/flexible_knot"));

    public static void register() {}
}
