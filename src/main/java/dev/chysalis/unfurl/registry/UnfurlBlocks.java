package dev.chysalis.unfurl.registry;

import dev.chysalis.unfurl.Unfurl;
import dev.chysalis.unfurl.block.ChiseledBedBlock;
import dev.chysalis.unfurl.block.ChiseledDoorBlock;
import dev.chysalis.unfurl.block.ChiseledTrapdoorBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlock;
import dev.chysalis.unfurl.block.JoineryBenchBlockEntity;
import dev.chysalis.unfurl.block.PieceBlockEntity;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Function;

public final class UnfurlBlocks {
    public static final ChiseledDoorBlock DOOR = register("chiseled_door", ChiseledDoorBlock::new,
            piece().pushReaction(PushReaction.DESTROY));
    public static final ChiseledTrapdoorBlock TRAPDOOR = register("chiseled_trapdoor", ChiseledTrapdoorBlock::new,
            piece());
    public static final ChiseledBedBlock BED = register("chiseled_bed", ChiseledBedBlock::new,
            piece().pushReaction(PushReaction.DESTROY));

    public static final JoineryBenchBlock BENCH = register("joinery_bench", JoineryBenchBlock::new,
            BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD));

    public static final BlockEntityType<PieceBlockEntity> PIECE_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, Unfurl.id("piece"),
            FabricBlockEntityTypeBuilder.create(PieceBlockEntity::new, DOOR, TRAPDOOR, BED).build());

    public static final BlockEntityType<JoineryBenchBlockEntity> BENCH_ENTITY = Registry.register(
            BuiltInRegistries.BLOCK_ENTITY_TYPE, Unfurl.id("joinery_bench"),
            FabricBlockEntityTypeBuilder.create(JoineryBenchBlockEntity::new, BENCH).build());

    private UnfurlBlocks() {}

    /** Wood-like defaults; the real look and the mining speed come from the design's materials. */
    private static BlockBehaviour.Properties piece() {
        return BlockBehaviour.Properties.of()
                .strength(2.0f, 3.0f)
                .sound(SoundType.WOOD)
                .noOcclusion()
                .dynamicShape();
    }

    private static <T extends Block> T register(String name, Function<BlockBehaviour.Properties, T> factory,
                                                BlockBehaviour.Properties props) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Unfurl.id(name));
        return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
    }

    public static void init() {}
}
