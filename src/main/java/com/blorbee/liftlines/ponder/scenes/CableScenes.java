package com.blorbee.liftlines.ponder.scenes;

import com.blorbee.liftlines.content.cable.CableLoadDeflection;
import com.blorbee.liftlines.content.cable.CableRoute;
import com.blorbee.liftlines.content.cable.CableStrength;
import com.blorbee.liftlines.content.cable_grip.CableGripBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.registry.CLLItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

public class CableScenes {
    public static void connecting(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("cable", "Connecting a Cable Loop");

        BlockPos first = util.grid().at(2, 3, 7);
        BlockPos second = util.grid().at(12, 3, 7);
        LiftLineScene line = new LiftLineScene(scene, util, first, second);
        line.showBase(15, .57f);
        line.showWheels();

        scene.overlay().showText(55)
            .attachKeyFrame()
            .text("Right-click a Cable Wheel with your chosen cable")
            .pointAt(util.vector().topOf(first))
            .placeNearTarget();
        scene.idle(18);
        line.select(first);
        scene.idle(35);

        scene.overlay().showText(55)
            .attachKeyFrame()
            .text("Select the other wheel to complete both sides of the loop")
            .pointAt(util.vector().topOf(second))
            .placeNearTarget();
        scene.idle(15);
        line.select(second);
        line.connect();
        scene.idle(40);

        line.drive(10);
        scene.rotateCameraY(30);
        scene.overlay().showText(65)
            .attachKeyFrame()
            .text("The entire loop uses one type of cable")
            .pointAt(line.nearCable(7.5))
            .placeNearTarget();
        scene.idle(70);

        line.drive(0);
        scene.overlay().showText(60)
            .attachKeyFrame()
            .text("Use Shears on a wheel or a Tower Sheave to recover the cable")
            .pointAt(util.vector().topOf(first))
            .placeNearTarget();
        scene.idle(20);
        scene.overlay().showControls(util.vector().topOf(first), Pointing.DOWN, 25)
            .rightClick().withItem(Items.SHEARS.getDefaultInstance());
        scene.idle(10);
        line.disconnect();
        scene.world().createItemEntity(first.getCenter().add(0, .6, 0), new Vec3(.08, .12, -.1), CLLItems.IRON_CABLE.asStack());
        scene.idle(42);

        line.select(second);
        scene.idle(25);
        Vec3 air = util.vector().of(7.5, 4, 7.5);
        scene.overlay().showText(70)
            .attachKeyFrame()
            .text("Sneak and right-click in the air to cancel an unfinished selection")
            .pointAt(air)
            .placeNearTarget();
        scene.overlay().showOutline(PonderPalette.INPUT, "selection", util.select().position(second), 35);
        scene.idle(12);
        scene.overlay().showControls(air, Pointing.DOWN, 30)
            .rightClick().whileSneaking().withItem(CLLItems.IRON_CABLE.asStack());
        scene.idle(60);
        scene.markAsFinished();
    }

    public static void load(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("cable_grip_load", "Cable Sag and Overloading");

        BlockPos first = util.grid().at(2, 7, 8);
        BlockPos second = util.grid().at(14, 7, 8);
        BlockPos grip = util.grid().at(8, 7, 6);
        LiftLineScene line = new LiftLineScene(scene, util, first, second);
        line.showBase(17, .52f);
        line.showWheels();
        scene.rotateCameraY(20);
        line.select(first);
        scene.idle(20);
        line.select(second);
        line.connect();
        scene.idle(25);

        Vec3 cable = line.nearCable(grip.getX() + .5);
        Vector3d attachment = CableGripBlockEntity.CABLE_ATTACHMENT;
        Vec3 pivot = Vec3.atLowerCornerOf(grip).add(attachment.x, attachment.y, attachment.z);
        Selection deck = util.select().fromTo(7, 5, 5, 9, 5, 7);
        Selection frame = util.select().fromTo(grip, grip.below()).add(deck);
        ElementLink<WorldSectionElement> carriage = CableGripScenes.hang(scene, frame, pivot, cable);
        scene.idle(18);

        CableLoadDeflection deflection = new CableLoadDeflection();
        double sag = sag(line, carriage, pivot, deflection, CableStrength.IRON, 6, 20);
        scene.overlay().showText(65)
            .attachKeyFrame()
            .text("The cable sags under the weight of the carriage")
            .pointAt(cable.add(0, -sag, 0))
            .placeNearTarget();
        scene.idle(65);

        Selection cargo = util.select().position(8, 6, 5).add(util.select().position(8, 6, 7));
        CableGripScenes.attachBlocks(scene, carriage, cargo, pivot, cable.add(0, -sag, 0));
        sag = sag(line, carriage, pivot, deflection, CableStrength.IRON, 24, 20);
        scene.overlay().showText(65)
            .attachKeyFrame()
            .text("Heavier loads need more clearance below the lift")
            .pointAt(cable.add(0, -sag - attachment.y - 2, 0))
            .placeNearTarget();
        scene.idle(70);

        scene.overlay().showText(75)
            .attachKeyFrame()
            .colored(PonderPalette.RED)
            .text("Overloading a single span can snap the entire loop")
            .pointAt(cable.add(0, -sag, 0))
            .placeNearTarget();
        scene.idle(12);
        Selection anvils = util.select().fromTo(7, 6, 5, 7, 6, 7);
        CableGripScenes.attachBlocks(scene, carriage, anvils, pivot, cable.add(0, -sag, 0));
        sag = sag(line, carriage, pivot, deflection, CableStrength.IRON, 110, 10);
        Vec3 snap = cable.add(0, -sag, 0);
        scene.effects().emitParticles(snap, scene.effects().simpleParticleEmitter(
            new ItemParticleOption(ParticleTypes.ITEM, CLLItems.IRON_CABLE.asStack()), new Vec3(0, .08, 0)), 12, 2);
        line.disconnect();
        double clearance = cable.y - attachment.y - 3;
        scene.world().moveSection(carriage, new Vec3(0, sag - clearance, 0), 9);
        scene.idle(52);

        scene.overlay().showText(75)
            .attachKeyFrame()
            .text("Rebuild the loop with Reinforced Cable to support heavier carriages")
            .pointAt(util.vector().topOf(first))
            .placeNearTarget();
        scene.idle(12);
        line.select(first, CLLItems.REINFORCED_CABLE.asStack());
        scene.idle(22);
        line.select(second, CLLItems.REINFORCED_CABLE.asStack());
        line.connect();
        scene.idle(36);

        scene.overlay().showText(75)
            .attachKeyFrame()
            .text("Lift the hook back to the cable and it will latch automatically")
            .pointAt(cable)
            .placeNearTarget();
        scene.idle(8);
        scene.world().moveSection(carriage, new Vec3(0, clearance, 0), 35);
        scene.idle(35);
        scene.effects().indicateSuccess(BlockPos.containing(cable));
        sag(line, carriage, pivot, new CableLoadDeflection(), CableStrength.REINFORCED, 110, 25);
        scene.idle(25);
        scene.markAsFinished();
    }

    private static double sag(LiftLineScene line, ElementLink<WorldSectionElement> carriage, Vec3 pivot, CableLoadDeflection deflection, CableStrength strength, double mass, int ticks) {
        CableRoute.Span span = CableRoute.spans(line.first(), line.second(), List.of(), CableWheelBlockEntity.CABLE_RADIUS).right().getFirst();
        List<Vector3d> points = new ArrayList<>();
        for (int i = 0; i <= 16; i++)
            points.add(new Vector3d(span.start()).lerp(span.end(), i / 16.0));

        Vector3d center = points.get(8);
        List<CableLoadDeflection.Load> loads = List.of(new CableLoadDeflection.Load(center, mass));
        double drop = 0;
        for (int tick = 0; tick < ticks; tick++) {
            List<Vector3d> frame = deflection.apply(points, loads, strength);
            Vector3d hook = frame.get(8);
            drop = center.y - hook.y;
            Vec3 offset = new Vec3(hook.x, hook.y, hook.z).subtract(pivot);
            line.scene().world().modifyBlockEntity(line.first(), CableWheelBlockEntity.class, wheel -> wheel.setVirtualRightPoints(frame));
            line.scene().addInstruction(s -> s.resolve(carriage).setAnimatedOffset(offset, false));
            line.scene().idle(1);
        }
        return drop;
    }
}

