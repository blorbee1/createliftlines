package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.CreateLiftLines;
import dev.simulated_team.simulated.registrate.SimulatedRegistrate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import java.util.function.Supplier;

public final class CLLCreativeTab {
    private static final ResourceLocation SIMULATED_SECTION = ResourceLocation.fromNamespaceAndPath("simulated", "simulated");
    private static boolean sectionsInitialized = false;

    public static void registerAeronauticsSections() {
        if (sectionsInitialized)
            return;

        registerSectionItem(SIMULATED_SECTION, CreateLiftLines.path("cable_wheel"), CLLBlocks.CABLE_WHEEL::asItem);
        registerSectionItem(SIMULATED_SECTION, CreateLiftLines.path("tower_sheave"), CLLBlocks.TOWER_SHEAVE::asItem);
        registerSectionItem(SIMULATED_SECTION, CreateLiftLines.path("cable_grip"), CLLBlocks.CABLE_GRIP::asItem);
        registerSectionItem(SIMULATED_SECTION, CreateLiftLines.path("iron_cable"), CLLItems.IRON_CABLE::asItem);
        registerSectionItem(SIMULATED_SECTION, CreateLiftLines.path("reinforced_cable"), CLLItems.REINFORCED_CABLE::asItem);

        sectionsInitialized = true;
    }

    private static void registerSectionItem(ResourceLocation sectionId, ResourceLocation itemPath, Supplier<Item> itemSupplier) {
        SimulatedRegistrate.TAB_ITEMS.add(itemSupplier);
        SimulatedRegistrate.ITEM_TO_SECTION.put(itemPath, sectionId);
    }
}

