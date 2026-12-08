package com.blorbee.liftlines.content.cable_grip;

import com.blorbee.liftlines.content.cable_wheel.CableWheelBlock;
import com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

public final class GripObstruction {
    private static final double PROBE_DISTANCE = 0.12;

    public static boolean isBlocked(ServerLevel level, ServerSubLevel carriage, Vector3d travel) {
        if (travel.lengthSquared() < 1e-8)
            return false;

        Vector3d localTravel = carriage.logicalPose().transformNormalInverse(new Vector3d(travel)).normalize();
        Direction leading = Direction.getNearest(localTravel.x, localTravel.y, localTravel.z);
        BoundingBox3ic bounds = carriage.getPlot().getBoundingBox();

        for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
            for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir())
                        continue;

                    for (AABB box : state.getCollisionShape(level, pos).toAabbs()) {
                        if (probeFace(level, carriage, pos, box, leading, travel))
                            return true;
                        if (probeFace(level, carriage, pos, box, Direction.DOWN, new Vector3d(0, -1, 0)))
                            return true;
                    }
                }
            }
        }

        return false;
    }

    private static boolean probeFace(ServerLevel level, ServerSubLevel carriage, BlockPos pos, AABB box, Direction face, Vector3d travel) {
        for (int a = 0; a < 3; a++) for (int b = 0; b < 3; b++) {
            double u = 0.1 + a * 0.4;
            double v = 0.1 + b * 0.4;

            double x = box.minX + (box.maxX - box.minX) * u;
            double y = box.minY + (box.maxY - box.minY) * v;
            double z = box.minZ + (box.maxZ - box.minZ) * v;

            switch (face.getAxis()) {
                case X -> {
                    x = face == Direction.EAST ? box.maxX : box.minX;
                    y = box.minY + (box.maxY - box.minY) * u;
                }
                case Y -> {
                    y = face == Direction.UP ? box.maxY : box.minY;
                }
                case Z -> {
                    z = face == Direction.SOUTH ? box.maxZ : box.minZ;
                }
            }

            Vec3 local = new Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z);
            Vec3 world = carriage.logicalPose().transformPosition(local).add(travel.x * PROBE_DISTANCE, travel.y * PROBE_DISTANCE, travel.z * PROBE_DISTANCE);
            if (solidAt(level, carriage, world))
                return true;
        }
        return false;
    }

    private static boolean solidAt(ServerLevel level, ServerSubLevel carriage, Vec3 world) {
        SubLevel containing = Sable.HELPER.getContaining(level, BlockPos.containing(world));
        Boolean found = Sable.HELPER.runIncludingSubLevels(level, world, Boolean.TRUE, containing, (subLevel, pos) -> {
            if (subLevel != null && subLevel.getUniqueId().equals(carriage.getUniqueId()))
                return null;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getBlock() instanceof CableWheelBlock || state.getBlock() instanceof CableWheelPartBlock)
                return null;
            Vec3 point = subLevel == null ? world : subLevel.logicalPose().transformPositionInverse(world);
            for (AABB box : state.getCollisionShape(level, pos).toAabbs())
                if (box.move(pos).contains(point))
                    return Boolean.TRUE;
            return null;
        });
        return Boolean.TRUE.equals(found);
    }
}
