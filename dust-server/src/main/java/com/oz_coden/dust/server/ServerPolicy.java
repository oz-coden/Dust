package com.oz_coden.dust.server;

import java.util.List;
import java.util.Set;

/** Immutable server-thread policy. Validate the entire file before changing any switch. */
public record ServerPolicy(String preset, String priority, Set<String> enabled, Hopper hopper, Routing routing,
                           Watching watching, Mobs mobs, Decor decor, Experience experience, Drops drops,
                           Items items, Machines machines, Terrain terrain, Packets packets, Network network,
                           Recipes recipes) {
    public record Hopper(int interval, int amount, int idle, int chestAmount, boolean wake, int linkAmount,
            int intake) {}
    public record Routing(boolean route, boolean routeCache, boolean autoWatch, int routeLimit,
            boolean crossChunks, int relayIdle, boolean virtualRoute) {}
    public record Watching(boolean watchSources, boolean watchFull, boolean watchMachines,
            boolean storageSleep) {}
    public record Mobs(int passenger, int confined, int distant, int push, int range, int inactive, int repath,
            boolean memories) {}
    public record Decor(int frames, int paintings, int stands, int mapEvery, boolean mapWake, boolean mapAuto) {}
    public record Experience(boolean xpGroup, boolean restOrbs, boolean combineXp, boolean groundXp) {}
    public record Drops(boolean dropFilter, int dropRange, boolean adaptiveDrops, boolean indexDrops,
            boolean gridDrops, boolean autoIndex, boolean pileDrops, boolean fitDrops, int wetMerge) {}
    public record Items(int candidateMinimum, boolean cellCache, boolean water, boolean flowCache, int minimum, boolean sleep) {}
    public record Machines(boolean furnace, boolean brewing, boolean crafter, boolean shulker,
            boolean eventSleep, boolean detach, boolean local) {}
    public record Terrain(boolean revisit, boolean crops, boolean fastLeaves, int leafBudget, boolean distance,
            boolean spread, int batchSize, boolean fluidPositions) {}
    public record Packets(boolean sharePackets, int packetEntries, int packetKiB, boolean samplePackets,
            boolean sectionSharing) {}
    public record Network(int terrainMiB, boolean automaticHistory, int initialMiB, int sendLimit) {
        public Network(int terrainMiB, boolean automaticHistory, int initialMiB) {
            this(terrainMiB, automaticHistory, initialMiB, 0);
        }
    }
    public record Recipes(boolean singleRecipes, boolean gridRecipes, boolean cooking) {}

    public static final Set<String> FEATURES = java.util.Arrays.stream(ServerFeature.values())
            .map(ServerFeature::id).collect(java.util.stream.Collectors.toUnmodifiableSet());

    public ServerPolicy {
        enabled = Set.copyOf(enabled);
    }

    // Keep the original flat accessors for existing adapters. New code consumes the domain records.
    public int interval() { return hopper.interval(); }
    public int amount() { return hopper.amount(); }
    public int idle() { return hopper.idle(); }
    public int passenger() { return mobs.passenger(); }
    public int confined() { return mobs.confined(); }
    public boolean crops() { return terrain.crops(); }
    public int chestAmount() { return hopper.chestAmount(); }
    public boolean wake() { return hopper.wake(); }
    public int distant() { return mobs.distant(); }
    public int push() { return mobs.push(); }
    public int frames() { return decor.frames(); }
    public int paintings() { return decor.paintings(); }
    public int stands() { return decor.stands(); }
    public boolean revisit() { return terrain.revisit(); }
    public boolean xpGroup() { return experience.xpGroup(); }
    public boolean dropFilter() { return drops.dropFilter(); }
    public int dropRange() { return drops.dropRange(); }
    public boolean sharePackets() { return packets.sharePackets(); }
    public int packetEntries() { return packets.packetEntries(); }
    public int packetKiB() { return packets.packetKiB(); }
    public boolean adaptiveDrops() { return drops.adaptiveDrops(); }
    public boolean restOrbs() { return experience.restOrbs(); }
    public boolean samplePackets() { return packets.samplePackets(); }
    public boolean watchSources() { return watching.watchSources(); }
    public boolean watchFull() { return watching.watchFull(); }
    public boolean watchMachines() { return watching.watchMachines(); }
    public boolean combineXp() { return experience.combineXp(); }
    public int linkAmount() { return hopper.linkAmount(); }
    public int intake() { return hopper.intake(); }
    public boolean route() { return routing.route(); }
    public boolean routeCache() { return routing.routeCache(); }
    public boolean autoWatch() { return routing.autoWatch(); }
    public boolean indexDrops() { return drops.indexDrops(); }
    public boolean gridDrops() { return drops.gridDrops(); }
    public boolean sectionSharing() { return packets.sectionSharing(); }
    public boolean groundXp() { return experience.groundXp(); }
    public int routeLimit() { return routing.routeLimit(); }
    public boolean crossChunks() { return routing.crossChunks(); }
    public int relayIdle() { return routing.relayIdle(); }
    public boolean storageSleep() { return watching.storageSleep(); }
    public boolean autoIndex() { return drops.autoIndex(); }
    public boolean pileDrops() { return drops.pileDrops(); }
    public boolean fitDrops() { return drops.fitDrops(); }
    public boolean virtualRoute() { return routing.virtualRoute(); }
    public int mapEvery() { return decor.mapEvery(); }
    public boolean fastLeaves() { return terrain.fastLeaves(); }
    public int leafBudget() { return terrain.leafBudget(); }
    public int candidateMinimum() { return items.candidateMinimum(); }
    public boolean singleRecipes() { return recipes.singleRecipes(); }
    public boolean gridRecipes() { return recipes.gridRecipes(); }
    public int terrainMiB() { return network.terrainMiB(); }

    public int mixedLimit() {
        return switch (priority) {
            case "memory" -> 0;
            case "cpu" -> 8;
            default -> 4;
        };
    }

    /** The configured radius is a hard maximum. Never expand sparse pairs. */
    public int effectiveRange(int neighbours) {
        if (!adaptiveDrops() || neighbours >= 12) return dropRange();
        return neighbours < 4 ? 1 : Math.min(3, dropRange());
    }

    public enum Search { SCAN, TYPE, GRID, BOTH }

    /** Automatic selection only uses permitted indexes. Avoid allocating both at once. */
    public Search search(int size, boolean diverse, int occupied) {
        if (!autoIndex()) return indexDrops() ? (gridDrops() ? Search.BOTH : Search.TYPE)
                : gridDrops() ? Search.GRID : Search.SCAN;
        int minimum = switch (priority) {
            case "memory" -> 128;
            case "cpu" -> 32;
            default -> 64;
        };
        if (size < minimum) return Search.SCAN;
        if (diverse && indexDrops()) return Search.TYPE;
        if (gridDrops() && occupied >= 4 && size >= minimum * 2) return Search.GRID;
        return Search.SCAN;
    }

    public String describe() {
        return "Dust | preset=" + preset + " priority=" + priority
                + " hopper=" + interval() + "x" + amount() + " idle=" + idle()
                + " passenger=" + passenger() + " confined=" + confined() + " crops=" + crops()
                + " chestAmount=" + chestAmount() + " wake=" + wake()
                + " distant=" + distant() + " push=" + push()
                + " frames=" + frames() + " paintings=" + paintings()
                + " stands=" + stands() + " revisit=" + revisit() + " xpGroup=" + xpGroup()
                + " drops=" + dropRange() + "x filter=" + dropFilter() + " dedup=" + sharePackets()
                + " adaptiveDrops=" + adaptiveDrops() + " xpRest=" + restOrbs() + " sample=" + samplePackets()
                + " sources=" + watchSources() + " full=" + watchFull() + " machines=" + watchMachines() + " combineXp=" + combineXp()
                + " link=" + linkAmount() + " intake=" + intake() + " route=" + route() + " routeCache=" + routeCache()
                + " autoWatch=" + autoWatch() + " index=" + indexDrops() + " grid=" + gridDrops()
                + " sections=" + sectionSharing() + " groundXp=" + groundXp()
                + " routeLimit=" + routeLimit() + " crossChunks=" + crossChunks() + " relayIdle=" + relayIdle()
                + " storageSleep=" + storageSleep() + " autoIndex=" + autoIndex()
                + " pile=" + pileDrops() + " fit=" + fitDrops() + " virtual=" + virtualRoute()
                + " mapEvery=" + mapEvery() + " fastLeaves=" + fastLeaves()
                + " leafBudget=" + leafBudget() + " candidateMin=" + candidateMinimum()
                + " singleRecipes=" + singleRecipes() + " gridRecipes=" + gridRecipes() + " terrainMiB=" + terrainMiB()
                + " " + items + " " + machines + " " + mobs + " " + decor
                + " " + terrain + " " + network + " " + recipes + " " + drops + " limits=" + packetEntries() + "/" + packetKiB() + "KiB"
                + " requestedFeatures=" + enabled.stream().sorted().toList();
    }

    public static ServerPolicy parse(List<String> lines) {
        return new ServerSettings(lines).policy();
    }
}
