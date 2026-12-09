package com.blorbee.liftlines.content.cable_grip;

import com.blorbee.liftlines.content.cable.CablePath;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.List;

public class CableGripItem extends BlockItem {
    private static final double REACH = 6;
    private static final double HIT_RADIUS = 0.35;

    public CableGripItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide)
            return InteractionResultHolder.success(stack);
        return placeOnCable((ServerLevel) level, player, stack) ? InteractionResultHolder.consume(stack) : InteractionResultHolder.fail(stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null)
            return InteractionResult.PASS;
        if (context.getLevel().isClientSide)
            return InteractionResult.SUCCESS;
        return placeOnCable((ServerLevel) context.getLevel(), player, context.getItemInHand()) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    private boolean placeOnCable(ServerLevel level, Player player, ItemStack stack) {
        if (!player.mayBuild())
            return false;

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vector3d origin = new Vector3d(eye.x, eye.y, eye.z);
        Vector3d direction = new Vector3d(look.x, look.y, look.z);

        CableWheelBlockEntity selected = null;
        CablePath selectedPath = null;
        Vector3d hit = null;

        BlockHitResult obstruction = level.clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double bestRayDistance = obstruction.getType() == HitResult.Type.MISS ? REACH + 1 : eye.distanceTo(obstruction.getLocation()) + 0.01;
        for (CableWheelBlockEntity wheel : CableWheelBlockEntity.loadedCableOwners(level)) {
            if (!wheel.hasActiveSpans() || wheel.getLinkedPos() == null || wheel.getCableId() == null)
                continue;

            CablePath path = wheel.getCablePath();
            List<Vector3d> points = path.points();
            for (int i = 1; i < points.size(); i++) {
                Vector3d a = points.get(i - 1);
                Vector3d segment = new Vector3d(points.get(i)).sub(a);
                double lengthSquared = segment.lengthSquared();
                if (lengthSquared < 1e-10)
                    continue;

                Vector3d offset = new Vector3d(a).sub(origin);
                double alongSegment = segment.dot(direction);
                double denominator = lengthSquared - alongSegment * alongSegment;
                double fraction = denominator < 1e-10 ? 0 : Math.clamp((alongSegment * offset.dot(direction) - offset.dot(segment)) / denominator, 0, 1);

                Vector3d point = new Vector3d(a).fma(fraction, segment);
                double rayDistance = new Vector3d(point).sub(origin).dot(direction);
                if (rayDistance < 0 || rayDistance > REACH || rayDistance >= bestRayDistance)
                    continue;
                if (new Vector3d(origin).fma(rayDistance, direction).distanceSquared(point) > HIT_RADIUS * HIT_RADIUS)
                    continue;

                selected = wheel;
                selectedPath = path;
                hit = point;
                bestRayDistance = rayDistance;
            }
        }

        if (selected == null) {
            player.displayClientMessage(Component.translatable("liftlines.grip.place_on_cable"), true);
            return false;
        }

        double cableDistance = selectedPath.closestDistance(hit);
        if (selected.hasGripNear(selectedPath, cableDistance, null)) {
            player.displayClientMessage(Component.translatable("liftlines.grip.occupied"), true);
            return false;
        }

        Vector3d blockOrigin = new Vector3d(hit).sub(CableGripBlockEntity.CABLE_ATTACHMENT);
        BlockPos pos = BlockPos.containing(blockOrigin.x, blockOrigin.y, blockOrigin.z);
        if (!level.isLoaded(pos) || !level.getBlockState(pos).canBeReplaced()) {
            player.displayClientMessage(Component.translatable("liftlines.grip.no_room"), true);
            return false;
        }

        if (!level.setBlock(pos, getBlock().defaultBlockState(), 3))
            return false;
        if (!(level.getBlockEntity(pos) instanceof CableGripBlockEntity grip)) {
            level.removeBlock(pos, false);
            return false;
        }

        grip.attach(selected.getBlockPos(), selected.getCableId(), cableDistance);
        var subLevel = SubLevelAssemblyHelper.assembleBlocks(level, pos, List.of(pos), BoundingBox3i.from(List.of(pos)));
        SubLevelPhysicsSystem physics = SubLevelPhysicsSystem.get(level);
        if (subLevel != null) {
            BlockPos movedGrip = subLevel.getPlot().getCenterBlock();
            if (level.getBlockEntity(movedGrip) instanceof CableGripBlockEntity activeGrip)
                selected.reportGripLoad(activeGrip, subLevel.getUniqueId(), selectedPath.position(cableDistance), subLevel.getMassTracker().getMass(), false);
        }

        if (subLevel != null && physics != null) {
            Vector3d target = selectedPath.position(cableDistance);
            Vector3d tangent = selectedPath.position(cableDistance + 0.05).sub(selectedPath.position(cableDistance - 0.05));
            if (tangent.x * tangent.x + tangent.z * tangent.z > 1e-8) {
                double travelDirection = Math.signum(selected.getTheoreticalSpeed());
                if (travelDirection == 0)
                    travelDirection = 1;
                double yaw = Math.atan2(tangent.x * travelDirection, tangent.z * travelDirection);
                subLevel.logicalPose().orientation().identity().rotateY(yaw);
            }

            Vec3 current = subLevel.logicalPose().transformPosition(new Vec3(
                subLevel.getPlot().getCenterBlock().getX() + CableGripBlockEntity.CABLE_ATTACHMENT.x,
                subLevel.getPlot().getCenterBlock().getY() + CableGripBlockEntity.CABLE_ATTACHMENT.y,
                subLevel.getPlot().getCenterBlock().getZ() + CableGripBlockEntity.CABLE_ATTACHMENT.z));

            Vector3d location = new Vector3d(subLevel.logicalPose().position()).add(target.x - current.x, target.y - current.y, target.z - current.z);
            subLevel.logicalPose().position().set(location);
            physics.getPipeline().teleport(subLevel, location, subLevel.logicalPose().orientation());
            subLevel.updateLastPose();

            if (tangent.lengthSquared() > 1e-8) {
                tangent.normalize().mul(selected.getSpeed() * Math.PI / 600 * CableWheelBlockEntity.CABLE_RADIUS * 20);
                physics.getPipeline().addLinearAndAngularVelocity(subLevel, tangent, new Vector3d());
            }
        }

        if (!player.getAbilities().instabuild)
            stack.shrink(1);

        return true;
    }
}
