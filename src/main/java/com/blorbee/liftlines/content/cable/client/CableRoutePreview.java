package com.blorbee.liftlines.content.cable.client;

import com.blorbee.liftlines.CreateLiftLines;
import com.simibubi.create.content.equipment.blueprint.BlueprintOverlayRenderer;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import net.minecraft.ChatFormatting;
import com.blorbee.liftlines.content.cable.CableItem;
import com.blorbee.liftlines.content.cable.CablePath;
import com.blorbee.liftlines.content.cable.CableRoute;
import com.blorbee.liftlines.content.cable.CableWheel;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.createmod.catnip.outliner.Outliner;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

@EventBusSubscriber(modid = CreateLiftLines.MOD_ID, value = Dist.CLIENT)
public final class CableRoutePreview {
    private static final int VALID = 0x95CD41;
    private static final int INVALID = 0xEA5C2B;
    private static int lineIndex;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.isPaused())
            return;

        Level level = minecraft.level;
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!(stack.getItem() instanceof CableItem))
            stack = minecraft.player.getOffhandItem();
        if (!(stack.getItem() instanceof CableItem))
            return;

        CableItem cable = (CableItem) stack.getItem();
        CableItem.Selection selection = CableItem.selection(stack, level);
        if (selection == null || !level.isLoaded(selection.first()))
            return;

        BlockPos hovered = null;
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            hovered = hit.getBlockPos();
            if (level.getBlockState(hovered).getBlock() instanceof CableWheelPartBlock)
                hovered = CableWheelPartBlock.getWheelPos(hovered, level.getBlockState(hovered));
        }

        boolean candidateSheave = hovered != null && level.getBlockState(hovered).getBlock() instanceof TowerSheaveBlock;
        boolean candidateWheel = hovered != null && CableWheel.canConnect(level, hovered) && !hovered.equals(selection.first());

        List<BlockPos> chosen = new ArrayList<>(selection.sheaves());
        List<CableRoute.Pair> selectedRoute = CableRoute.validate(level, selection.first(), chosen, null, cable.getStrength());

        boolean alreadySelected = candidateSheave && selectedRoute != null && isSelected(selectedRoute, hovered);
        if (candidateSheave && !alreadySelected)
            chosen.add(hovered);

        BlockPos endpoint = candidateWheel ? hovered : null;
        CableRoute.Validation validation = CableRoute.validateDetailed(level, selection.first(), chosen, endpoint, cable.getStrength());
        List<CableRoute.Pair> route = validation.pairs();

        String error = validation.failure() == null ? "liftlines.cable.invalid_route" : validation.failure().key;
        boolean valid = validation.valid();

        if (candidateWheel) {
            if (
                !(level.getBlockEntity(selection.first()) instanceof CableWheelBlockEntity first)
                || !(level.getBlockEntity(hovered) instanceof CableWheelBlockEntity second)
                || first.isLinked() || second.isLinked()
            ) {
                valid = false;
                error = "liftlines.cable.error.wheel_in_use";
            } else if (first.getBlockState().getBlock() != second.getBlockState().getBlock()) {
                valid = false;
                error = "liftlines.cable.error.wheel_mismatch";
            } else if (first.getSpeed() != 0 && second.getSpeed() != 0 && first.getSpeed() != second.getSpeed()) {
                valid = false;
                error = "liftlines.cable.error.speed_conflict";
            }

            if (route != null && route.isEmpty()) {
                double horizontal = Math.hypot(hovered.getX() - selection.first().getX(), hovered.getZ() - selection.first().getZ());
                if (horizontal < CableRoute.radius(level, selection.first()) * 2 + CableWheelBlockEntity.GUIDE_LENGTH * 2) {
                    valid = false;
                    error = "liftlines.cable.error.wheels_too_close";
                }
            }
        }

        if (valid && candidateWheel && !minecraft.player.getAbilities().instabuild) {
            int cost = CableRoute.cableCost(selection.first(), endpoint, route, CableRoute.radius(level, selection.first()));
            boolean enough = ChainConveyorBlockEntity.getChainsFromInventory(minecraft.player, stack, cost, true);
            BlueprintOverlayRenderer.displayChainRequirements(stack.getItem(), cost, enough);
            if (!enough) {
                valid = false;
                error = "liftlines.cable.error.not_enough_cable";
            }
        }

        if (!valid) {
            route = CableRoute.validate(level, selection.first(), selection.sheaves(), null, cable.getStrength());
            if (route == null) route = List.of();
            if ((candidateSheave || candidateWheel) && level.getGameTime() % 12 == 0)
                minecraft.player.displayClientMessage(CableRoute.errorMessage(error, cable.getStrength()).copy().withStyle(ChatFormatting.RED), true);
        }

        if (valid && (candidateSheave || candidateWheel) && level.getGameTime() % 12 == 0)
            minecraft.player.displayClientMessage(Component.translatable("liftlines.cable.valid_connection").withStyle(ChatFormatting.GREEN), true);

        int color = valid ? VALID : INVALID;
        lineIndex = 0;
        drawRing(level, minecraft, selection.first(), color);

        if (candidateWheel)
            drawRing(level, minecraft, hovered, color);

        for (CableRoute.Pair pair : route) {
            for (boolean left : new boolean[] {true, false}) {
                List<BlockPos> row = pair.row(left);
                AABB box = new AABB(row.getFirst()).minmax(new AABB(row.getLast()));
                Outliner.getInstance().showAABB("liftlines_sheave_" + row.getFirst().asLong(), box).lineWidth(1 / 16f).colored(color);
            }
        }

        if (candidateSheave && !valid)
            Outliner.getInstance().showAABB("liftlines_sheave_invalid", new AABB(hovered)).lineWidth(1 / 16f).colored(INVALID);

        if (endpoint != null && valid) {
            CableRoute.Spans spans = CableRoute.spans(selection.first(), endpoint, route, CableRoute.radius(level, selection.first()));
            List<Vector3d> left = flatten(spans.left());
            List<Vector3d> right = flatten(spans.right());

            draw(level, minecraft, CablePath.create(selection.first(), endpoint, route, left, right, CableRoute.radius(level, selection.first())).points(), color);
        } else if (!route.isEmpty()) {
            Vector3d last = route.getLast().center();
            Vector3d before = route.size() == 1 ? CableRoute.wheelCenter(selection.first()) : route.get(route.size() - 2).center();
            Vector3d forward = new Vector3d(last).sub(before); forward.y = 0; forward.normalize();
            Vector3d end = new Vector3d(last).fma(8, forward);
            BlockPos placeholder = BlockPos.containing(end.x, end.y, end.z);

            CableRoute.Spans spans = CableRoute.spans(selection.first(), placeholder, route, CableRoute.radius(level, selection.first()));
            draw(level, minecraft, flatten(spans.left().subList(0, route.size())), color);
            draw(level, minecraft, flatten(spans.right().subList(0, route.size())), color);
        }

        if (!valid && hovered != null) {
            Vector3d from = route.isEmpty() ? CableRoute.wheelCenter(selection.first()) : route.getLast().center();
            Vector3d to = new Vector3d(hovered.getX() + .5, hovered.getY() + .5, hovered.getZ() + .5);
            Vector3d forward = new Vector3d(to).sub(from); forward.y = 0;

            if (forward.lengthSquared() > 1e-8) {
                forward.normalize();
                Vector3d side = new Vector3d(-forward.z, 0, forward.x).mul(CableRoute.radius(level, selection.first()));

                draw(level, minecraft, List.of(new Vector3d(from).add(side), new Vector3d(to).add(side)), INVALID);
                draw(level, minecraft, List.of(new Vector3d(from).sub(side), new Vector3d(to).sub(side)), INVALID);
            }
        }
    }

    private static boolean isSelected(List<CableRoute.Pair> route, BlockPos pos) {
        for (CableRoute.Pair pair : route)
            if (pair.contains(pos))
                return true;
        return false;
    }

    private static void drawRing(Level level, Minecraft minecraft, BlockPos pos, int color) {
        Vector3d center = CableRoute.wheelCenter(pos);
        for (int y = 0; y < 2; y++) {
            Vector3d previous = null;
            for (int i = 0; i <= 8; i++) {
                double angle = Math.PI * 2 * i / 8 - Math.PI / 8;
                Vector3d point = new Vector3d(center.x + Math.cos(angle) * CableRoute.radius(level, pos),
                    pos.getY() + .125 + y * .75, center.z + Math.sin(angle) * CableRoute.radius(level, pos));

                if (previous != null)
                    showLine(previous, point, color);
                previous = point;
            }
        }
    }

    private static List<Vector3d> flatten(List<CableRoute.Span> spans) {
        List<Vector3d> points = new ArrayList<>();
        for (CableRoute.Span span : spans) {
            points.add(span.start());
            points.add(span.end());
        }
        return points;
    }

    private static void draw(Level level, Minecraft minecraft, List<Vector3d> points, int color) {
        for (int i = 1; i < points.size(); i++)
            showLine(points.get(i - 1), points.get(i), color);
    }

    private static void showLine(Vector3d from, Vector3d to, int color) {
        Outliner.getInstance().showLine("liftlines_route_" + lineIndex++,
            new Vec3(from.x, from.y, from.z), new Vec3(to.x, to.y, to.z))
            .lineWidth(1 / 16f).colored(color);
    }
}
