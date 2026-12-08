package com.blorbee.liftlines.mixin;

import com.blorbee.liftlines.registry.CLLCreativeTab;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;

@Mixin(CreativeModeTab.class)
public abstract class CreativeModeTabMixin {
    @Shadow private Collection<ItemStack> displayItems;

    @Inject(method = "buildContents", at = @At("TAIL"))
    private void liftlines$addBannerRow(CreativeModeTab.ItemDisplayParameters parameters, CallbackInfo ci) {
        if ((Object) this != CLLCreativeTab.LIFT_LINES.get())
            return;

        Collection<ItemStack> items = new ArrayList<>(Collections.nCopies(9, ItemStack.EMPTY));
        items.addAll(displayItems);
        displayItems = items;
    }
}
