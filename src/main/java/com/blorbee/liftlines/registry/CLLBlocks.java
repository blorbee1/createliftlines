package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlock;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveItem;
import com.blorbee.liftlines.content.cable_grip.CableGripBlock;
import com.blorbee.liftlines.content.cable_grip.CableGripItem;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockItem;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock;
import net.minecraft.world.item.ItemDisplayContext;
import com.simibubi.create.foundation.data.SharedProperties;
import com.simibubi.create.foundation.data.TagGen;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockModel;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.generators.ConfiguredModel;

import static com.blorbee.liftlines.CreateLiftLines.REGISTRATE;

public final class CLLBlocks {
    public static final BlockEntry<CableWheelPartBlock> CABLE_WHEEL_PART =
        REGISTRATE.block("cable_wheel_part", CableWheelPartBlock::new)
            .clientExtension(() -> CableWheelPartBlock.RenderProperties::new)
            .initialProperties(SharedProperties::wooden)
            .properties(p -> p.noOcclusion().noLootTable())
            .blockstate((c, p) ->
                p.simpleBlock(c.get(), p.models().getBuilder(c.getName())
                    .texture("particle", p.mcLoc("block/stripped_spruce_log_top"))))
            .register();

    public static final BlockEntry<CableWheelPartBlock> LARGE_CABLE_WHEEL_PART =
        REGISTRATE.block("large_cable_wheel_part", p -> new CableWheelPartBlock(p, 3))
            .clientExtension(() -> CableWheelPartBlock.RenderProperties::new)
            .initialProperties(SharedProperties::stone)
            .properties(p -> p.noOcclusion().noLootTable())
            .blockstate((c, p) ->
                p.simpleBlock(c.get(), p.models().getBuilder(c.getName())
                    .texture("particle", "create:block/industrial_iron_block")))
            .register();

    public static final BlockEntry<CableWheelBlock> CABLE_WHEEL =
        REGISTRATE.block("cable_wheel", CableWheelBlock::new)
            .initialProperties(SharedProperties::wooden)
            .properties(p -> p.mapColor(MapColor.WOOD).noOcclusion())
            .transform(TagGen.axeOrPickaxe())
            .blockstate((c, p) ->
                p.getVariantBuilder(c.get()).forAllStates(state ->
                    ConfiguredModel.builder().modelFile(p.models().getExistingFile(p.modLoc("block/cable_wheel/cable_wheel")))
                        .rotationX(state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y ? 0 : 90)
                        .rotationY(state.getValue(BlockStateProperties.AXIS) == Direction.Axis.X ? 90 : 0)
                        .build()))
            .onRegister(block -> BlockStressValues.IMPACTS.register(block, () -> 2.0))
            .onRegister(CreateRegistrate.blockModel(() -> BracketedKineticBlockModel::new))
            .lang("Cable Wheel")
            .item(CableWheelBlockItem::new)
            .model((c, p) ->
                p.withExistingParent(c.getName(), p.modLoc("block/cable_wheel/cable_wheel"))
                    .transforms()
                        .transform(ItemDisplayContext.GUI).rotation(30, 225, 0).scale(0.22f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(0, 45, 0).scale(0.22f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND).rotation(0, 225, 0).scale(0.22f).end()
                        .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75, 45, 0).scale(0.22f).end()
                        .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND).rotation(75, 225, 0).scale(0.22f).end()
                        .transform(ItemDisplayContext.GROUND).scale(0.22f).end()
                        .transform(ItemDisplayContext.FIXED).scale(0.22f).end().end())
            .build()
            .register();

    public static final BlockEntry<CableWheelBlock> LARGE_CABLE_WHEEL =
        REGISTRATE.block("large_cable_wheel", p -> new CableWheelBlock(p, 2.95, 2, 1.4))
            .initialProperties(SharedProperties::stone)
            .properties(p -> p.mapColor(MapColor.METAL).noOcclusion())
            .transform(TagGen.pickaxeOnly())
            .blockstate((c, p) ->
                p.getVariantBuilder(c.get()).forAllStates(state ->
                    ConfiguredModel.builder().modelFile(p.models().getExistingFile(p.modLoc("block/large_cable_wheel/large_cable_wheel")))
                        .rotationX(state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y ? 0 : 90)
                        .rotationY(state.getValue(BlockStateProperties.AXIS) == Direction.Axis.X ? 90 : 0)
                        .build()))
            .onRegister(block -> BlockStressValues.IMPACTS.register(block, () -> 2.0))
            .onRegister(CreateRegistrate.blockModel(() -> BracketedKineticBlockModel::new))
            .lang("Large Cable Wheel")
            .item(CableWheelBlockItem::new)
            .model((c, p) ->
                p.withExistingParent(c.getName(), p.modLoc("block/large_cable_wheel/large_cable_wheel"))
                    .transforms()
                        .transform(ItemDisplayContext.GUI).rotation(30, 225, 0).scale(0.16f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(0, 45, 0).scale(0.16f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND).rotation(0, 225, 0).scale(0.16f).end()
                        .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75, 45, 0).scale(0.16f).end()
                        .transform(ItemDisplayContext.THIRD_PERSON_LEFT_HAND).rotation(75, 225, 0).scale(0.16f).end()
                        .transform(ItemDisplayContext.GROUND).scale(0.16f).end()
                        .transform(ItemDisplayContext.FIXED).scale(0.16f).end().end())
            .build()
            .register();

    public static final BlockEntry<CableGripBlock> CABLE_GRIP =
        REGISTRATE.block("cable_grip", CableGripBlock::new)
            .initialProperties(SharedProperties::stone)
            .properties(BlockBehaviour.Properties::noOcclusion)
            .transform(TagGen.pickaxeOnly())
            .blockstate((c, p) ->
                p.simpleBlock(c.get(), p.models().getExistingFile(p.modLoc("block/cable_grip/cable_grip"))))
            .lang("Cable Grip")
            .item(CableGripItem::new)
            .model((c, p) ->
                p.withExistingParent(c.getName(), p.modLoc("block/cable_grip/cable_grip"))
                    .transforms()
                        .transform(ItemDisplayContext.GUI).rotation(30, 225, 0).scale(0.6f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(0, 45, 0).scale(0.6f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND).rotation(0, 225, 0).scale(0.6f).end()
                        .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75, 45, 0).translation(0, 2.5f, 0).scale(0.55f).end()
                        .transform(ItemDisplayContext.GROUND).translation(0, 3, 0).scale(0.25f).end()
                        .transform(ItemDisplayContext.FIXED).scale(0.5f).end().end())
            .build()
            .register();

    public static final BlockEntry<TowerSheaveBlock> TOWER_SHEAVE =
        REGISTRATE.block("tower_sheave", TowerSheaveBlock::new)
            .initialProperties(SharedProperties::stone)
            .properties(BlockBehaviour.Properties::noCollission)
            .transform(TagGen.pickaxeOnly())
            .blockstate((c, p) -> p.getVariantBuilder(c.get()).forAllStates(state ->
                ConfiguredModel.builder()
                    .modelFile(p.models().getExistingFile(p.modLoc("block/tower_sheave/tower_sheave_placed")))
                    .rotationY(state.getValue(TowerSheaveBlock.AXIS) == Direction.Axis.Z ? 90 : 0)
                    .build()))
            .lang("Tower Sheave")
            .item(TowerSheaveItem::new).model((c, p) ->
                p.withExistingParent(c.getName(), p.modLoc("block/tower_sheave/tower_sheave"))
                    .transforms()
                        .transform(ItemDisplayContext.GUI).rotation(30, 225, 0).translation(1, -2.75f, 0).scale(0.8f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(0, 45, 0).translation(0, -2.5f, 0).scale(0.75f).end()
                        .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND).rotation(0, 225, 0).translation(0, -2.5f, 0).scale(0.75f).end()
                        .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75, 45, 0).scale(0.7f).end()
                        .transform(ItemDisplayContext.GROUND).translation(0, 1, 0).scale(0.25f).end()
                        .transform(ItemDisplayContext.FIXED).translation(0, -2, 0).scale(0.5f).end().end()).build()
            .register();

    public static void register() {
        BlockMovementChecks.registerAttachedCheck(CableWheelPartBlock::attachedToWheel);
    }
}







