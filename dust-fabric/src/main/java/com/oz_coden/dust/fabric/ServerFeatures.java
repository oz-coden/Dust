package com.oz_coden.dust.fabric;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.oz_coden.dust.server.FeatureTrial;
import com.oz_coden.dust.server.ServerFeature;
import com.oz_coden.dust.server.ServerFeature.Mode;
import com.oz_coden.dust.server.ServerPolicy;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** Bind the portable feature catalogue to dedicated server controls once, outside the tick path. */
final class ServerFeatures {
    private record Control(Consumer<Mode> start, Runnable clear, Supplier<String> mode, Supplier<String> counters) {
        Control(FeatureTrial trial) {
            this(trial::start, trial::clear, trial::modeName, trial::counters);
        }
    }

    private static Control bind(ServerFeature feature) {
        return switch (feature) {
            case SELECTION -> new Control(ChunkSelection::start, ChunkSelection::clear,
                    ChunkSelection::modeName, ChunkSelection::counters);
            case LOADS -> new Control(ChunkLoads::start, ChunkLoads::clear,
                    ChunkLoads::modeName, ChunkLoads::counters);
            case BIOMES -> new Control(BiomeUpscale::start, BiomeUpscale::clear,
                    BiomeUpscale::modeName, BiomeUpscale::counters);
            case NOISE -> new Control(TerrainNoise::start, TerrainNoise::clear,
                    TerrainNoise::modeName, TerrainNoise::counters);
            case PALETTES -> new Control(SavePalettes::start, SavePalettes::clear,
                    SavePalettes::modeName, SavePalettes::counters);
            case BLEND -> new Control(StructureBlend::start, StructureBlend::clear,
                    StructureBlend::modeName, StructureBlend::counters);
            case RANGES -> new Control(ChunkRanges::start, ChunkRanges::clear,
                    ChunkRanges::modeName, ChunkRanges::counters);
            case UNIFORM -> new Control(UniformPacking::start, UniformPacking::clear,
                    UniformPacking::modeName, UniformPacking::counters);
            case PACING -> new Control(SavePacing::start, SavePacing::clear,
                    SavePacing::modeName, SavePacing::counters);
            case NAVIGATION -> new Control(FeatureTrial.NAVIGATION);
            case ORES -> new Control(FeatureTrial.ORES);
            case PACKING -> new Control(FeatureTrial.PACKING);
            case PATHS -> new Control(FeatureTrial.PATHS);
            case WALK -> new Control(FeatureTrial.WALK);
            case GOALS -> new Control(FeatureTrial.GOALS);
            case CONTACTS -> new Control(FeatureTrial.CONTACTS);
            case COLLISIONS -> new Control(FeatureTrial.COLLISIONS);
            case ITEMS -> new Control(FeatureTrial.ITEMS);
            case CANDIDATES -> new Control(FeatureTrial.CANDIDATES);
            case SLOTS -> new Control(FeatureTrial.SLOTS);
        };
    }

    private static final List<ServerFeatures> ALL = Arrays.stream(ServerFeature.values())
            .map(ServerFeatures::new).toList();
    private final ServerFeature feature;
    private final Control control;
    private final boolean available;

    private ServerFeatures(ServerFeature feature) {
        this.feature = feature;
        this.control = bind(feature);
        this.available = HookSwitches.plan().available(feature.id());
    }

    static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        for (var entry : ALL) {
            var command = Commands.literal(entry.feature.id()).executes(ctx -> entry.run(ctx.getSource(), null));
            for (var mode : entry.feature.modes()) {
                command.then(Commands.literal(mode.label()).executes(ctx -> entry.run(ctx.getSource(), mode)));
            }
            root.then(command);
        }
    }

    private int run(CommandSourceStack source, Mode mode) {
        var prefix = "Dust | " + feature.id() + " ";
        if (!available) {
            source.sendFailure(Component.literal(prefix + "unavailable | check dust-hooks.yml and restart"));
            return 0;
        }
        if (mode != null) control.start.accept(mode);
        source.sendSuccess(() -> Component.literal(prefix + control.mode.get() + " | " + control.counters.get()), false);
        return 1;
    }

    static String status(String monitor) {
        var message = new StringBuilder(monitor);
        for (var entry : ALL) {
            message.append(" | ").append(entry.feature.id()).append('=')
                    .append(entry.available ? entry.control.mode.get() : "unavailable");
        }
        return message.toString();
    }

    static void configure(ServerPolicy policy) {
        for (var entry : ALL) {
            boolean enabled = entry.available && policy.enabled().contains(entry.feature.id());
            entry.control.start.accept(enabled ? Mode.ON : Mode.OFF);
        }
    }

    static void clear() {
        for (var entry : ALL) entry.control.clear.run();
    }
}
