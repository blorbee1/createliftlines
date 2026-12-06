package com.blorbee.liftlines.config;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

public class ServerConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();



    private static final ModConfigSpec SPEC = BUILDER.build();

    public static ModConfigSpec getSpec() {
        return SPEC;
    }
}
