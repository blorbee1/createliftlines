package com.blorbee.liftlines.ponder;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.ponder.scenes.CableGripScenes;
import com.blorbee.liftlines.ponder.scenes.CableScenes;
import com.blorbee.liftlines.ponder.scenes.CableWheelScenes;
import com.blorbee.liftlines.ponder.scenes.TowerSheaveScenes;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.registry.CLLItems;
import com.simibubi.create.infrastructure.ponder.AllCreatePonderTags;
import com.tterrag.registrate.util.entry.ItemProviderEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.resources.ResourceLocation;

public class CLLPonderPlugin implements PonderPlugin {
    @Override
    public String getModId() {
        return CreateLiftLines.MOD_ID;
    }

    @Override
    public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        PonderPlugin.super.registerScenes(helper);
        PonderSceneRegistrationHelper<ItemProviderEntry<?, ?>> HELPER = helper.withKeyFunction(RegistryEntry::getId);

        HELPER.forComponents(CLLBlocks.CABLE_WHEEL)
            .addStoryBoard("cable_wheel/intro", CableWheelScenes::intro);
        HELPER.forComponents(CLLBlocks.LARGE_CABLE_WHEEL)
            .addStoryBoard("cable_wheel/large", CableWheelScenes::large);
        HELPER.forComponents(CLLBlocks.TOWER_SHEAVE)
            .addStoryBoard("tower_sheave/intro", TowerSheaveScenes::intro);
        HELPER.forComponents(CLLBlocks.CABLE_GRIP)
            .addStoryBoard("cable_grip/intro", CableGripScenes::intro);
        HELPER.forComponents(CLLItems.IRON_CABLE, CLLItems.REINFORCED_CABLE, CLLItems.FLEXIBLE_CABLE, CLLBlocks.CABLE_WHEEL, CLLBlocks.LARGE_CABLE_WHEEL)
            .addStoryBoard("cable/connecting", CableScenes::connecting)
            .addStoryBoard("cable/load", CableScenes::load);
        HELPER.forComponents(CLLBlocks.TOWER_SHEAVE, CLLItems.IRON_CABLE, CLLItems.REINFORCED_CABLE, CLLItems.FLEXIBLE_CABLE, CLLBlocks.CABLE_WHEEL, CLLBlocks.LARGE_CABLE_WHEEL)
            .addStoryBoard("tower_sheave/sublevels", TowerSheaveScenes::sublevels);
    }

    @Override
    public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
        PonderPlugin.super.registerTags(helper);
        PonderTagRegistrationHelper<RegistryEntry<?, ?>> HELPER = helper.withKeyFunction(RegistryEntry::getId);

        HELPER.addToTag(AllCreatePonderTags.KINETIC_APPLIANCES)
            .add(CLLBlocks.CABLE_WHEEL)
            .add(CLLBlocks.LARGE_CABLE_WHEEL);
    }
}
