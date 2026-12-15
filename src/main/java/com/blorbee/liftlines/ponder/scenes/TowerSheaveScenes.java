package com.blorbee.liftlines.ponder.scenes;

import com.blorbee.liftlines.content.cable.CableRoute;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public class TowerSheaveScenes {
    public static void intro(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("tower_sheaves", "Routing Cable over a Tower");

        BlockPos first = util.grid().at(2, 3, 7);
        BlockPos second = util.grid().at(12, 3, 7);
        BlockPos front = util.grid().at(7, 4, 5);
        BlockPos back = util.grid().at(7, 4, 9);
        LiftLineScene line = new LiftLineScene(scene, util, first, second);
        line.showBase(15, .57f);
        line.showWheels();

        scene.world().showSection(util.select().fromTo(7, 1, 7, 7, 3, 7), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(front.south(), back.north()), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().position(front), Direction.SOUTH);
        scene.idle(8);
        scene.world().showSection(util.select().position(back), Direction.NORTH);
        scene.idle(15);

        scene.overlay().showOutline(PonderPalette.INPUT, "pair", util.select().position(front).add(util.select().position(back)), 70);
        scene.overlay().showText(70)
            .attachKeyFrame()
            .text("Place a level pair of Tower Sheaves with three blocks between them")
            .pointAt(util.vector().topOf(front))
            .placeNearTarget();
        scene.idle(75);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "spacing", util.select().fromTo(front.south(), back.north()), 55);
        scene.overlay().showText(55)
            .text("Leave five blocks between them for Large Cable Wheels")
            .pointAt(util.vector().topOf(7, 4, 7))
            .placeNearTarget();
        scene.idle(60);

        line.select(first);
        scene.idle(25);
        scene.overlay().showText(65)
            .attachKeyFrame()
            .text("Select either roller on each tower before finishing at the second wheel")
            .pointAt(util.vector().topOf(front))
            .placeNearTarget();
        scene.idle(10);
        line.select(front);
        scene.overlay().showOutline(PonderPalette.GREEN, "partner", util.select().position(back), 25);
        scene.idle(25);
        line.select(second);
        line.connect(new CableRoute.Pair(back, front));
        scene.idle(25);

        line.drive(8);
        scene.rotateCameraY(25);
        scene.overlay().showText(65)
            .attachKeyFrame()
            .text("Each tower splits a long span into shorter, supported spans")
            .pointAt(util.vector().topOf(back))
            .placeNearTarget();
        scene.idle(70);

        scene.world().showSection(util.select().position(front.west()), Direction.EAST);
        scene.idle(15);
        line.connect(new CableRoute.Pair(back, front, 0, 0, 1, 0));
        scene.world().showSection(util.select().position(front.east()), Direction.WEST);
        scene.idle(15);
        line.connect(new CableRoute.Pair(back, front, 0, 0, 1, 1));
        scene.overlay().showOutline(PonderPalette.GREEN, "row", util.select().fromTo(front.west(), front.east()), 70);
        scene.overlay().showText(70)
            .attachKeyFrame()
            .text("Extend either row along the cable, even while the lift is running")
            .pointAt(util.vector().topOf(front))
            .placeNearTarget();
        scene.idle(75);
        scene.markAsFinished();
    }
}

