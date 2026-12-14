package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.CreateLiftLines;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.createmod.catnip.render.SpriteShiftEntry;
import net.createmod.catnip.render.SpriteShifter;

public final class CLLPartialModels {
    public static final PartialModel TOWER_SHEAVE =
        PartialModel.of(CreateLiftLines.path("block/tower_sheave/tower_sheave"));

    public static final PartialModel CABLE_STRAND =
        PartialModel.of(CreateLiftLines.path("block/cable/strand"));
    public static final PartialModel CABLE_KNOT =
        PartialModel.of(CreateLiftLines.path("block/cable/knot"));

    public static final SpriteShiftEntry CABLE_SCROLL =
        SpriteShifter.get(CreateLiftLines.path("block/cable/cable"), CreateLiftLines.path("block/cable/cable_scroll"));

    public static void register() {}
}

