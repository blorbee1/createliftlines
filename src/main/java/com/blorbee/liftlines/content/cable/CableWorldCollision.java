package com.blorbee.liftlines.content.cable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class CableWorldCollision {
    private static final double RADIUS = 0.125;
    private static final double CLEARANCE = 0.01;
    private static final double SAMPLE_SPACING = 0.5;
    private static final double[][] PROBES = {
        {0, -RADIUS, 0}, {RADIUS, -RADIUS, 0}, {-RADIUS, -RADIUS, 0},
        {0, -RADIUS, RADIUS}, {0, -RADIUS, -RADIUS}
    };

    public static List<Vector3d> resolve(ServerLevel level, List<Vector3d> base, List<Vector3d> sagged, Set<UUID> carriages) {
        if (base.size() < 2 || base.size() != sagged.size())
            return sagged;

        List<Vector3d> result = new ArrayList<>();
        result.add(new Vector3d(sagged.getFirst()));
        for (int i = 1; i < base.size(); i++) {
            Vector3d previousBase = base.get(i - 1);
            Vector3d nextBase = base.get(i);
            int samples = Math.max(1, (int) Math.ceil(previousBase.distance(nextBase) / SAMPLE_SPACING));

            for (int sample = 1; sample <= samples; sample++) {
                double t = (double) sample / samples;
                Vector3d from = new Vector3d(previousBase).lerp(nextBase, t);
                Vector3d to = new Vector3d(sagged.get(i - 1)).lerp(sagged.get(i), t);
                if (i != base.size() - 1 || sample != samples)
                    to = sweep(level, from, to, carriages);
                result.add(to);
            }
        }

        for (int pass = 0; pass < 2; pass++) {
            boolean contacted = false;
            for (int step = 1; step < result.size(); step++) {
                int i = pass == 0 ? step : result.size() - step;
                int before = i - 1;
                BlockHitResult hit = clip(level, result.get(before), result.get(i), carriages);
                if (hit.getType() == HitResult.Type.MISS)
                    continue;

                contacted = true;
                double top = collisionTop(level, hit) + RADIUS + CLEARANCE;
                if (before > 0)
                    result.get(before).y = Math.max(result.get(before).y, top);
                if (i < result.size() - 1)
                    result.get(i).y = Math.max(result.get(i).y, top);
            }
            if (!contacted)
                break;
        }
        return result;
    }

    private static Vector3d sweep(ServerLevel level, Vector3d from, Vector3d to, Set<UUID> carriages) {
        Vector3d delta = new Vector3d(to).sub(from);
        double lengthSquared = delta.lengthSquared();
        if (lengthSquared < 1e-12)
            return to;

        double fraction = 1;
        for (double[] offset : PROBES) {
            Vector3d a = new Vector3d(from).add(offset[0], offset[1], offset[2]);
            Vector3d b = new Vector3d(to).add(offset[0], offset[1], offset[2]);
            BlockHitResult hit = clip(level, a, b, carriages);
            if (hit.getType() == HitResult.Type.MISS)
                continue;

            Vec3 position = worldHit(level, hit);
            double t = new Vector3d(position.x - a.x, position.y - a.y, position.z - a.z).dot(delta) / lengthSquared;
            fraction = Math.clamp(t - CLEARANCE / Math.sqrt(lengthSquared), 0, fraction);
        }
        return new Vector3d(from).fma(fraction, delta);
    }

    private static BlockHitResult clip(ServerLevel level, Vector3d from, Vector3d to, Set<UUID> carriages) {
        ClipContext context = new ClipContext(new Vec3(from.x, from.y, from.z), new Vec3(to.x, to.y, to.z),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty());
        ((ClipContextExtension) (Object) context).sable$setSubLevelIgnoring(subLevel -> carriages.contains(subLevel.getUniqueId()));
        return level.clip(context);
    }

    private static Vec3 worldHit(ServerLevel level, BlockHitResult hit) {
        SubLevel subLevel = Sable.HELPER.getContaining(level, hit.getBlockPos());
        return subLevel == null ? hit.getLocation() : subLevel.logicalPose().transformPosition(hit.getLocation());
    }

    private static double collisionTop(ServerLevel level, BlockHitResult hit) {
        BlockPos pos = hit.getBlockPos();
        SubLevel subLevel = Sable.HELPER.getContaining(level, pos);
        double top = worldHit(level, hit).y;
        for (AABB box : level.getBlockState(pos).getCollisionShape(level, pos).toAabbs()) {
            for (double x : new double[]{box.minX, box.maxX}) {
                for (double y : new double[]{box.minY, box.maxY}) {
                    for (double z : new double[]{box.minZ, box.maxZ}) {
                        Vec3 corner = new Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z);
                        if (subLevel != null)
                            corner = subLevel.logicalPose().transformPosition(corner);
                        top = Math.max(top, corner.y);
                    }
                }
            }
        }
        return top;
    }
}
