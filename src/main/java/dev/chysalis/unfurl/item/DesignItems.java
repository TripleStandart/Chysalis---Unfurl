package dev.chysalis.unfurl.item;

import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.registry.UnfurlComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Name and tooltip of design items ("Chiseled Oak Door", bits per material). */
final class DesignItems {
    private DesignItems() {}

    static Component name(ItemStack stack, String key, Component fallback) {
        Design d = stack.get(UnfurlComponents.DESIGN);
        BlockState main = d == null ? null : d.mainMaterial();
        return main == null ? fallback : Component.translatable(key + ".named", main.getBlock().getName());
    }

    static void tooltip(ItemStack stack, Consumer<Component> tooltip) {
        Design d = stack.get(UnfurlComponents.DESIGN);
        if (d == null) {
            tooltip.accept(Component.translatable("item.unfurl.design.none").withStyle(ChatFormatting.RED));
            return;
        }
        Map<BlockState, Integer> counts = d.value();
        tooltip.accept(Component.translatable("item.unfurl.design.bits", d.bitCount(), counts.size())
                .withStyle(ChatFormatting.DARK_GRAY));
        if (d.animated()) {
            tooltip.accept(Component.translatable("item.unfurl.design.anim", d.animation().states(), d.frameCount())
                    .withStyle(ChatFormatting.AQUA));
        }
        {
            var m = d.motion();
            String ends = m.easeIn() && m.easeOut() ? " in-out" : m.easeIn() ? " in" : m.easeOut() ? " out" : "";
            Component curve = m.easing() == dev.chysalis.unfurl.design.Easing.LINEAR || ends.isEmpty()
                    ? Component.translatable("unfurl.easing.linear")
                    : Component.translatable("unfurl.easing." + m.easing().id()).append(ends);
            tooltip.accept(Component.translatable("item.unfurl.design.motion",
                    Component.translatable(m.smooth() ? "unfurl.motion.smooth" : "unfurl.motion.frames"), curve)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        List<Map.Entry<BlockState, Integer>> order = new ArrayList<>(counts.entrySet());
        order.sort((a, b) -> b.getValue() - a.getValue());
        int shown = 0;
        for (var e : order) {
            if (shown++ >= 6) {
                tooltip.accept(Component.translatable("item.unfurl.design.more", order.size() - 6).withStyle(ChatFormatting.DARK_GRAY));
                break;
            }
            tooltip.accept(Component.translatable("item.unfurl.design.line", e.getValue(), e.getKey().getBlock().getName())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
