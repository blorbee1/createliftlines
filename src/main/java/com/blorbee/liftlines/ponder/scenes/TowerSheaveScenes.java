package com.blorbee.liftlines.ponder.scenes;

import com.blorbee.liftlines.content.cable.CableRoute;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.registry.CLLItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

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

    public static void sublevels(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("tower_sublevels", "Turning a Lift with Rotated Towers");

        BlockPos first = util.grid().at(3, 3, 3);
        BlockPos second = util.grid().at(15, 3, 15);
        BlockPos a = util.grid().at(9, 4, 4);
        BlockPos b = util.grid().at(14, 4, 9);
        LiftLineScene line = new LiftLineScene(scene, util, first, second);
        line.showBase(19, .46f);
        line.showWheels();

        var towerA = showTower(scene, util, a);
        scene.idle(15);
        scene.overlay().showText(75)
            .attachKeyFrame()
            .text("Assemble the tower as a sublevel. Keep both sheaves on the same sublevel.")
            .pointAt(util.vector().topOf(a))
            .placeNearTarget();
        scene.idle(80);
        var towerB = showTower(scene, util, b);
        scene.idle(15);
        scene.overlay().showText(75)
            .text("Each tower can be on a separate sublevel, even with both wheels on the ground.")
            .pointAt(util.vector().topOf(b))
            .placeNearTarget();
        scene.idle(80);

        double yawA = -(Math.atan2(1, 6) + Math.PI / 4) / 2;
        double yawB = -Math.PI / 2 - yawA;
        scene.overlay().showText(85)
            .attachKeyFrame()
            .text("Before connecting, rotate each tower to guide the cable diagonally.")
            .pointAt(util.vector().topOf(a))
            .placeNearTarget();
        scene.idle(12);
        scene.world().rotateSection(towerA, 0, Math.toDegrees(yawA), 0, 30);
        scene.idle(20);
        scene.world().rotateSection(towerB, 0, Math.toDegrees(yawB), 0, 40);
        scene.idle(22);

        scene.overlay().showText(70)
            .text("Aim the rollers halfway between the incoming and outgoing directions.")
            .pointAt(util.vector().topOf(b))
            .placeNearTarget();
        scene.idle(75);
        scene.overlay().showText(100)
            .attachKeyFrame()
            .text("Select the first wheel, one sheave per tower, then the other wheel.")
            .pointAt(util.vector().topOf(first.above(2)))
            .placeNearTarget();
        line.select(first);
        scene.idle(21);
        selectRoller(scene, a, yawA);
        selectRoller(scene, b, yawB);
        line.select(second);
        scene.idle(10);

        var route = List.of(pair(a), pair(b));
        line.connect(route.getFirst(), route.getLast());
        scene.world().modifyBlockEntity(first, CableWheelBlockEntity.class, wheel -> {
            List<Vector3d> left = new ArrayList<>(wheel.getLeftPoints());
            List<Vector3d> right = new ArrayList<>(wheel.getRightPoints());
            for (int i = 0; i < route.size(); i++) {
                Vector3d center = route.get(i).center();
                double yaw = i == 0 ? yawA : yawB;
                Vector3d across = new Vector3d(0, 0, 2).rotateY(yaw);
                Vector3d along = new Vector3d(.45, 0, 0).rotateY(yaw);
                int entry = i * 2 + 1;
                left.set(entry, new Vector3d(center).add(across).sub(along));
                left.set(entry + 1, new Vector3d(center).add(across).add(along));
                right.set(entry, new Vector3d(center).sub(across).sub(along));
                right.set(entry + 1, new Vector3d(center).sub(across).add(along));
            }
            wheel.setVirtualPoints(left, right);
        });
        line.drive(8);
        scene.idle(20);
        scene.rotateCameraY(35);
        scene.overlay().showText(85)
            .attachKeyFrame()
            .text("For a sharper bend, split the turn across several towers like this.")
            .pointAt(util.vector().centerOf(a).lerp(util.vector().centerOf(b), .5))
            .placeNearTarget();
        scene.idle(90);
        scene.overlay().showText(80)
            .text("Once connected, keep the towers in position relative to the wheels or the cable can snap.")
            .pointAt(util.vector().topOf(b))
            .placeNearTarget();
        scene.idle(85);
        scene.markAsFinished();
    }

    private static ElementLink<WorldSectionElement> showTower(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos center) {
        var tower = scene.world().showIndependentSection(util.select().fromTo(center.below(3), center)
            .add(util.select().fromTo(center.north(2), center.south(2))), Direction.DOWN);
        scene.world().configureCenterOfRotation(tower, util.vector().centerOf(center));
        return tower;
    }

    private static CableRoute.Pair pair(BlockPos center) {
        return new CableRoute.Pair(center.south(2), center.north(2));
    }

    private static void selectRoller(CreateSceneBuilder scene, BlockPos center, double yaw) {
        Vec3 roller = Vec3.atCenterOf(center).add(new Vec3(0, .5, -2).yRot((float) yaw));
        scene.overlay().showControls(roller, Pointing.DOWN, 23)
            .rightClick().withItem(CLLItems.IRON_CABLE.asStack());
        scene.idle(26);
    }
}
