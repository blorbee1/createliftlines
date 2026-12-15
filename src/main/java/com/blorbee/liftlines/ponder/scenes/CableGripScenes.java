package com.blorbee.liftlines.ponder.scenes;

import com.blorbee.liftlines.content.cable_grip.CableGripBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

public class CableGripScenes {
    public static void intro(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("cable_grip", "Building a Chairlift");

        BlockPos first = util.grid().at(2, 5, 6);
        BlockPos second = util.grid().at(10, 5, 6);
        BlockPos grip = util.grid().at(8, 5, 4);
        LiftLineScene line = new LiftLineScene(scene, util, first, second);
        line.showBase(13, .64f);
        line.showWheels();
        line.connect();
        scene.rotateCameraY(20);
        scene.idle(20);

        Vec3 cable = line.nearCable(grip.getX() + .5);
        Vector3d attachment = CableGripBlockEntity.CABLE_ATTACHMENT;
        Vec3 pivot = Vec3.atLowerCornerOf(grip).add(attachment.x, attachment.y, attachment.z);
        scene.overlay().showText(60)
            .attachKeyFrame()
            .text("Right-click the cable with a Cable Grip")
            .pointAt(cable)
            .placeNearTarget();
        scene.idle(12);
        scene.overlay().showControls(cable, Pointing.DOWN, 30)
            .rightClick().withItem(CLLBlocks.CABLE_GRIP.asStack());
        scene.idle(10);
        ElementLink<WorldSectionElement> chair = hang(scene, util.select().position(grip), pivot, cable);
        scene.idle(45);

        Vec3 mount = cable.add(0, -attachment.y, 0);
        scene.overlay().showText(60)
            .attachKeyFrame()
            .text("Build directly onto the plate beneath the hook")
            .pointAt(mount)
            .placeNearTarget();
        scene.idle(12);
        scene.world().showSectionAndMerge(util.select().position(grip.below()), Direction.UP, chair);
        scene.idle(18);
        scene.world().showSectionAndMerge(util.select().position(grip.below(2)), Direction.UP, chair);
        scene.idle(35);

        for (Direction side : new Direction[] {Direction.WEST, Direction.EAST}) {
            BlockPos seat = grip.below().relative(side);
            attachBlocks(scene, chair, util.select().fromTo(seat, seat.below()), pivot, cable);
        }

        scene.overlay().showText(55)
            .attachKeyFrame()
            .text("The grip automatically carries everything you build onto it")
            .pointAt(mount.add(0, -1, -1))
            .placeNearTarget();
        scene.idle(30);

        int ticks = 60;
        double travel = 4;
        float speed = (float) (travel * 600 / (ticks * Math.PI * CableWheelBlockEntity.CABLE_RADIUS));
        line.drive(speed);
        scene.effects().rotationDirectionIndicator(second);
        scene.world().moveSection(chair, new Vec3(-travel, 0, 0), ticks);
        scene.idle(ticks);
        line.drive(0);
        scene.idle(15);

        line.drive(-speed);
        scene.effects().rotationDirectionIndicator(first);
        scene.world().moveSection(chair, new Vec3(travel, 0, 0), ticks);
        scene.idle(ticks);
        line.drive(0);
        scene.markAsFinished();
    }

    public static void attachBlocks(CreateSceneBuilder scene, ElementLink<WorldSectionElement> carriage, Selection blocks, Vec3 pivot, Vec3 hook) {
        ElementLink<WorldSectionElement> cargo = hang(scene, blocks, pivot, hook);
        scene.idle(15);
        scene.addInstruction(s -> s.resolve(cargo).mergeOnto(s.resolve(carriage)));
    }

    public static ElementLink<WorldSectionElement> hang(CreateSceneBuilder scene, Selection blocks, Vec3 pivot, Vec3 cable) {
        ElementLink<WorldSectionElement> section = scene.world().showIndependentSection(blocks, Direction.UP);
        scene.world().configureCenterOfRotation(section, pivot);
        double yaw = CableGripBlockEntity.outwardYaw(new Vector3d(-1, 0, 0));
        scene.world().rotateSection(section, 0, Math.toDegrees(yaw), 0, 0);
        scene.world().moveSection(section, cable.subtract(pivot), 0);
        return section;
    }
}

