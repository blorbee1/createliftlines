package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.content.cable.CableRoute;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = CreateLiftLines.MOD_ID)
public final class CableRoutes extends SavedData {
    private static final TicketType<ChunkPos> SUPPORT = TicketType.create("liftlines_support", Comparator.comparingLong(ChunkPos::toLong), 60);
    private final Map<UUID, List<BlockPos>> routes = new HashMap<>();

    static CableRoutes get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(CableRoutes::new, CableRoutes::load), "liftlines_routes");
    }

    private static CableRoutes load(CompoundTag tag, HolderLookup.Provider registries) {
        CableRoutes data = new CableRoutes();
        for (String id : tag.getAllKeys())
            data.routes.put(UUID.fromString(id), Arrays.stream(tag.getLongArray(id)).mapToObj(BlockPos::of).toList());
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        routes.forEach((id, positions) -> tag.putLongArray(id.toString(), positions.stream().mapToLong(BlockPos::asLong).toArray()));
        return tag;
    }

    void wakeOwner(ServerLevel level, UUID id, BlockPos owner) {
        if (!routes.containsKey(id)) {
            ChunkPos chunk = new ChunkPos(owner);
            level.getChunkSource().addRegionTicket(SUPPORT, chunk, 2, chunk);
        }
    }

    void remember(CableWheelBlockEntity wheel) {
        List<BlockPos> positions = new ArrayList<>();
        positions.add(wheel.getBlockPos());
        for (CableRoute.Pair pair : wheel.getSheaves()) {
            positions.addAll(pair.row(true));
            positions.addAll(pair.row(false));
        }

        positions.add(wheel.getLinkedPos());
        if (!positions.equals(routes.put(wheel.getCableId(), positions)))
            setDirty();
    }

    void forget(UUID id) {
        if (routes.remove(id) != null)
            setDirty();
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 10 != 0 || level.players().isEmpty())
            return;

        CableRoutes data = get(level);
        Set<ChunkPos> chunks = new HashSet<>();
        List<UUID> stale = new ArrayList<>();
        for (var entry : data.routes.entrySet()) {
            List<BlockPos> positions = entry.getValue();
            if (level.players().stream().noneMatch(player -> nearby(positions, player.getX(), player.getZ())))
                continue;

            BlockPos owner = positions.getFirst();
            if (level.isLoaded(owner) && (!(level.getBlockEntity(owner) instanceof CableWheelBlockEntity wheel) || !wheel.ownsCable() || !entry.getKey().equals(wheel.getCableId()))) {
                stale.add(entry.getKey());
                continue;
            }

            for (BlockPos pos : positions)
                chunks.add(new ChunkPos(pos));
        }

        stale.forEach(data::forget);
        for (ChunkPos chunk : chunks)
            level.getChunkSource().addRegionTicket(SUPPORT, chunk, 2, chunk);
    }

    private static boolean nearby(List<BlockPos> positions, double x, double z) {
        for (int i = 1; i < positions.size(); i++) {
            BlockPos a = positions.get(i - 1);
            BlockPos b = positions.get(i);
            double dx = b.getX() - a.getX(), dz = b.getZ() - a.getZ();
            double px = x - a.getX(), pz = z - a.getZ();
            double t = Math.clamp((px * dx + pz * dz) / Math.max(1, dx * dx + dz * dz), 0, 1);

            if (Math.hypot(px - t * dx, pz - t * dz) < 96)
                return true;
        }
        return false;
    }
}
