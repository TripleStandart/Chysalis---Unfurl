package dev.chysalis.unfurl.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public final class UnfurlNetworking {
    private UnfurlNetworking() {}

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(BenchPayload.TYPE, BenchPayload.CODEC);
        // Fabric runs global receivers on the server thread.
        ServerPlayNetworking.registerGlobalReceiver(BenchPayload.TYPE,
                (payload, context) -> dev.chysalis.api.ChysalisApi.runGuarded(context.player(), payload.pos(),
                        () -> BenchOps.handle(context.player(), payload)));
    }
}
