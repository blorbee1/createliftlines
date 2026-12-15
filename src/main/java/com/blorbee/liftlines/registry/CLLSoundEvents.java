package com.blorbee.liftlines.registry;

import com.blorbee.liftlines.CreateLiftLines;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.common.data.SoundDefinition;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.data.SoundDefinitionsProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.joml.Vector3dc;

import java.util.function.BiConsumer;

public enum CLLSoundEvents {
    CABLE_CONNECT("cable_connect", "Cable connected", SoundEvents.WOOL_PLACE),
    CABLE_BREAK("cable_break", "Cable breaks", SoundEvents.WOOL_BREAK);

    private final ResourceLocation id;
    private final SoundEvent event;
    private final String subtitle;
    private final SoundEvent source;

    CLLSoundEvents(String name, String subtitle, SoundEvent source) {
        this.id = CreateLiftLines.path(name);
        this.event = SoundEvent.createVariableRangeEvent(id);
        this.subtitle = subtitle;
        this.source = source;
    }

    public static void register(IEventBus bus) {
        DeferredRegister<SoundEvent> sounds = DeferredRegister.create(Registries.SOUND_EVENT, CreateLiftLines.MOD_ID);
        for (CLLSoundEvents sound : values())
            sounds.register(sound.id.getPath(), () -> sound.event);
        sounds.register(bus);
    }

    public void play(Level level, Vector3dc pos) {
        play(level, new Vec3(pos.x(), pos.y(), pos.z()));
    }

    public void play(Level level, Vec3 pos) {
        if (!level.isClientSide)
            level.playSound(null, pos.x, pos.y, pos.z, event, SoundSource.BLOCKS, 1, 1);
    }

    private String subtitleKey() {
        return id.toLanguageKey("subtitles");
    }

    public static void provideLang(BiConsumer<String, String> consumer) {
        for (CLLSoundEvents sound : values())
            consumer.accept(sound.subtitleKey(), sound.subtitle);
    }

    public static void generate(GatherDataEvent event) {
        var generator = event.getGenerator();
        generator.addProvider(event.includeClient(), new SoundDefinitionsProvider(generator.getPackOutput(),
            CreateLiftLines.MOD_ID, event.getExistingFileHelper()) {
            @Override
            public void registerSounds() {
                for (CLLSoundEvents entry : CLLSoundEvents.values())
                    add(entry.event, definition().subtitle(entry.subtitleKey())
                        .with(sound(entry.source.getLocation(), SoundDefinition.SoundType.EVENT)));
            }
        });
    }
}
