package dev.chysalis.unfurl.registry;

import dev.chysalis.unfurl.Unfurl;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public final class UnfurlTab {
    public static final ResourceKey<CreativeModeTab> KEY =
            ResourceKey.create(Registries.CREATIVE_MODE_TAB, Unfurl.id("main"));

    private UnfurlTab() {}

    public static void init() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, KEY, FabricCreativeModeTab.builder()
                .title(Component.translatable("itemGroup.unfurl"))
                .icon(() -> new ItemStack(UnfurlItems.BENCH))
                .displayItems((params, output) -> {
                    output.accept(UnfurlItems.BENCH);
                    for (var d : SampleDesigns.all()) output.accept(dev.chysalis.unfurl.block.Pieces.stackOf(d));
                })
                .build());
    }
}
