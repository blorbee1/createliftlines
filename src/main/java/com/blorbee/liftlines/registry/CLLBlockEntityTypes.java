package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlockEntity;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveRenderer;
import com.blorbee.liftlines.content.cable_grip.CableGripBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.CableWheelRenderer;
import com.tterrag.registrate.util.entry.BlockEntityEntry;

import static com.blorbee.liftlines.CreateLiftLines.REGISTRATE;

public final class CLLBlockEntityTypes {
    public static final BlockEntityEntry<CableWheelBlockEntity> CABLE_WHEEL = REGISTRATE
        .blockEntity("cable_wheel", CableWheelBlockEntity::new)
        .validBlocks(CLLBlocks.CABLE_WHEEL, CLLBlocks.LARGE_CABLE_WHEEL)
        .renderer(() -> CableWheelRenderer::new)
        .register();

    public static final BlockEntityEntry<CableGripBlockEntity> CABLE_GRIP = REGISTRATE
        .blockEntity("cable_grip", CableGripBlockEntity::new)
        .validBlocks(CLLBlocks.CABLE_GRIP)
        .register();

    public static final BlockEntityEntry<TowerSheaveBlockEntity> TOWER_SHEAVE = REGISTRATE
        .blockEntity("tower_sheave", TowerSheaveBlockEntity::new)
        .validBlocks(CLLBlocks.TOWER_SHEAVE)
        .renderer(() -> TowerSheaveRenderer::new)
        .register();

    public static void register() {}
}

