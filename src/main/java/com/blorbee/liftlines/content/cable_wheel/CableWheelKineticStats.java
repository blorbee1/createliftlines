package com.blorbee.liftlines.content.cable_wheel;

import com.simibubi.create.content.equipment.goggles.GogglesItem;
import com.simibubi.create.foundation.item.KineticStats;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public class CableWheelKineticStats extends KineticStats {
    public CableWheelKineticStats(Block block) {
        super(block);
    }

    @Override
    public void modify(ItemTooltipEvent context) {
        int previousSize = context.getToolTip().size();
        super.modify(context);

        if (context.getToolTip().size() > previousSize && GogglesItem.isWearingGoggles(context.getEntity())) {
            int last = context.getToolTip().size() - 1;
            Component line = context.getToolTip().get(last);
            context.getToolTip().set(last, line.copy().append(Component.translatable("liftlines.tooltip.load_factor")));
        }
    }
}
