package dev.chysalis.unfurl.client;

import dev.chysalis.unfurl.UnfurlHooks;
import net.fabricmc.api.ClientModInitializer;

public final class UnfurlClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        // pieces are drawn by a block entity renderer (instant state changes, swing animation)
        net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
                dev.chysalis.unfurl.registry.UnfurlBlocks.PIECE_ENTITY, PieceRenderer::new);
        FrameOverlay.init();
        BenchKnobs.init();
        BenchDrag.init();
        UnfurlHooks.grabSlider = BenchDrag::grab;
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> dev.chysalis.unfurl.block.PieceBlockEntity.CLIENT_POSITIONS.clear());
        UnfurlHooks.openBench = pos -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new BenchScreen(pos));
        DesignPreview.register();
    }
}
