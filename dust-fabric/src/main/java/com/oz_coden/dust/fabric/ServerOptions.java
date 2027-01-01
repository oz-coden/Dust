package com.oz_coden.dust.fabric;

import com.oz_coden.dust.core.FlatSettings;
import com.oz_coden.dust.server.ServerPolicy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Applies a fully parsed policy on the dedicated server thread. */
public final class ServerOptions {
    private static final ServerPolicy DEFAULT = ServerPolicy.parse(List.of());
    private static ServerPolicy current = DEFAULT;
    private static boolean flow;
    private static boolean itemCells;
    private static int mixedLimit = DEFAULT.mixedLimit();
    public static int mixedLimit() { return mixedLimit; }
    private static int minimum = DEFAULT.candidateMinimum();
    static boolean itemCells() { return itemCells; }
    public static boolean flow() { return flow; }
    public static int candidateMinimum() { return minimum; }

    private ServerOptions() {}

    public static ServerPolicy get() { return current; }

    static String describe() {
        return current.describe() + " spaceHits=" + ItemSpace.hits() + " flowHits=" + WaterFlow.hits()
                + " spaceRequests=" + ItemSpace.requests() + " flowRequests=" + WaterFlow.requests()
                + " limitedBatches=" + ChunkSelection.limitedBatches()
                + " localSpaceHits=" + ItemSpace.localHits() + " smallBatches=" + ChunkSelection.smallBatches()
                + " wetSpaceHits=" + ItemSpace.wetHits() + " positionHits=" + WaterFlow.positions()
                + " spreadPositionHits=" + FluidPositions.hits()
                + " drySkips=" + ItemSleep.dryHits() + " floorSkips=" + ItemSleep.floorHits()
                + " itemInvalidations=" + ItemSleep.wakes()
                + " sleeping=" + MachineSleep.count() + " parked=" + MachineSleep.parked()
                + " resumed=" + MachineSleep.resumed() + " recipeHits=" + FabricRecipes.hits()
                + " gridHits=" + FabricRecipes.gridHits() + " cookingHits=" + FabricRecipes.cookingHits()
                + TerrainSender.report() + RevisitCache.report() + " xpScansSkipped=" + OrbRest.skipped()
                + " xpGround=" + OrbRest.grounded() + " dropQueries=" + DropIndex.queries()
                + " filtered=" + (DropIndex.examined() - DropIndex.selected())
                + " pileMerges=" + DropPile.merged() + " virtualTransfers=" + HopperRoute.reused();
    }
    static ServerPolicy parse(List<String> lines) { return ServerPolicy.parse(lines); }

    private static void clearCaches() {
        RevisitCache.clear();
        LeafBudget.clear();
        FabricRecipes.reset();
        TerrainSender.clear();
        OrbRest.reset();
        DropIndex.reset();
        DropPile.reset();
        HopperRoute.reset();
        WaterFlow.reset();
        ItemSpace.reset();
    }

    static void reset() {
        ServerFeatures.configure(DEFAULT);
        clearCaches();
        MachineSleep.clear();
        flow = false;
        FluidPositions.configure(false);
        ItemSleep.configure(false);
        itemCells = false;
        mixedLimit = DEFAULT.mixedLimit();
        minimum = DEFAULT.candidateMinimum();
        current = DEFAULT;
    }

    static List<String> read(Path dir) throws IOException {
        var yaml = dir.resolve("dust.yml");
        var legacy = dir.resolve("dust.properties");
        if (!Files.notExists(yaml)) {
            if (!Files.notExists(legacy)) throw new IllegalArgumentException("Keep either dust.yml or dust.properties");
            return FlatSettings.yaml(Files.readAllLines(yaml));
        }
        // An existing file, even a partial one, retains the original vanilla baseline.
        return Files.notExists(legacy) ? List.of("preset=optimized") : Files.readAllLines(legacy);
    }

    static boolean load() {
        try {
            apply(read(FabricLoader.getInstance().getConfigDir()));
        } catch (IOException | IllegalArgumentException error) {
            System.getLogger("Dust").log(System.Logger.Level.ERROR, "Cannot load server settings: " + error.getMessage());
            return false;
        }
        return true;
    }

    static void apply(List<String> lines) {
        var next = parse(lines);
        ServerFeatures.configure(next);
        clearCaches();
        var hooks = HookSwitches.plan();
        flow = next.items().flowCache() && hooks.available("flow");
        FluidPositions.configure(next.terrain().fluidPositions() && hooks.available("fluids"));
        ItemSleep.configure(next.items().sleep() && hooks.available("itemSleep"));
        itemCells = (next.items().cellCache() || next.items().water()) && hooks.available("sectionStamp");
        mixedLimit = next.mixedLimit();
        minimum = next.candidateMinimum();
        MachineSleep.configure(next.machines());
        current = next;
    }
}
