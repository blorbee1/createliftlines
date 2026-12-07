package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlock;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock;
import com.blorbee.liftlines.content.fixed_grip.FixedGripBlock;
import com.blorbee.liftlines.content.fixed_grip.FixedGripItem;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockItem;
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
                p.getVariantBuilder(c.get()).forAllStates(state ->
                    ConfiguredModel.builder()
                        .modelFile(p.models().getExistingFile(p.mcLoc("block/air")))
                        .build()))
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

    public static final BlockEntry<FixedGripBlock> FIXED_GRIP =
        REGISTRATE.block("fixed_grip", FixedGripBlock::new)
            .initialProperties(SharedProperties::stone)
            .properties(BlockBehaviour.Properties::noOcclusion)
            .transform(TagGen.pickaxeOnly())
            .blockstate((c, p) ->
                p.simpleBlock(c.get(), p.models()
                    .withExistingParent("block/fixed_grip_render", p.modLoc("block/fixed_grip"))
                    .texture("missing", p.mcLoc("block/iron_block"))
                    .texture("particle", p.mcLoc("block/iron_block"))))
            .lang("Fixed Grip")
            .item(FixedGripItem::new)
            .model((c, p) ->
                p.withExistingParent(c.getName(), p.modLoc("block/fixed_grip_render")))
            .build()
            .register();

    public static final BlockEntry<TowerSheaveBlock> TOWER_SHEAVE =
        REGISTRATE.block("tower_sheave", TowerSheaveBlock::new)
            .initialProperties(SharedProperties::stone)
            .properties(BlockBehaviour.Properties::noCollission)
            .transform(TagGen.pickaxeOnly())
            .blockstate((c, p) ->
                p.simpleBlock(c.get(), p.models().getExistingFile(p.mcLoc("block/grass_block"))))
            .lang("Tower Sheave")
            .item().model((c, p) ->
                p.withExistingParent(c.getName(), p.mcLoc("block/grass_block"))).build()
            .register();

    public static void register() {}
}







