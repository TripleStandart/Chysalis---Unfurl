package dev.chysalis.unfurl.registry;

import dev.chysalis.unfurl.Unfurl;
import dev.chysalis.unfurl.design.PieceKind;
import dev.chysalis.unfurl.item.DesignBlockItem;
import dev.chysalis.unfurl.item.DesignDoorItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

import java.util.function.Function;

public final class UnfurlItems {
    public static final DesignDoorItem DOOR = register("chiseled_door",
            p -> new DesignDoorItem(UnfurlBlocks.DOOR, p), new Item.Properties().stacksTo(16).useBlockDescriptionPrefix());
    public static final DesignBlockItem TRAPDOOR = register("chiseled_trapdoor",
            p -> new DesignBlockItem(UnfurlBlocks.TRAPDOOR, p), new Item.Properties().stacksTo(16).useBlockDescriptionPrefix());
    public static final DesignBlockItem BED = register("chiseled_bed",
            p -> new DesignBlockItem(UnfurlBlocks.BED, p), new Item.Properties().stacksTo(1).useBlockDescriptionPrefix());
    public static final BlockItem BENCH = register("joinery_bench",
            p -> new BlockItem(UnfurlBlocks.BENCH, p), new Item.Properties().useBlockDescriptionPrefix());

    private UnfurlItems() {}

    public static Item forKind(PieceKind kind) {
        return switch (kind) {
            case DOOR -> DOOR;
            case TRAPDOOR -> TRAPDOOR;
            case BED -> BED;
        };
    }

    private static <T extends Item> T register(String name, Function<Item.Properties, T> factory, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Unfurl.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
    }

    public static void init() {}
}
