package com.blorbee.liftlines.content.tower_sheave;

import com.blorbee.liftlines.content.cable.CableRoute;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.registry.CLLPartialModels;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.renderer.SafeBlockEntityRenderer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3d;
import net.minecraft.world.level.block.state.BlockState;

public class TowerSheaveRenderer extends SafeBlockEntityRenderer<TowerSheaveBlockEntity> {
    private static final double ROLLER_RADIUS = 2.5 / 16.0;
    private static final double ROTATION_SCALE = .35;

    public TowerSheaveRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    protected void renderSafe(TowerSheaveBlockEntity sheave, float partialTicks, PoseStack pose,
                              MultiBufferSource buffers, int light, int overlay) {
        BlockState state = sheave.getBlockState();
        Direction.Axis axis = state.getValue(TowerSheaveBlock.AXIS);
        double angle = 0;
        BlockPos ownerPos = sheave.getOwner();

        CableWheelBlockEntity owner = sheave.getOwnerWheel();
        if (ownerPos != null && owner != null && owner.getLinkedPos() != null && sheave.belongsTo(owner.getCableId())) {
            Vector3d previous = CableRoute.wheelCenter(ownerPos);
            for (CableRoute.Pair pair : owner.getSheaves()) {
                Vector3d forward = pair.center().sub(previous);
                boolean left = pair.row(true).contains(sheave.getBlockPos());
                boolean right = pair.row(false).contains(sheave.getBlockPos());
                if (left || right) {
                    double partial = owner.isCableBlocked() ? 0 : partialTicks * owner.getSpeed() * Math.PI / 600 * owner.getCableRadius();
                    double component = axis == Direction.Axis.X ? forward.z : forward.x;
                    double sign = Math.signum(component) * (left ? 1 : -1);
                    angle = (owner.getCableTravel() + partial) / ROLLER_RADIUS * sign * ROTATION_SCALE;
                    break;
                }
                previous = pair.center();
            }
        }

        pose.pushPose();
        pose.translate(.5, .5, .5);
        int bearings = TowerSheaveBlock.bearings(sheave.getLevel(), sheave.getBlockPos(), axis);
        int rotation = axis == Direction.Axis.X ? 0 : -90;
        if ((bearings & 1) != 0)
            renderBearing(state, pose, buffers, light, rotation);
        if ((bearings & 2) != 0)
            renderBearing(state, pose, buffers, light, rotation + 180);

        if (axis == Direction.Axis.Z)
            pose.mulPose(Axis.YP.rotationDegrees(90));

        for (double offset : new double[] {-.25, .25}) {
            pose.pushPose();
            pose.translate(0, 0, offset);
            pose.mulPose(Axis.XP.rotation((float) (angle % (Math.PI * 2))));
            pose.translate(-.5, -.75, -.5);
            CachedBuffers.partial(CLLPartialModels.TOWER_SHEAVE, state).light(light).renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
            pose.popPose();
        }
        pose.popPose();
    }

    private void renderBearing(BlockState state, PoseStack pose, MultiBufferSource buffers, int light, int rotation) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(rotation));
        pose.translate(-.5, -.5, -.5);
        CachedBuffers.partial(CLLPartialModels.SHEAVE_BEARING, state).light(light).renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
        pose.popPose();
    }
}
