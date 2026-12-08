package com.blorbee.liftlines;

import com.blorbee.liftlines.ponder.CLLPonderPlugin;
import com.blorbee.liftlines.registry.CLLPartialModels;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import dev.simulated_team.simulated.registrate.simulated_tab.SimulatedCreativeTab;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

@Mod(value = CreateLiftLines.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = CreateLiftLines.MOD_ID, value = Dist.CLIENT)
public class CreateLiftLinesClient {
    public CreateLiftLinesClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        CLLPartialModels.register();
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        CreateLiftLines.LOGGER.info("Create: Lift Lines client started");
        event.enqueueWork(CreateLiftLinesClient::clientInit);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        if (!(Minecraft.getInstance().screen instanceof CreativeModeInventoryScreen))
            SimulatedCreativeTab.setPlaying(CreateLiftLines.path("banner"), false);
    }

    public static void clientInit() {
        PonderIndex.addPlugin(new CLLPonderPlugin());
    }
}
