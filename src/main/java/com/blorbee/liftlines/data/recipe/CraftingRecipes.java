package com.blorbee.liftlines.data.recipe;

import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.registry.CLLItems;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.data.recipe.MechanicalCraftingRecipeBuilder;
import com.tterrag.registrate.providers.RegistrateRecipeProvider;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Items;

public class CraftingRecipes {
    public static void generate(RegistrateRecipeProvider provider) {
        blocks(provider);
        cables(provider);
    }

    private static void blocks(RegistrateRecipeProvider provider) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, CLLBlocks.CABLE_WHEEL)
            .pattern("PPP")
            .pattern("LSL")
            .pattern("PPP")
            .define('P', ItemTags.PLANKS)
            .define('L', ItemTags.LOGS)
            .define('S', AllBlocks.SHAFT)
            .unlockedBy("has_shaft", RegistrateRecipeProvider.has(AllBlocks.SHAFT))
            .save(provider);

        MechanicalCraftingRecipeBuilder.shapedRecipe(CLLBlocks.LARGE_CABLE_WHEEL)
            .patternLine("IIIII")
            .patternLine("IBBBI")
            .patternLine("IBSBI")
            .patternLine("IBBBI")
            .patternLine("IIIII")
            .key('I', AllBlocks.INDUSTRIAL_IRON_BLOCK)
            .key('B', AllItems.BRASS_SHEET)
            .key('S', AllBlocks.SHAFT)
            .build(provider);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, CLLBlocks.TOWER_SHEAVE, 2)
            .pattern("I I")
            .pattern("SAS")
            .pattern("I I")
            .define('I', AllItems.IRON_SHEET)
            .define('S', AllBlocks.SHAFT)
            .define('A', AllItems.ANDESITE_ALLOY)
            .unlockedBy("has_shaft", RegistrateRecipeProvider.has(AllBlocks.SHAFT))
            .save(provider);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, CLLBlocks.CABLE_GRIP)
            .pattern(" IB")
            .pattern(" A ")
            .pattern("III")
            .define('I', AllItems.IRON_SHEET)
            .define('B', AllItems.BRASS_NUGGET)
            .define('A', AllItems.ANDESITE_ALLOY)
            .unlockedBy("has_andesite_alloy", RegistrateRecipeProvider.has(AllItems.ANDESITE_ALLOY))
            .save(provider);
    }

    private static void cables(RegistrateRecipeProvider provider) {
        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, CLLItems.IRON_CABLE, 8)
            .pattern("III")
            .pattern("SCS")
            .define('I', Items.IRON_INGOT)
            .define('S', Items.STRING)
            .define('C', Items.COPPER_INGOT)
            .unlockedBy("has_iron_ingot", RegistrateRecipeProvider.has(Items.IRON_INGOT))
            .save(provider);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, CLLItems.REINFORCED_CABLE, 6)
            .pattern("III")
            .pattern("CBC")
            .pattern("III")
            .define('I', CLLItems.IRON_CABLE)
            .define('C', AllItems.IRON_SHEET)
            .define('B', AllItems.BRASS_SHEET)
            .unlockedBy("has_iron_cable", RegistrateRecipeProvider.has(CLLItems.IRON_CABLE))
            .save(provider);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, CLLItems.FLEXIBLE_CABLE, 4)
            .pattern("RRR")
            .pattern("SBS")
            .pattern("RRR")
            .define('R', CLLItems.REINFORCED_CABLE)
            .define('S', Items.SLIME_BALL)
            .define('B', AllItems.BRASS_SHEET)
            .unlockedBy("has_reinforced_cable", RegistrateRecipeProvider.has(CLLItems.REINFORCED_CABLE))
            .save(provider);
    }
}

