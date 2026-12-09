package com.blorbee.liftlines.content.cable_wheel;

import com.simibubi.create.foundation.utility.CreateLang;
import net.createmod.catnip.data.Pair;
import net.createmod.catnip.outliner.Outliner;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

public class CableWheelBlockItem extends BlockItem {
    public CableWheelBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        InteractionResult result = super.place(context);
        if (result != InteractionResult.FAIL)
            return result;

        Direction face = context.getClickedFace();
        if (face.getAxis() != Direction.Axis.Y)
            result = super.place(BlockPlaceContext.at(context, context.getClickedPos().relative(face), face));
        if (result == InteractionResult.FAIL && context.getLevel().isClientSide())
            CatnipServices.PLATFORM.executeOnClientOnly(() -> () -> showBounds(context));

        return result;
    }

    @OnlyIn(Dist.CLIENT)
    private static void showBounds(BlockPlaceContext context) {
        if (!(context.getPlayer() instanceof LocalPlayer player))
            return;

        BlockPos pos = context.getClickedPos();
        Outliner.getInstance().showAABB(Pair.of("liftlines_cable_wheel", pos), new AABB(pos)
                .inflate(((CableWheelBlock) ((CableWheelBlockItem) context.getItemInHand().getItem()).getBlock()).getFootprintRadius())
                .deflate(0, 1, 0))
            .colored(0xFFff5d6c);

        CreateLang.translate("large_water_wheel.not_enough_space").color(0xFFff5d6c).sendStatus(player);
    }
}
