package dev.chysalis.unfurl.item;

import dev.chysalis.unfurl.registry.UnfurlComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

import java.util.function.Consumer;

/** Chiseled door item (two blocks high, like vanilla doors). The design travels in the unfurl:design component. */
public class DesignDoorItem extends DoubleHighBlockItem {
    public DesignDoorItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Without a design the block would be invisible: refuse. */
    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (context.getItemInHand().get(UnfurlComponents.DESIGN) == null) return InteractionResult.FAIL;
        return super.place(context);
    }

    @Override
    public Component getName(ItemStack stack) {
        return DesignItems.name(stack, "item.unfurl.chiseled_" + ((dev.chysalis.unfurl.block.PieceBlock) getBlock()).kind().id(), super.getName(stack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        DesignItems.tooltip(stack, tooltip);
    }
}
