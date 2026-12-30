package com.oz_coden.dust.fabric;

import com.oz_coden.dust.server.ServerPolicy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Applies a fully parsed policy on the dedicated server thread. */
public final class ServerOptions {
    private static final ServerPolicy DEFAULT = ServerPolicy.parse(List.of());
    private static ServerPolicy current = DEFAULT;

    private ServerOptions() {}

    public static ServerPolicy get() { return current; }
    static String describe() { return current.describe(); }
    static ServerPolicy parse(List<String> lines) { return ServerPolicy.parse(lines); }

    static void reset() {
        RevisitCache.clear();
        current = DEFAULT;
    }

    static boolean load() {
        var file = FabricLoader.getInstance().getConfigDir().resolve("dust.properties");
        try {
            apply(Files.readAllLines(file));
        } catch (NoSuchFileException absent) {
            apply(List.of());
        } catch (IOException | IllegalArgumentException error) {
            System.getLogger("Dust").log(System.Logger.Level.ERROR, "Cannot load " + file + ": " + error.getMessage());
            return false;
        }
        return true;
    }

    static void apply(List<String> lines) {
        var next = parse(lines);
        DustServer.configure(next);
        RevisitCache.clear();
        current = next;
    }
}
