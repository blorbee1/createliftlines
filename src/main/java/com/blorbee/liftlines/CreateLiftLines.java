package com.blorbee.liftlines;

import com.blorbee.liftlines.registry.CLLSoundEvents;
import com.blorbee.liftlines.config.ServerConfig;
import com.blorbee.liftlines.content.cable_wheel.CableView;
import com.blorbee.liftlines.content.cable_wheel.CableWheelBlockItem;
import com.blorbee.liftlines.content.cable_wheel.CableWheelKineticStats;
import com.blorbee.liftlines.data.CLLDatagen;
import com.blorbee.liftlines.data.CLLAdvancements;
import com.blorbee.liftlines.registry.CLLItems;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.registry.CLLBlockEntityTypes;
import com.blorbee.liftlines.registry.CLLCreativeTab;
import com.mojang.logging.LogUtils;
import com.simibubi.create.foundation.data.CreateRegistrate;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(CreateLiftLines.MOD_ID)
public class CreateLiftLines {
    public static final String MOD_ID = "liftlines";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final CreateRegistrate REGISTRATE = CreateRegistrate.create(MOD_ID)
        .defaultCreativeTab((ResourceKey<CreativeModeTab>) null)
        .setTooltipModifierFactory(item ->
            new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                .andThen(item instanceof CableWheelBlockItem wheel
                    ? new CableWheelKineticStats(wheel.getBlock())
                    : TooltipModifier.mapNull(KineticStats.create(item))));

    public CreateLiftLines(IEventBus modEventBus, ModContainer modContainer) {
        REGISTRATE.registerEventListeners(modEventBus);

        modEventBus.addListener(CableView::register);
        CLLBlocks.register();
        CLLBlockEntityTypes.register();
        CLLItems.register();
        CLLAdvancements.register(modEventBus);
        CLLSoundEvents.register(modEventBus);
        CLLCreativeTab.register(modEventBus);

        modEventBus.addListener(EventPriority.HIGHEST, CLLDatagen::gatherData);

        modContainer.registerConfig(ModConfig.Type.SERVER, ServerConfig.getSpec());

        LOGGER.info("Create: Lift Lines started");
    }

    public static Component lang(String path, Object... args) {
        return Component.translatable(MOD_ID + "." + path, args);
    }

    public static ResourceLocation path(final String path) {
        return ResourceLocation.tryBuild(MOD_ID, path);
    }
}
