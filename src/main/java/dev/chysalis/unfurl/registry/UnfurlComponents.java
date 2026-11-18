package dev.chysalis.unfurl.registry;

import dev.chysalis.unfurl.Unfurl;
import dev.chysalis.unfurl.design.Design;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

public final class UnfurlComponents {
    /** The chiseled design carried by a door / trapdoor / bed item. Immutable. */
    public static final DataComponentType<Design> DESIGN = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE, Unfurl.id("design"),
            DataComponentType.<Design>builder()
                    .persistent(Design.CODEC)
                    .networkSynchronized(Design.STREAM_CODEC)
                    .build());

    private UnfurlComponents() {}

    public static void init() {}
}
