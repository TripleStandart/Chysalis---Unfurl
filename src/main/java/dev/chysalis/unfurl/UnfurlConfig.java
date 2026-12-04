package dev.chysalis.unfurl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.chysalis.unfurl.design.Size;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/unfurl.json. Read once at start-up; a missing or broken file is (re)written with the defaults.
 *
 * <ul>
 *   <li>{@code max_frame_size}: largest contraption frame per axis, in blocks (1..16, default 4). Bigger
 *       frames mean bigger pieces to sync, mesh and tween.</li>
 * </ul>
 */
public final class UnfurlConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int DEFAULT_MAX_FRAME = 4;

    private static int maxFrameSize = DEFAULT_MAX_FRAME;

    private UnfurlConfig() {}

    public static int maxFrameSize() {
        return maxFrameSize;
    }

    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("unfurl.json");
        JsonObject o = null;
        try {
            if (Files.exists(file)) o = GSON.fromJson(Files.readString(file), JsonObject.class);
        } catch (IOException | RuntimeException e) {
            Unfurl.LOG.warn("Unfurl: can't read {}, using defaults", file, e);
        }
        boolean write = o == null;
        if (o == null) o = new JsonObject();
        if (o.has("max_frame_size") && o.get("max_frame_size").isJsonPrimitive()) {
            maxFrameSize = Math.max(1, Math.min(Size.MAX, o.get("max_frame_size").getAsInt()));
        } else {
            maxFrameSize = DEFAULT_MAX_FRAME;
            write = true;
        }
        if (write) {
            o.addProperty("max_frame_size", maxFrameSize);
            try {
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(o));
            } catch (IOException e) {
                Unfurl.LOG.warn("Unfurl: can't write {}", file, e);
            }
        }
    }
}
