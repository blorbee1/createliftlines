package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.registry.CLLPartialModels;
import com.blorbee.liftlines.content.cable.CableStrength;
import net.minecraft.world.level.Level;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;
import org.joml.Vector3d;

import java.util.List;

@OnlyIn(Dist.CLIENT)
public class CableWheelRenderer extends KineticBlockEntityRenderer<CableWheelBlockEntity> {
    public CableWheelRenderer(BlockEntityRendererProvider.Context context) { super(context); }

    @Override
    protected void renderSafe(CableWheelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {
        if (!be.isVirtual())
            return;

        renderWheel(be, partialTicks, pose, buffer, light);
        renderCable(be, partialTicks, pose, buffer);
    }

    public static void renderWheel(CableWheelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffer, int light) {
        SuperByteBuffer model = CachedBuffers.block(KINETIC_BLOCK, be.getBlockState());
        if (!be.isLinked()) {
            renderRotatingBuffer(be, model, pose, buffer.getBuffer(RenderType.cutoutMipped()), light);
            return;
        }

        double partialTravel = be.isCableBlocked() ? 0 : partialTicks * be.getSpeed() * Math.PI / 600 * be.getCableRadius();
        float angle = (float) (((be.getCableTravel() + partialTravel) / be.getCableRadius()) % (Math.PI * 2));
        kineticRotationTransform(model, be, Direction.Axis.Y, angle, light).renderInto(pose, buffer.getBuffer(RenderType.cutoutMipped()));
    }

    public static void renderCable(CableWheelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffer) {
        BlockState state = be.getBlockState();
        if (!be.ownsCable() || be.getLinkedPos() == null || be.getLevel() == null)
            return;

        List<Vector3d> left = be.getInterpolatedLeftPoints(partialTicks);
        List<Vector3d> right = be.getInterpolatedRightPoints(partialTicks);
        if (left.size() < 2 || right.size() < 2)
            return;

        double phase = be.getCablePhase() + (be.isCableBlocked() ? 0 : partialTicks * be.getSpeed() * Math.PI / 600 * be.getCableRadius());
        List<Vector3d> loop = be.createCablePath(left, right).points();

        renderSection(be.getLevel(), renderOrigin(be), state, be.getCableStrength(), pose, buffer, loop, phase);
    }

    public static void renderSection(Level level, Vec3 owner, BlockState state, CableStrength strength, PoseStack pose, MultiBufferSource buffer, List<Vector3d> loop, double phase) {
        VertexConsumer vertices = buffer.getBuffer(RenderType.cutout());
        PartialModel knotModel = switch (strength) {
            case IRON -> CLLPartialModels.CABLE_KNOT;
            case REINFORCED -> CLLPartialModels.REINFORCED_KNOT;
            case FLEXIBLE -> CLLPartialModels.FLEXIBLE_KNOT;
        };

        SuperByteBuffer knot = CachedBuffers.partialFacing(knotModel, state, Direction.NORTH);
        TextureAtlasSprite sprite = knotModel.get().getParticleIcon(ModelData.EMPTY);
        renderTexturedLoop(level, owner, pose, vertices, loop, phase, sprite);
        renderMovingKnots(level, owner, pose, vertices, knot, loop, phase);
    }

    @Override
    public boolean shouldRender(CableWheelBlockEntity be, Vec3 camera) {
        AABB box = be.getRenderBoundingBox();
        double x = Math.clamp(camera.x, box.minX, box.maxX);
        double y = Math.clamp(camera.y, box.minY, box.maxY);
        double z = Math.clamp(camera.z, box.minZ, box.maxZ);
        return camera.distanceToSqr(x, y, z) < (double) getViewDistance() * getViewDistance();
    }

    private static Vec3 renderOrigin(CableWheelBlockEntity be) {
        Vec3 origin = Vec3.atLowerCornerOf(be.getBlockPos());
        return be.isVirtual() ? origin : SimulatedHelper.toGlobalWorldPosition(be, origin);
    }

    private static void renderMovingKnots(Level level, Vec3 owner, PoseStack pose, VertexConsumer vertices, SuperByteBuffer knot, List<Vector3d> points, double phase) {
        if (points.size() < 2)
            return;

        double total = 0;
        for (int i = 1; i < points.size(); i++)
            total += points.get(i).distance(points.get(i - 1));

        if (total < 0.001)
            return;

        double spacing = 1.0;
        double next = ((phase % spacing) + spacing) % spacing;
        double traversed = 0;

        for (int i = 1; i < points.size(); i++) {
            Vector3d a = points.get(i - 1), b = points.get(i);
            double length = a.distance(b);
            if (length < 0.001)
                continue;

            Vector3d direction = new Vector3d(b).sub(a).div(length);
            Quaternionf rotation = new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z);

            while (next < traversed + length) {
                Vector3d pos = new Vector3d(a).fma(next - traversed, direction);
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(pos.x, pos.y, pos.z));
                pose.pushPose();
                pose.translate(pos.x - owner.x, pos.y - owner.y, pos.z - owner.z);
                pose.mulPose(rotation);
                pose.translate(-0.5, -0.5, -0.5);
                knot.light(light).renderInto(pose, vertices);
                pose.popPose();
                next += spacing;
            }
            traversed += length;
        }
    }

    private static void renderTexturedLoop(Level level, Vec3 owner, PoseStack pose, VertexConsumer vertices, List<Vector3d> points, double phase, TextureAtlasSprite sprite) {
        double distance = 0;

        for (int i = 1; i < points.size(); i++) {
            Vector3d start = points.get(i - 1);
            Vector3d delta = new Vector3d(points.get(i)).sub(start);
            double length = delta.length();
            if (length < 0.0001)
                continue;

            Vector3d direction = delta.div(length);
            double local = 0;

            while (local < length - 0.00001) {
                double texturePosition = distance + local - phase;
                double v0 = texturePosition - Math.floor(texturePosition);
                if (1 - v0 < 0.00001)
                    v0 = 0;

                double step = Math.min(length - local, 1 - v0);
                Vector3d from = new Vector3d(start).fma(local, direction).sub(owner.x, owner.y, owner.z);
                Vector3d to = new Vector3d(start).fma(local + step, direction).sub(owner.x, owner.y, owner.z);
                Vector3d across = new Vector3d(direction.z, 0, -direction.x);

                if (across.lengthSquared() < 0.0001)
                    across.set(1, 0, 0);
                across.normalize().mul(3.0 / 32.0);

                Vector3d up = new Vector3d(direction).cross(across).normalize().mul(3.0 / 32.0);
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(start.x + direction.x * local, start.y + direction.y * local, start.z + direction.z * local));

                float vStart = sprite.getV((float) v0);
                float vEnd = sprite.getV((float) Math.min(1, v0 + step));

                cableFace(pose, vertices, from, to, across, up, sprite.getU(0), sprite.getU(3f / 16), vStart, vEnd, light);
                cableFace(pose, vertices, from, to, up, new Vector3d(across).negate(), sprite.getU(3f / 16), sprite.getU(6f / 16), vStart, vEnd, light);
                cableFace(pose, vertices, from, to, new Vector3d(across).negate(), new Vector3d(up).negate(), sprite.getU(6f / 16), sprite.getU(9f / 16), vStart, vEnd, light);
                cableFace(pose, vertices, from, to, new Vector3d(up).negate(), across, sprite.getU(9f / 16), sprite.getU(12f / 16), vStart, vEnd, light);

                local += step;
            }
            distance += length;
        }
    }

    private static void cableFace(PoseStack pose, VertexConsumer vertices, Vector3d from, Vector3d to, Vector3d normal, Vector3d edge, float u0, float u1, float v0, float v1, int light) {
        Vector3d a = new Vector3d(from).add(normal).sub(edge);
        Vector3d b = new Vector3d(from).add(normal).add(edge);
        Vector3d c = new Vector3d(to).add(normal).add(edge);
        Vector3d d = new Vector3d(to).add(normal).sub(edge);
        Vector3d unit = new Vector3d(normal).normalize();
        cableVertex(pose, vertices, a, u0, v0, unit, light);
        cableVertex(pose, vertices, b, u1, v0, unit, light);
        cableVertex(pose, vertices, c, u1, v1, unit, light);
        cableVertex(pose, vertices, d, u0, v1, unit, light);
        unit.negate();
        cableVertex(pose, vertices, d, u0, v1, unit, light);
        cableVertex(pose, vertices, c, u1, v1, unit, light);
        cableVertex(pose, vertices, b, u1, v0, unit, light);
        cableVertex(pose, vertices, a, u0, v0, unit, light);
    }

    private static void cableVertex(PoseStack pose, VertexConsumer vertices, Vector3d point, float u, float v, Vector3d normal, int light) {
        Matrix4f matrix = pose.last().pose();
        vertices.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z)
            .setColor(255, 255, 255, 255).setUv(u, v).setLight(light)
            .setNormal(pose.last(), (float) normal.x, (float) normal.y, (float) normal.z);
    }
}









