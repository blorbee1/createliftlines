package com.blorbee.liftlines.content.cable.client;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.registry.CLLBlockEntityTypes;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlockEntity;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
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
        if (selection == null)
            return;

        CableWheelBlockEntity firstWheel = SimulatedHelper.findBlockEntity(level, selection.firstSubLevelId(), selection.first(), CableWheelBlockEntity.class);
        if (firstWheel == null) {
            if (selection.firstSubLevelId() != null || level.isLoaded(selection.first()))
                return;

            Block block = selection.large() ? CLLBlocks.LARGE_CABLE_WHEEL.get() : CLLBlocks.CABLE_WHEEL.get();
            firstWheel = new CableWheelBlockEntity(CLLBlockEntityTypes.CABLE_WHEEL.get(), selection.first(), block.defaultBlockState());
            firstWheel.setLevel(level);
            firstWheel.setSpeed(selection.speed());
        }

        BlockPos hovered = null;
        if (minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            hovered = hit.getBlockPos();
            if (level.getBlockState(hovered).getBlock() instanceof CableWheelPartBlock)
                hovered = CableWheelPartBlock.getWheelPos(hovered, level.getBlockState(hovered));
        }

        boolean candidateSheave = hovered != null && level.getBlockState(hovered).getBlock() instanceof TowerSheaveBlock;
        boolean candidateWheel = hovered != null && CableWheel.canConnect(level, hovered) && !hovered.equals(selection.first());

        List<BlockPos> chosen = new ArrayList<>(selection.sheaves());
        List<CableRoute.Pair> selectedRoute = CableRoute.validateDetailed(level, selection.first(), chosen, null,
            cable.getStrength(), firstWheel.getCableRadius(), selection.preview()).pairs();

        boolean alreadySelected = candidateSheave && selectedRoute != null && isSelected(selectedRoute, hovered);
        if (candidateSheave && !alreadySelected)
            chosen.add(hovered);

        BlockPos endpoint = candidateWheel ? hovered : null;
        SubLevel hoveredSubLevel = hovered == null ? null : Sable.HELPER.getContaining(level, hovered);
        CableWheelBlockEntity secondWheel = !candidateWheel ? null : SimulatedHelper.findBlockEntity(level,
            hoveredSubLevel == null ? null : hoveredSubLevel.getUniqueId(), hovered, CableWheelBlockEntity.class);
        CableRoute.Validation validation = CableRoute.validateDetailed(level, selection.first(), chosen, endpoint,
            cable.getStrength(), firstWheel.getCableRadius(), selection.preview());
        List<CableRoute.Pair> route = validation.pairs();

        String error = validation.failure() == null ? "liftlines.cable.invalid_route" : validation.failure().key;
        boolean valid = validation.valid();

        if (candidateWheel) {
            if (secondWheel == null || firstWheel.isLinked() || secondWheel.isLinked()) {
                valid = false;
                error = "liftlines.cable.error.wheel_in_use";
            } else if (firstWheel.getBlockState().getBlock() != secondWheel.getBlockState().getBlock()) {
                valid = false;
                error = "liftlines.cable.error.wheel_mismatch";
            } else if (firstWheel.getSpeed() != 0 && secondWheel.getSpeed() != 0 && firstWheel.getSpeed() != secondWheel.getSpeed()) {
                valid = false;
                error = "liftlines.cable.error.speed_conflict";
            }

            if (route != null && route.isEmpty()) {
                Vector3d firstCenter = CableRoute.worldPosition(firstWheel, CableRoute.wheelCenter(selection.first()));
                Vector3d secondCenter = secondWheel == null ? firstCenter : CableRoute.worldPosition(secondWheel, CableRoute.wheelCenter(hovered));
                double horizontal = Math.hypot(secondCenter.x - firstCenter.x, secondCenter.z - firstCenter.z);
                if (horizontal < firstWheel.getCableRadius() * 2 + CableWheelBlockEntity.GUIDE_LENGTH * 2) {
                    valid = false;
                    error = "liftlines.cable.error.wheels_too_close";
                }
            }
        }

        if (valid && candidateWheel && !minecraft.player.getAbilities().instabuild) {
            int cost = CableRoute.cableCost(level, firstWheel, secondWheel, route);
            boolean enough = ChainConveyorBlockEntity.getChainsFromInventory(minecraft.player, stack, cost, true);
            BlueprintOverlayRenderer.displayChainRequirements(stack.getItem(), cost, enough);
            if (!enough) {
                valid = false;
                error = "liftlines.cable.error.not_enough_cable";
            }
        }

        if (!valid) {
            route = selectedRoute;
            if (route == null) route = List.of();
            if ((candidateSheave || candidateWheel) && level.getGameTime() % 12 == 0)
                minecraft.player.displayClientMessage(CableRoute.errorMessage(error, cable.getStrength()).copy().withStyle(ChatFormatting.RED), true);
        }

        if (valid && (candidateSheave || candidateWheel) && level.getGameTime() % 12 == 0)
            minecraft.player.displayClientMessage(Component.translatable("liftlines.cable.valid_connection").withStyle(ChatFormatting.GREEN), true);

        int color = valid ? VALID : INVALID;
        lineIndex = 0;
        drawRing(firstWheel, color);

        if (candidateWheel)
            if (secondWheel != null) drawRing(secondWheel, color);

        for (CableRoute.Pair pair : route) {
            for (boolean left : new boolean[] {true, false}) {
                List<BlockPos> row = pair.row(left);
                AABB box = new AABB(row.getFirst()).minmax(new AABB(row.getLast()));
                TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, pair.subLevelId(), row.getFirst(), TowerSheaveBlockEntity.class);
                if (sheave != null && pair.subLevelId() != null)
                    drawTransformedBox(sheave, box, color);
                else
                    Outliner.getInstance().showAABB("liftlines_sheave_" + row.getFirst().asLong(), box).lineWidth(1 / 16f).colored(color);
            }
        }

        if (candidateSheave && !valid) {
            TowerSheaveBlockEntity sheave = SimulatedHelper.findBlockEntity(level, hoveredSubLevel == null ? null : hoveredSubLevel.getUniqueId(), hovered, TowerSheaveBlockEntity.class);
            if (sheave != null && hoveredSubLevel != null)
                drawTransformedBox(sheave, new AABB(hovered), INVALID);
            else
                Outliner.getInstance().showAABB("liftlines_sheave_invalid", new AABB(hovered)).lineWidth(1 / 16f).colored(INVALID);
        }

        if (endpoint != null && valid && secondWheel != null) {
            CableRoute.Spans spans = CableRoute.worldSpans(level, firstWheel, secondWheel, route, firstWheel.getCableRadius());
            List<Vector3d> left = flatten(spans.left());
            List<Vector3d> right = flatten(spans.right());

            draw(level, minecraft, CablePath.createWorld(level, firstWheel, secondWheel, route, left, right, firstWheel.getCableRadius()).points(), color);
        } else if (!route.isEmpty()) {
            CableRoute.Spans spans;
            if (SimulatedHelper.getContainingSubLevel(firstWheel) == null && route.stream().allMatch(pair -> pair.subLevelId() == null)) {
                Vector3d last = route.getLast().center();
                Vector3d before = route.size() == 1 ? CableRoute.wheelCenter(selection.first()) : route.get(route.size() - 2).center();
                Vector3d forward = new Vector3d(last).sub(before);
                forward.y = 0;
                forward.normalize();

                Vector3d end = new Vector3d(last).fma(8, forward);
                BlockPos placeholder = BlockPos.containing(end.x, end.y, end.z);
                spans = CableRoute.spans(selection.first(), placeholder, route, firstWheel.getCableRadius());
            } else {
                spans = CableRoute.worldPartialSpans(level, firstWheel, route, firstWheel.getCableRadius());
            }

            draw(level, minecraft, flatten(spans.left().subList(0, route.size())), color);
            draw(level, minecraft, flatten(spans.right().subList(0, route.size())), color);
        }

        if (!valid && hovered != null) {
            Vector3d from = route.isEmpty() ? CableRoute.worldPosition(firstWheel, CableRoute.wheelCenter(selection.first())) : CableRoute.worldPairCenter(level, route.getLast());
            BlockEntity hoveredEntity = level.getBlockEntity(hovered);
            Vector3d localTo = new Vector3d(hovered.getX() + .5, hovered.getY() + .5, hovered.getZ() + .5);
            Vector3d to = hoveredEntity == null ? localTo : CableRoute.worldPosition(hoveredEntity, localTo);
            Vector3d forward = new Vector3d(to).sub(from); forward.y = 0;

            if (forward.lengthSquared() > 1e-8) {
                forward.normalize();
                Vector3d side = new Vector3d(-forward.z, 0, forward.x).mul(firstWheel.getCableRadius());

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

    private static void drawRing(CableWheelBlockEntity wheel, int color) {
        BlockPos pos = wheel.getBlockPos();
        Vector3d center = CableRoute.wheelCenter(pos);
        for (int y = 0; y < 2; y++) {
            Vector3d previous = null;
            for (int i = 0; i <= 8; i++) {
                double angle = Math.PI * 2 * i / 8 - Math.PI / 8;
                Vector3d local = new Vector3d(center.x + Math.cos(angle) * wheel.getCableRadius(),
                    pos.getY() + .125 + y * .75, center.z + Math.sin(angle) * wheel.getCableRadius());

                Vector3d point = CableRoute.worldPosition(wheel, local);
                if (previous != null)
                    showLine(previous, point, color);
                previous = point;
            }
        }
    }

    private static void drawTransformedBox(BlockEntity support, AABB box, int color) {
        for (int axis = 0; axis < 3; axis++)
            for (int a = 0; a < 2; a++)
                for (int b = 0; b < 2; b++) {
                    double x = axis == 0 ? box.minX : a == 0 ? box.minX : box.maxX;
                    double y = axis == 1 ? box.minY : (axis == 0 ? a : b) == 0 ? box.minY : box.maxY;
                    double z = axis == 2 ? box.minZ : b == 0 ? box.minZ : box.maxZ;

                    Vector3d from = new Vector3d(x, y, z);
                    Vector3d to = new Vector3d(from);
                    if (axis == 0)
                        to.x = box.maxX;
                    else if (axis == 1)
                        to.y = box.maxY;
                    else
                        to.z = box.maxZ;

                    showLine(CableRoute.worldPosition(support, from), CableRoute.worldPosition(support, to), color);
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
