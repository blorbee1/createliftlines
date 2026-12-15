package com.blorbee.liftlines.mixin;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.registry.CLLCreativeTab;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.simulated_team.simulated.mixin.accessor.CreativeModeInventoryScreenAccessor;
import dev.simulated_team.simulated.mixin.accessor.CreativeModeInventoryScreenSelectedTabAccessor;
import dev.simulated_team.simulated.registrate.simulated_tab.SimulatedCreativeTab;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin {
    private static final ResourceLocation BANNER = CreateLiftLines.path("banner");
    private static final int BANNER_TITLE_BACKGROUND = 0xaa142d3c;
    private static final int BANNER_TITLE_SHADOW = 0xff4382a1;
    private static final int BANNER_TITLE_COLOR = 0xffc4edfa;

    @Inject(method = "render", at = @At("TAIL"))
    private void liftlines$renderBanner(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        boolean visible = CreativeModeInventoryScreenSelectedTabAccessor.simulated$getSelectedTab() == CLLCreativeTab.LIFT_LINES.get() && SimulatedCreativeTab.CURRENT_ROW == 0;
        CreativeModeInventoryScreenAccessor screen = (CreativeModeInventoryScreenAccessor) this;
        int x = screen.getLeftPos() + 8;
        int y = screen.getTopPos() + 17;
        boolean hovered = visible && mouseX >= x && mouseX < x + 162 && mouseY >= y && mouseY < y + 18;
        SimulatedCreativeTab.setPlaying(BANNER, hovered);
        if (!visible)
            return;

        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        int textX = x + 5;

        Component title = Component.translatable("itemGroup.section.liftlines");
        graphics.blitSprite(BANNER, x, y, 162, 18);
        graphics.fill(x + 2, y + 2, textX + 3 + net.minecraft.client.Minecraft.getInstance().font.width(title), y + 16, BANNER_TITLE_BACKGROUND);
        SimulatedCreativeTab.drawAuraText(graphics, title, BANNER_TITLE_SHADOW, BANNER_TITLE_COLOR, textX, y + 5);
        RenderSystem.disableDepthTest();
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void liftlines$pauseBanner(CallbackInfo ci) {
        SimulatedCreativeTab.setPlaying(BANNER, false);
    }
}
