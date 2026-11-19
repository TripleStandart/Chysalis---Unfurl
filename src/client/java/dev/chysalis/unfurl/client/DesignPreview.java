package dev.chysalis.unfurl.client;

import dev.chysalis.api.client.ChysalisRender;
import dev.chysalis.unfurl.Unfurl;
import dev.chysalis.unfurl.design.Design;
import dev.chysalis.unfurl.design.Orient;
import dev.chysalis.unfurl.registry.UnfurlComponents;
import dev.chysalis.voxel.VoxelGrid;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * 3D icons for design items through Chysalis' item preview API: the item JSONs use special model type
 * {@code chysalis:addon} with source {@code unfurl:design}. The design is shown as if built facing north;
 * Chysalis scales it to the icon and follows its rotating / still / flat setting.
 */
public final class DesignPreview {
    private DesignPreview() {}

    public static void register() {
        ChysalisRender.registerItemPreview(Unfurl.id("design"), new ChysalisRender.ItemPreview() {
            @Override
            public Object key(ItemStack stack) {
                return stack.get(UnfurlComponents.DESIGN); // a record of grids: value equals
            }

            @Override
            public List<ChysalisRender.Cell> cells(Object key) {
                Design d = (Design) key;
                List<ChysalisRender.Cell> out = new ArrayList<>();
                for (int i = 0; i < d.kind().width; i++)
                    for (int j = 0; j < d.kind().height; j++)
                        for (int k = 0; k < d.kind().depth; k++) {
                            VoxelGrid<BlockState> g = d.cell(i, j, k);
                            int[] o = Orient.cellOffset(i, j, k, Orient.NORTH);
                            out.add(new ChysalisRender.Cell(VoxelGrid.of(g.palette(), Orient.toWorld(g.raw(), Orient.NORTH)),
                                    o[0], o[1], o[2]));
                        }
                return out;
            }
        });
    }
}
