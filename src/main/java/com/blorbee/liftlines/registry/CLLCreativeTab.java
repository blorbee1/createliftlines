package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.CreateLiftLines;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CLLCreativeTab {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateLiftLines.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> LIFT_LINES = TABS.register("lift_lines", () -> CreativeModeTab.builder()
        .title(Component.translatable("itemGroup.liftlines"))
        .icon(CLLBlocks.CABLE_WHEEL::asStack)
        .displayItems((parameters, output) -> {
            output.accept(CLLBlocks.CABLE_WHEEL);
            output.accept(CLLBlocks.LARGE_CABLE_WHEEL);
            output.accept(CLLBlocks.TOWER_SHEAVE);
            output.accept(CLLBlocks.CABLE_GRIP);
            output.accept(CLLItems.IRON_CABLE);
            output.accept(CLLItems.REINFORCED_CABLE);
            output.accept(CLLItems.FLEXIBLE_CABLE);
        })
        .build());

    public static void register(IEventBus modEventBus) {
        TABS.register(modEventBus);
    }
}
