package dev.chysalis.unfurl.client;

import dev.chysalis.unfurl.UnfurlHooks;
import net.fabricmc.api.ClientModInitializer;

public final class UnfurlClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PieceModel.register();
        FrameOverlay.init();
        UnfurlHooks.openBench = pos -> dev.chysalis.client.ClientCompat.openScreen(new BenchScreen(pos));
    }
}
