package com.blorbee.liftlines.content.cable_wheel.client;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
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

import com.blorbee.liftlines.content.cable_wheel.CableView;
import com.blorbee.liftlines.registry.CLLBlocks;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = CreateLiftLines.MOD_ID, value = Dist.CLIENT)
public final class CableRenderEvents {
    private static final Set<CableWheelBlockEntity> WHEELS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final double RENDER_DISTANCE_SQUARED = 64 * 64;

    private record Remote(CableView view, long tick) {}
    private static final Map<UUID, Remote> REMOTE = new HashMap<>();

    public static void receive(CableView view) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.dimension().location().equals(view.dimension()))
            REMOTE.put(view.id(), new Remote(view, level.getGameTime()));
    }

    @SubscribeEvent
    public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        REMOTE.clear();
        WHEELS.clear();
    }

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
            SubLevel containing = SimulatedHelper.getContainingSubLevel(wheel);
            ClientSubLevel subLevel = containing instanceof ClientSubLevel client ? client : null;
            Pose3dc renderPose = subLevel == null ? null : subLevel.renderPose(partial);
            AABB wheelBounds = transformBounds(wheel.getWheelRenderBoundingBox(), renderPose);
            AABB cableBounds = wheelBounds;

            for (Vector3d point : wheel.getLeftPoints())
                cableBounds = cableBounds.minmax(new AABB(point.x - .25, point.y - .25, point.z - .25, point.x + .25, point.y + .25, point.z + .25));
            for (Vector3d point : wheel.getRightPoints())
                cableBounds = cableBounds.minmax(new AABB(point.x - .25, point.y - .25, point.z - .25, point.x + .25, point.y + .25, point.z + .25));

            boolean drawWheel = isNearby(wheelBounds, camera) && event.getFrustum().isVisible(wheelBounds);
            boolean drawCable = wheel.ownsCable() && isNearby(cableBounds, camera) && event.getFrustum().isVisible(cableBounds);
            if (!drawWheel && !drawCable)
                continue;

            BlockPos pos = wheel.getBlockPos();
            if (drawWheel) {
                Vec3 local = Vec3.atLowerCornerOf(pos);
                Vec3 world = renderPose == null ? local : renderPose.transformPosition(local);
                pose.pushPose();
                pose.translate(world.x - camera.x, world.y - camera.y, world.z - camera.z);
                if (renderPose != null) {
                    pose.mulPose(new Quaternionf(renderPose.orientation()));
                    pose.scale((float) renderPose.scale().x(), (float) renderPose.scale().y(), (float) renderPose.scale().z());
                }
                CableWheelRenderer.renderWheel(wheel, partial, pose, buffers, LevelRenderer.getLightColor(minecraft.level, pos));
                pose.popPose();
            }

            if (drawCable) {
                REMOTE.remove(wheel.getCableId());
                Vec3 world = SimulatedHelper.toGlobalWorldPosition(wheel, Vec3.atLowerCornerOf(pos));
                pose.pushPose();
                pose.translate(world.x - camera.x, world.y - camera.y, world.z - camera.z);
                CableWheelRenderer.renderCable(wheel, partial, pose, buffers);
                pose.popPose();
            }
        }

        long now = minecraft.level.getGameTime();
        REMOTE.values().removeIf(remote -> now < remote.tick() || now - remote.tick() > 5 || !remote.view().dimension().equals(minecraft.level.dimension().location()));

        for (Remote remote : REMOTE.values()) {
            for (CableView.Section section : remote.view().sections()) {
                double phase = section.phase() + (now - remote.tick() + partial) * remote.view().speed();
                CableWheelRenderer.renderSection(minecraft.level, camera, CLLBlocks.CABLE_WHEEL.getDefaultState(),
                    remote.view().strength(), pose, buffers, section.points(), phase);
            }
        }

        buffers.endBatch(RenderType.cutoutMipped());
        buffers.endBatch(RenderType.cutout());
    }

    private static AABB transformBounds(AABB box, Pose3dc pose) {
        if (pose == null)
            return box;

        AABB result = null;
        for (double x : new double[] {box.minX, box.maxX}) {
            for (double y : new double[]{box.minY, box.maxY}) {
                for (double z : new double[]{box.minZ, box.maxZ}) {
                    Vec3 point = pose.transformPosition(new Vec3(x, y, z));
                    AABB vertex = new AABB(point, point);
                    result = result == null ? vertex : result.minmax(vertex);
                }
            }
        }
        return result;
    }

    private static boolean isNearby(AABB box, Vec3 camera) {
        double x = Math.clamp(camera.x, box.minX, box.maxX);
        double y = Math.clamp(camera.y, box.minY, box.maxY);
        double z = Math.clamp(camera.z, box.minZ, box.maxZ);
        return camera.distanceToSqr(x, y, z) <= RENDER_DISTANCE_SQUARED;
    }
}
