package com.blorbee.liftlines.content.cable;

import com.blorbee.liftlines.registry.CLLSoundEvents;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockEntity;
import com.blorbee.liftlines.compat.simulated.SimulatedHelper;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.data.CLLAdvancements;
import net.minecraft.nbt.Tag;
import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;
import org.joml.Vector3d;
import dev.ryanhcode.sable.Sable;
import com.blorbee.liftlines.content.cable_wheel.CableWheelPartBlock;
import com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class CableItem extends Item {
    private static final String SELECTION = "LiftLinesWheel";

    public record Selection(BlockPos first, List<BlockPos> sheaves, @Nullable UUID firstSubLevelId,
                            List<Optional<UUID>> sheaveSubLevels, boolean large, float speed, List<CableRoute.Pair> preview) {}

    private final CableStrength strength;

    public CableItem(Properties properties, CableStrength strength) {
        super(properties);
        this.strength = strength;
    }

    public CableStrength getStrength() {
        return strength;
    }

    public static Selection selection(ItemStack stack, Level level) {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!data.contains(SELECTION))
            return null;

        CompoundTag route = data.getCompound(SELECTION);
        if (!level.dimension().location().toString().equals(route.getString("dimension")))
            return null;

        List<BlockPos> sheaves = new ArrayList<>();
        for (long pos : route.getLongArray("sheaves"))
            sheaves.add(BlockPos.of(pos));

        ListTag levels = route.getList("sheaveSubLevels", Tag.TAG_COMPOUND);
        List<Optional<UUID>> sheaveSubLevels = new ArrayList<>();
        for (int i = 0; i < sheaves.size(); i++) {
            CompoundTag entry = i < levels.size() ? levels.getCompound(i) : new CompoundTag();
            sheaveSubLevels.add(entry.hasUUID("id") ? Optional.of(entry.getUUID("id")) : Optional.empty());
        }

        List<CableRoute.Pair> preview = new ArrayList<>();
        for (Tag value : route.getList("preview", Tag.TAG_LONG_ARRAY)) {
            long[] row = ((LongArrayTag) value).getAsLongArray();
            if (row.length == 6 && java.util.Arrays.stream(row, 2, 6).allMatch(extent -> extent >= 0 && extent <= 128))
                preview.add(new CableRoute.Pair(BlockPos.of(row[0]), BlockPos.of(row[1]), (int) row[2], (int) row[3], (int) row[4], (int) row[5]));
        }

        return new Selection(BlockPos.of(route.getLong("pos")), sheaves,
            route.hasUUID("firstSubLevel") ? route.getUUID("firstSubLevel") : null, List.copyOf(sheaveSubLevels),
            route.getBoolean("large"), route.getFloat("speed"), List.copyOf(preview));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown() || selection(stack, level) == null)
            return InteractionResultHolder.pass(stack);

        if (!level.isClientSide) {
            clearSelection(stack);
            player.displayClientMessage(Component.translatable("liftlines.cable.selection_cleared").withStyle(ChatFormatting.WHITE), true);
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (level.getBlockState(pos).getBlock() instanceof CableWheelPartBlock)
            pos = CableWheelPartBlock.getWheelPos(pos, level.getBlockState(pos));

        boolean wheel = CableWheel.canConnect(level, pos);
        boolean sheave = level.getBlockState(pos).getBlock() instanceof TowerSheaveBlock;
        if (!wheel && !sheave)
            return InteractionResult.PASS;
        if (level.isClientSide)
            return InteractionResult.SUCCESS;

        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        Selection selected = selection(stack, level);
        SubLevel clickedSubLevel = Sable.HELPER.getContaining(level, pos);
        UUID clickedSubLevelId = clickedSubLevel == null ? null : clickedSubLevel.getUniqueId();

        if (selected == null) {
            CableWheelBlockEntity first = SimulatedHelper.findBlockEntity(level, clickedSubLevelId, pos, CableWheelBlockEntity.class);
            if (!wheel || first == null || first.isLinked()) {
                message(player, "liftlines.cable.select_first_wheel");
                return InteractionResult.CONSUME;
            }

            writeSelection(stack, level, first, List.of(), List.of());
            message(player, "liftlines.cable.first_wheel");
            return InteractionResult.CONSUME;
        }

        CableWheelBlockEntity first = SimulatedHelper.findBlockEntity(level, selected.firstSubLevelId(), selected.first(), CableWheelBlockEntity.class);
        if (first == null || first.isLinked()) {
            clearSelection(stack);
            message(player, "liftlines.cable.first_unavailable");
            return InteractionResult.CONSUME;
        }

        for (int i = 0; i < selected.sheaves().size(); i++) {
            UUID subLevelId = selected.sheaveSubLevels().get(i).orElse(null);
            if (SimulatedHelper.findBlockEntity(level, subLevelId, selected.sheaves().get(i),
                com.blorbee.liftlines.content.tower_sheave.TowerSheaveBlockEntity.class) == null) {
                message(player, "liftlines.cable.error.sheave_unavailable");
                return InteractionResult.CONSUME;
            }
        }

        if (sheave) {
            List<CableRoute.Pair> existing = CableRoute.validate(level, selected.first(), selected.sheaves(), null, strength);
            if (existing != null) {
                for (CableRoute.Pair pair : existing) {
                    if (pair.contains(pos))
                        return InteractionResult.CONSUME;
                }
            }

            List<BlockPos> next = new ArrayList<>(selected.sheaves());
            next.add(pos.immutable());
            CableRoute.Validation validation = CableRoute.validateDetailed(level, selected.first(), next, null, strength);
            if (!validation.valid()) {
                message(player, validation.failure().key);
                return InteractionResult.CONSUME;
            }

            writeSelection(stack, level, first, next, validation.pairs());
            message(player, "liftlines.cable.sheave_added");
            return InteractionResult.CONSUME;
        }

        if (pos.equals(selected.first()) && java.util.Objects.equals(clickedSubLevelId, selected.firstSubLevelId())) {
            message(player, "liftlines.cable.error.same_wheel");
            return InteractionResult.CONSUME;
        }
        CableWheelBlockEntity second = SimulatedHelper.findBlockEntity(level, clickedSubLevelId, pos, CableWheelBlockEntity.class);
        if (second == null || second.isLinked()) {
            message(player, "liftlines.cable.error.wheel_in_use");
            return InteractionResult.CONSUME;
        }
        if (first.getBlockState().getBlock() != second.getBlockState().getBlock()) {
            message(player, "liftlines.cable.error.wheel_mismatch");
            return InteractionResult.CONSUME;
        }
        if (first.getSpeed() != 0 && second.getSpeed() != 0 && first.getSpeed() != second.getSpeed()) {
            message(player, "liftlines.cable.error.speed_conflict");
            return InteractionResult.CONSUME;
        }

        CableRoute.Validation validation = CableRoute.validateDetailed(level, selected.first(), selected.sheaves(), pos, strength);
        if (!validation.valid()) {
            message(player, validation.failure().key);
            return InteractionResult.CONSUME;
        }

        Vector3d firstCenter = CableRoute.worldPosition(first, CableRoute.wheelCenter(first.getBlockPos()));
        Vector3d secondCenter = CableRoute.worldPosition(second, CableRoute.wheelCenter(second.getBlockPos()));
        if (selected.sheaves().isEmpty() &&
            Math.hypot(secondCenter.x - firstCenter.x, secondCenter.z - firstCenter.z)
                < first.getCableRadius() * 2 + CableWheelBlockEntity.GUIDE_LENGTH * 2) {
            message(player, "liftlines.cable.error.wheels_too_close");
            return InteractionResult.CONSUME;
        }

        if (player == null)
            return InteractionResult.CONSUME;

        int cost = CableRoute.cableCost(level, first, second, validation.pairs());
        boolean infinite = player.getAbilities().instabuild;

        if (!infinite && !ChainConveyorBlockEntity.getChainsFromInventory(player, stack, cost, true)) {
            message(player, "liftlines.cable.error.not_enough_cable");
            return InteractionResult.CONSUME;
        }
        if (!first.connect(second, BuiltInRegistries.ITEM.getKey(this).toString(), selected.sheaves(), infinite ? 0 : cost)) {
            message(player, "liftlines.cable.invalid_route");
            return InteractionResult.CONSUME;
        }

        CLLSoundEvents.CABLE_CONNECT.play(level, secondCenter);
        CLLAdvancements.LOOP.award(player);
        first.trackLiftBuilder(player);
        if (!validation.pairs().isEmpty())
            CLLAdvancements.TOWER.award(player);
        if (strength == CableStrength.FLEXIBLE && hasLongSpan(level, firstCenter, secondCenter, validation.pairs()))
            CLLAdvancements.LONG_SPAN.award(player);

        clearSelection(stack);
        message(player, "liftlines.cable.connected");
        if (!infinite)
            ChainConveyorBlockEntity.getChainsFromInventory(player, stack, cost, false);

        return InteractionResult.CONSUME;
    }

    private static boolean hasLongSpan(Level level, Vector3d start, Vector3d end, List<CableRoute.Pair> towers) {
        Vector3d previous = start;
        for (CableRoute.Pair pair : towers) {
            Vector3d center = CableRoute.worldPairCenter(level, pair);
            if (previous.distanceSquared(center) >= 128 * 128)
                return true;
            previous = center;
        }
        return previous.distanceSquared(end) >= 128 * 128;
    }

    private static void writeSelection(ItemStack stack, Level level, CableWheelBlockEntity wheel, List<BlockPos> sheaves, List<CableRoute.Pair> pairs) {
        BlockPos first = wheel.getBlockPos();
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        CompoundTag route = new CompoundTag();
        route.putString("dimension", level.dimension().location().toString());
        route.putLong("pos", first.asLong());
        route.putBoolean("large", wheel.getBlockState().is(CLLBlocks.LARGE_CABLE_WHEEL.get()));
        route.putFloat("speed", wheel.getSpeed());
        ListTag preview = new ListTag();
        for (CableRoute.Pair pair : pairs)
            preview.add(new LongArrayTag(new long[] {pair.left().asLong(), pair.right().asLong(),
                pair.leftNegative(), pair.leftPositive(), pair.rightNegative(), pair.rightPositive()}));
        route.put("preview", preview);
        SubLevel firstSubLevel = Sable.HELPER.getContaining(level, first);
        if (firstSubLevel != null)
            route.putUUID("firstSubLevel", firstSubLevel.getUniqueId());

        route.putLongArray("sheaves", sheaves.stream().mapToLong(BlockPos::asLong).toArray());
        ListTag levels = new ListTag();
        for (BlockPos sheave : sheaves) {
            CompoundTag entry = new CompoundTag();
            SubLevel subLevel = Sable.HELPER.getContaining(level, sheave);
            if (subLevel != null)
                entry.putUUID("id", subLevel.getUniqueId());
            levels.add(entry);
        }

        route.put("sheaveSubLevels", levels);
        data.put(SELECTION, route);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    private static void clearSelection(ItemStack stack) {
        CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        data.remove(SELECTION);
        if (data.isEmpty())
            stack.remove(DataComponents.CUSTOM_DATA);
        else
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
    }

    private void message(Player player, String key) {
        if (player == null)
            return;

        boolean error = key.contains(".error.") || key.endsWith("first_unavailable") || key.endsWith("select_first_wheel") || key.endsWith("invalid_route");
        player.displayClientMessage(CableRoute.errorMessage(key, strength).copy().withStyle(error ? ChatFormatting.RED : ChatFormatting.GREEN), true);
    }
}
