package com.blorbee.liftlines.data;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.registry.CLLBlocks;
import com.blorbee.liftlines.registry.CLLItems;
import com.simibubi.create.foundation.advancement.SimpleCreateTrigger;
import com.tterrag.registrate.providers.RegistrateAdvancementProvider;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.EnumMap;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

import static net.minecraft.advancements.AdvancementType.*;

public enum CLLAdvancements {
    ROOT("root", null, CLLBlocks.CABLE_WHEEL::asStack, TASK,
        "Lift Lines", "Obtain a Cable Wheel or a length of cable"),
    LOOP("loop", ROOT, CLLItems.IRON_CABLE::asStack, TASK,
        "Full Circle", "Connect two Cable Wheels with a cable"),
    POWER("power", LOOP, CLLBlocks.CABLE_WHEEL::asStack, TASK,
        "Wheels in Motion", "Set your cable loop in motion with rotational power"),
    LARGE("large", POWER, CLLBlocks.LARGE_CABLE_WHEEL::asStack, GOAL,
        "The Big Wheel", "Run a lift with a pair of Large Cable Wheels"),
    GRIP("grip", LOOP, CLLBlocks.CABLE_GRIP::asStack, TASK,
        "Get a Grip", "Attach a Cable Grip to a cable"),
    TOWER("tower", LOOP, CLLBlocks.TOWER_SHEAVE::asStack, TASK,
        "A Little Support", "Route a cable over a pair of Tower Sheaves"),
    LONG_SPAN("long_span", LOOP, CLLItems.FLEXIBLE_CABLE::asStack, CHALLENGE,
        "Quite a Stretch", "Bridge a long single span with the Flexible Cable");

    private final ResourceLocation id;
    private final CLLAdvancements parent;
    private final Supplier<ItemStack> icon;
    private final AdvancementType type;
    private final String title;
    private final String description;
    private final String key;
    private final SimpleCreateTrigger trigger;

    CLLAdvancements(String name, CLLAdvancements parent, Supplier<ItemStack> icon, AdvancementType type, String title, String description) {
        this.id = CreateLiftLines.path(name);
        this.parent = parent;
        this.icon = icon;
        this.type = type;
        this.title = title;
        this.description = description;
        this.key = "advancement." + CreateLiftLines.MOD_ID + "." + name;
        this.trigger = parent == null ? null : new SimpleCreateTrigger(name) {
            @Override
            public ResourceLocation getId() {
                return CLLAdvancements.this.id;
            }
        };
    }

    public static void register(IEventBus bus) {
        var triggers = DeferredRegister.create(Registries.TRIGGER_TYPE, CreateLiftLines.MOD_ID);
        for (CLLAdvancements entry : values()) {
            if (entry.trigger != null)
                triggers.register(entry.id.getPath(), () -> entry.trigger);
        }
        triggers.register(bus);
    }

    public void award(Player player) {
        if (trigger != null && player instanceof ServerPlayer serverPlayer && !(player instanceof FakePlayer))
            trigger.trigger(serverPlayer);
    }

    private Criterion<?> criterion() {
        if (trigger != null)
            return trigger.createCriterion(trigger.instance());

        return InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item()
            .of(CLLBlocks.CABLE_WHEEL.get(), CLLBlocks.LARGE_CABLE_WHEEL.get(), CLLItems.IRON_CABLE.get(),
                CLLItems.REINFORCED_CABLE.get(), CLLItems.FLEXIBLE_CABLE.get()).build());
    }

    public static void generate(RegistrateAdvancementProvider provider) {
        var generated = new EnumMap<CLLAdvancements, AdvancementHolder>(CLLAdvancements.class);
        for (CLLAdvancements entry : values()) {
            Advancement.Builder builder = Advancement.Builder.advancement();
            if (entry.parent != null)
                builder.parent(generated.get(entry.parent));

            builder.display(entry.icon.get(), Component.translatable(entry.key),
                Component.translatable(entry.key + ".desc").withColor(0xDBA213),
                entry == ROOT ? ResourceLocation.fromNamespaceAndPath("create", "textures/block/industrial_iron_block.png") : null,
                entry.type, entry != ROOT, entry.type != TASK, false);
            builder.addCriterion(entry.id.getPath(), entry.criterion());
            generated.put(entry, builder.save(provider, entry.id.toString()));
        }
    }

    public static void provideLang(BiConsumer<String, String> consumer) {
        for (CLLAdvancements entry : values()) {
            consumer.accept(entry.key, entry.title);
            consumer.accept(entry.key + ".desc", entry.description);
        }
    }
}
