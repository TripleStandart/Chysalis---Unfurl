package dev.chysalis.unfurl;

import dev.chysalis.unfurl.net.UnfurlNetworking;
import dev.chysalis.unfurl.registry.UnfurlBlocks;
import dev.chysalis.unfurl.registry.UnfurlComponents;
import dev.chysalis.unfurl.registry.UnfurlItems;
import dev.chysalis.unfurl.registry.UnfurlTab;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Unfurl: chiseled pieces that do something. A Chysalis add-on: build a door, trapdoor or bed life-size
 * from chiseled blocks on a Joinery Bench and it becomes a working one.
 */
public final class Unfurl implements ModInitializer {
    public static final String MOD_ID = "unfurl";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        UnfurlComponents.init();
        UnfurlBlocks.init();
        UnfurlItems.init();
        UnfurlTab.init();
        UnfurlNetworking.init();
        SmokeTest.register();
        // the Bitcrusher turns design items back into the bits they are worth
        for (var item : java.util.List.of(dev.chysalis.unfurl.registry.UnfurlItems.DOOR, dev.chysalis.unfurl.registry.UnfurlItems.TRAPDOOR,
                dev.chysalis.unfurl.registry.UnfurlItems.BED)) {
            dev.chysalis.api.ChysalisApi.registerBitSource(item, stack -> {
                var d = stack.get(dev.chysalis.unfurl.registry.UnfurlComponents.DESIGN);
                return d == null ? null : d.value();
            });
        }
        LOG.info("Unfurl loaded");
    }
}
