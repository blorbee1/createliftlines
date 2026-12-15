package com.blorbee.liftlines.ponder.scenes;

import com.blorbee.liftlines.content.cable.CableRoute;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.registry.CLLItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

record LiftLineScene(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos first, BlockPos second) {
    void showBase(int size, float scale) {
        scene.configureBasePlate(0, 0, size);
        scene.scaleSceneView(scale);
        scene.setSceneOffsetY(1 - first.getY() * .5f);
        scene.removeShadow();
        scene.world().showSection(util.select().layer(0), Direction.UP);
        scene.idle(10);
    }

    void showWheels() {
        for (BlockPos wheel : List.of(first, second)) {
            BlockPos base = util.grid().at(wheel.getX(), 1, wheel.getZ());
            scene.world().showSection(util.select().fromTo(base, wheel.below()), Direction.DOWN);
            scene.idle(6);
            scene.world().showSection(util.select().position(wheel), Direction.DOWN);
            scene.idle(12);
        }
        scene.idle(5);
    }

    void select(BlockPos pos) {
        select(pos, CLLItems.IRON_CABLE.asStack());
    }

    void select(BlockPos pos, ItemStack cable) {
        String itemId = BuiltInRegistries.ITEM.getKey(cable.getItem()).toString();
        scene.world().modifyBlockEntity(first, CableWheelBlockEntity.class, wheel -> wheel.setVirtualCableType(itemId));
        scene.overlay().showControls(util.vector().topOf(pos), Pointing.DOWN, 25)
            .rightClick().withItem(cable);
        scene.idle(6);
        scene.overlay().showOutline(PonderPalette.GREEN, pos, util.select().position(pos), 22);
        scene.effects().indicateSuccess(pos);
    }

    void connect(CableRoute.Pair... sheaves) {
        scene.world().modifyBlockEntity(first, CableWheelBlockEntity.class,
            wheel -> wheel.setVirtualCable(second, true, List.of(sheaves)));
        scene.world().modifyBlockEntity(second, CableWheelBlockEntity.class,
            wheel -> wheel.setVirtualCable(first, false, List.of()));
    }

    void disconnect() {
        for (BlockPos pos : List.of(first, second))
            scene.world().modifyBlockEntity(pos, CableWheelBlockEntity.class,
                wheel -> wheel.setVirtualCable(null, false, List.of()));
    }

    void drive(float rpm) {
        for (BlockPos pos : List.of(first, second))
            scene.world().setKineticSpeed(util.select().fromTo(pos.below(), pos), rpm);
    }

    Vec3 nearCable(double x) {
        return new Vec3(x, first.getY() + .5, first.getZ() + .5 - CableWheelBlockEntity.CABLE_RADIUS);
    }
}

