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
    public static final DesignBlockItem FENCE_GATE = register("chiseled_fence_gate",
            p -> new DesignBlockItem(UnfurlBlocks.FENCE_GATE, p), new Item.Properties().stacksTo(16).useBlockDescriptionPrefix());
    public static final DesignBlockItem BUTTON = register("chiseled_button",
            p -> new DesignBlockItem(UnfurlBlocks.BUTTON, p), new Item.Properties().stacksTo(64).useBlockDescriptionPrefix());
    public static final DesignBlockItem LEVER = register("chiseled_lever",
            p -> new DesignBlockItem(UnfurlBlocks.LEVER, p), new Item.Properties().stacksTo(64).useBlockDescriptionPrefix());
    public static final DesignBlockItem PRESSURE_PLATE = register("chiseled_pressure_plate",
            p -> new DesignBlockItem(UnfurlBlocks.PRESSURE_PLATE, p), new Item.Properties().stacksTo(64).useBlockDescriptionPrefix());
    public static final DesignBlockItem LADDER = register("chiseled_ladder",
            p -> new DesignBlockItem(UnfurlBlocks.LADDER, p), new Item.Properties().stacksTo(64).useBlockDescriptionPrefix());
    public static final DesignBlockItem WINDOW = register("chiseled_window",
            p -> new DesignBlockItem(UnfurlBlocks.WINDOW, p), new Item.Properties().stacksTo(16).useBlockDescriptionPrefix());
    public static final DesignBlockItem SLIDING_DOOR = register("chiseled_sliding_door",
            p -> new DesignBlockItem(UnfurlBlocks.SLIDING_DOOR, p), new Item.Properties().stacksTo(16).useBlockDescriptionPrefix());
    public static final DesignBlockItem CONTRAPTION = register("chiseled_contraption",
            p -> new DesignBlockItem(UnfurlBlocks.CONTRAPTION, p), new Item.Properties().stacksTo(16).useBlockDescriptionPrefix());
    public static final BlockItem BENCH = register("joinery_bench",
            p -> new BlockItem(UnfurlBlocks.BENCH, p), new Item.Properties().useBlockDescriptionPrefix());

    private UnfurlItems() {}

    public static Item forKind(PieceKind kind) {
        return switch (kind) {
            case DOOR -> DOOR;
            case TRAPDOOR -> TRAPDOOR;
            case BED -> BED;
            case FENCE_GATE -> FENCE_GATE;
            case BUTTON -> BUTTON;
            case LEVER -> LEVER;
            case PRESSURE_PLATE -> PRESSURE_PLATE;
            case LADDER -> LADDER;
            case WINDOW -> WINDOW;
            case SLIDING_DOOR -> SLIDING_DOOR;
            case CONTRAPTION -> CONTRAPTION;
        };
    }

    private static <T extends Item> T register(String name, Function<Item.Properties, T> factory, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, Unfurl.id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
    }

    public static void init() {}
}
