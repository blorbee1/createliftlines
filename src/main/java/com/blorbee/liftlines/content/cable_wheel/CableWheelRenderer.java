package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.registry.CLLPartialModels;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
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

import java.util.ArrayList;
import java.util.List;

@OnlyIn(Dist.CLIENT)
public class CableWheelRenderer extends KineticBlockEntityRenderer<CableWheelBlockEntity> {
    public CableWheelRenderer(BlockEntityRendererProvider.Context context) { super(context); }

    @Override
    protected void renderSafe(CableWheelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffer, int light, int overlay) {

    }

    public static void renderWheel(CableWheelBlockEntity be, PoseStack pose, MultiBufferSource buffer, int light) {
        renderRotatingBuffer(be, CachedBuffers.block(KINETIC_BLOCK, be.getBlockState()), pose, buffer.getBuffer(RenderType.cutoutMipped()), light);
    }

    public static void renderCable(CableWheelBlockEntity be, float partialTicks, PoseStack pose, MultiBufferSource buffer) {
        BlockState state = be.getBlockState();
        if (!be.ownsCable() || be.getLinkedPos() == null || be.getLevel() == null)
            return;

        List<Vector3d> left = be.getInterpolatedLeftPoints(partialTicks);
        List<Vector3d> right = be.getInterpolatedRightPoints(partialTicks);
        if (left.size() < 2 || right.size() < 2)
            return;

        VertexConsumer vertices = buffer.getBuffer(RenderType.cutout());
        SuperByteBuffer knot = CachedBuffers.partialFacing(CLLPartialModels.CABLE_KNOT, state, Direction.NORTH);
        double phase = be.getCablePhase() + partialTicks * be.getSpeed() * Math.PI / 600 * CableWheelBlockEntity.CABLE_RADIUS;

        BlockPos a = be.getBlockPos();
        BlockPos b = be.getLinkedPos();
        Vector3d forward = new Vector3d(b.getX() - a.getX(), 0, b.getZ() - a.getZ()).normalize();
        Vector3d side = new Vector3d(-forward.z, 0, forward.x);

        List<Vector3d> startArc = arc(a, side, forward, -1);
        List<Vector3d> endArc = arc(b, side, forward, 1);
        List<Vector3d> loop = new ArrayList<>();

        loop.add(startArc.get(0));
        loop.addAll(left);
        loop.addAll(endArc);

        for (int i = right.size() - 1; i >= 0; i--)
            loop.add(right.get(i));
        for (int i = startArc.size() - 1; i >= 0; i--)
            loop.add(startArc.get(i));

        renderTexturedLoop(be, pose, vertices, loop, phase);
        renderMovingKnots(be, pose, vertices, knot, loop, phase);
    }

    @Override
    public boolean shouldRender(CableWheelBlockEntity be, Vec3 camera) {
        AABB box = be.getRenderBoundingBox();
        double x = Math.clamp(camera.x, box.minX, box.maxX);
        double y = Math.clamp(camera.y, box.minY, box.maxY);
        double z = Math.clamp(camera.z, box.minZ, box.maxZ);
        return camera.distanceToSqr(x, y, z) < (double) getViewDistance() * getViewDistance();
    }
    private static List<Vector3d> arc(BlockPos wheel, Vector3d side, Vector3d forward, int outward) {
        List<Vector3d> result = new ArrayList<>();
        Vector3d center = new Vector3d(wheel.getX() + 0.5, wheel.getY() + 0.5, wheel.getZ() + 0.5);
        for (int i = 0; i <= 16; i++) {
            double angle = Math.PI * i / 16;
            result.add(new Vector3d(center).fma(CableWheelBlockEntity.CABLE_RADIUS * Math.cos(angle), side)
                .fma(outward * CableWheelBlockEntity.CABLE_RADIUS * Math.sin(angle), forward));
        }
        return result;
    }

    private static void renderMovingKnots(CableWheelBlockEntity be, PoseStack pose, VertexConsumer vertices, SuperByteBuffer knot, List<Vector3d> points, double phase) {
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
        BlockPos owner = be.getBlockPos();

        for (int i = 1; i < points.size(); i++) {
            Vector3d a = points.get(i - 1), b = points.get(i);
            double length = a.distance(b);
            if (length < 0.001)
                continue;

            Vector3d direction = new Vector3d(b).sub(a).div(length);
            Quaternionf rotation = new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z);

            while (next < traversed + length) {
                Vector3d pos = new Vector3d(a).fma(next - traversed, direction);
                int light = LevelRenderer.getLightColor(be.getLevel(), BlockPos.containing(pos.x, pos.y, pos.z));
                pose.pushPose();
                pose.translate(pos.x - owner.getX(), pos.y - owner.getY(), pos.z - owner.getZ());
                pose.mulPose(rotation);
                pose.translate(-0.5, -0.5, -0.5);
                knot.light(light).renderInto(pose, vertices);
                pose.popPose();
                next += spacing;
            }
            traversed += length;
        }
    }

    private static void renderTexturedLoop(CableWheelBlockEntity be, PoseStack pose, VertexConsumer vertices, List<Vector3d> points, double phase) {
        TextureAtlasSprite sprite = CLLPartialModels.CABLE_SCROLL.getOriginal();
        BlockPos owner = be.getBlockPos();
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
                Vector3d from = new Vector3d(start).fma(local, direction).sub(owner.getX(), owner.getY(), owner.getZ());
                Vector3d to = new Vector3d(start).fma(local + step, direction).sub(owner.getX(), owner.getY(), owner.getZ());
                Vector3d across = new Vector3d(direction.z, 0, -direction.x);

                if (across.lengthSquared() < 0.0001)
                    across.set(1, 0, 0);
                across.normalize().mul(3.0 / 32.0);

                Vector3d up = new Vector3d(direction).cross(across).normalize().mul(3.0 / 32.0);
                int light = LevelRenderer.getLightColor(be.getLevel(), BlockPos.containing(start.x + direction.x * local, start.y + direction.y * local, start.z + direction.z * local));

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









