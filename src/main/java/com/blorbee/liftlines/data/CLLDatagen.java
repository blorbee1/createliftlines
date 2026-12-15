package com.blorbee.liftlines.data;

import com.blorbee.liftlines.registry.CLLSoundEvents;
import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.data.recipe.CraftingRecipes;
import com.blorbee.liftlines.ponder.CLLPonderPlugin;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.simibubi.create.foundation.utility.FilesHelper;
import com.tterrag.registrate.providers.ProviderType;
import net.createmod.ponder.foundation.PonderIndex;
import net.neoforged.neoforge.data.event.GatherDataEvent;

import java.util.Map;

import static com.blorbee.liftlines.CreateLiftLines.REGISTRATE;

public class CLLDatagen {
    public static void gatherData(GatherDataEvent event) {
        if (!event.getMods().contains(CreateLiftLines.MOD_ID))
            return;

        CLLSoundEvents.generate(event);
        REGISTRATE.addDataGenerator(ProviderType.ADVANCEMENT, CLLAdvancements::generate);
        REGISTRATE.addDataGenerator(ProviderType.RECIPE, provider -> {
            CraftingRecipes.generate(provider);
        });

        REGISTRATE.addDataGenerator(ProviderType.LANG, provider -> {
            JsonElement jsonElement = FilesHelper.loadJsonResource("assets/liftlines/lang/default/default.json");
            JsonObject jsonObject = jsonElement.getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : jsonObject.entrySet()) {
                provider.add(entry.getKey(), entry.getValue().getAsString());
            }

            CLLAdvancements.provideLang(provider::add);
            CLLSoundEvents.provideLang(provider::add);
            PonderIndex.addPlugin(new CLLPonderPlugin());
            PonderIndex.getLangAccess().provideLang(CreateLiftLines.MOD_ID, provider::add);
        });
    }
}
