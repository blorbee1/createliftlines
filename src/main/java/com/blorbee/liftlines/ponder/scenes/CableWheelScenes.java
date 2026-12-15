package com.blorbee.liftlines.ponder.scenes;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public class CableWheelScenes {
    public static void intro(SceneBuilder builder, SceneBuildingUtil util) {
        drive(builder, util, false);
    }

    public static void large(SceneBuilder builder, SceneBuildingUtil util) {
        drive(builder, util, true);
    }

    private static void drive(SceneBuilder builder, SceneBuildingUtil util, boolean large) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        if (large)
            scene.title("large_cable_wheels", "Driving a Lift with Large Cable Wheels");
        else
            scene.title("cable_wheels", "Driving a Cable Loop");

        BlockPos first = util.grid().at(3, 3, 8);
        BlockPos second = util.grid().at(13, 3, 8);
        BlockPos motor = first.below(2);
        BlockPos output = second.above();
        LiftLineScene line = new LiftLineScene(scene, util, first, second);
        line.showBase(17, large ? .48f : .52f);
        line.showWheels();

        scene.overlay().showText(60)
            .attachKeyFrame()
            .text("Use two Cable Wheels of the same size")
            .pointAt(util.vector().topOf(second))
            .placeNearTarget();
        scene.idle(12);
        line.select(first);
        scene.idle(20);
        line.select(second);
        line.connect();
        scene.idle(28);

        scene.world().setKineticSpeed(util.select().position(motor), 12);
        line.drive(12);
        scene.effects().rotationDirectionIndicator(first.below());
        scene.overlay().showText(60)
            .attachKeyFrame()
            .text("Power either shaft to set the entire loop in motion")
            .pointAt(util.vector().centerOf(first.below()))
            .placeNearTarget();
        scene.idle(65);

        scene.world().showSection(util.select().position(output), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(output), 12);
        scene.idle(12);
        scene.world().showSection(util.select().position(output.east()), Direction.WEST);
        scene.world().setKineticSpeed(util.select().position(output.east()), -12);
        scene.idle(12);
        scene.effects().rotationDirectionIndicator(output);
        scene.overlay().showText(65)
            .attachKeyFrame()
            .colored(PonderPalette.OUTPUT)
            .text("The opposite wheel delivers the same RPM to other machines")
            .pointAt(util.vector().topOf(output))
            .placeNearTarget();
        scene.idle(70);

        scene.rotateCameraY(30);
        scene.world().multiplyKineticSpeed(util.select().everywhere(), 2);
        scene.effects().rotationSpeedIndicator(first);
        scene.effects().rotationSpeedIndicator(second);
        scene.overlay().showText(75)
            .attachKeyFrame()
            .text(large ? "At the same RPM, larger wheels move more cable and require more stress under load"
                : "Increasing the RPM moves the cable faster and uses more stress")
            .pointAt(util.vector().topOf(first))
            .placeNearTarget();
        scene.idle(80);
        scene.markAsFinished();
    }
}

