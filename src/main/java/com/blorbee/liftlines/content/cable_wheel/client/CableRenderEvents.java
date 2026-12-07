package com.blorbee.liftlines.content.cable_wheel.client;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.content.cable_wheel.CableWheelRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = CreateLiftLines.MOD_ID, value = Dist.CLIENT)
public final class CableRenderEvents {
    private static final Set<CableWheelBlockEntity> WHEELS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final double RENDER_DISTANCE_SQUARED = 64 * 64;

    public static void track(CableWheelBlockEntity wheel) {
        WHEELS.add(wheel);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES)
            return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null)
            return;

        WHEELS.removeIf(wheel -> wheel.isRemoved() || wheel.getLevel() != minecraft.level);

        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);

        for (CableWheelBlockEntity wheel : WHEELS) {
            AABB wheelBounds = wheel.getWheelRenderBoundingBox();
            AABB cableBounds = wheel.getRenderBoundingBox();

            boolean drawWheel = isNearby(wheelBounds, camera) && event.getFrustum().isVisible(wheelBounds);
            boolean drawCable = wheel.ownsCable() && isNearby(cableBounds, camera) && event.getFrustum().isVisible(cableBounds);
            if (!drawWheel && !drawCable)
                continue;

            BlockPos pos = wheel.getBlockPos();
            pose.pushPose();
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);

            if (drawWheel)
                CableWheelRenderer.renderWheel(wheel, partial, pose, buffers, LevelRenderer.getLightColor(minecraft.level, pos));
            if (drawCable)
                CableWheelRenderer.renderCable(wheel, partial, pose, buffers);

            pose.popPose();
        }

        buffers.endBatch(RenderType.cutoutMipped());
        buffers.endBatch(RenderType.cutout());
    }

    private static boolean isNearby(AABB box, Vec3 camera) {
        double x = Math.clamp(camera.x, box.minX, box.maxX);
        double y = Math.clamp(camera.y, box.minY, box.maxY);
        double z = Math.clamp(camera.z, box.minZ, box.maxZ);
        return camera.distanceToSqr(x, y, z) <= RENDER_DISTANCE_SQUARED;
    }
}
