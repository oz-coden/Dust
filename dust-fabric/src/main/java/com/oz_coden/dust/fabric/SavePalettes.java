package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import java.util.Locale;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Two private palette templates live for one SerializableChunkData.write call. */
public final class SavePalettes {
    private enum Mode { OFF, VERIFY, ON }

    private static final class Session {
        final Mode mode;
        final LongAdder checked = new LongAdder();
        final LongAdder reused = new LongAdder();
        final LongAdder mismatches = new LongAdder();
        volatile boolean failed;

        Session(Mode mode) {
            this.mode = mode;
        }

        Mode effective() { return failed ? Mode.OFF : mode; }
    }

    private record Template(Codec<?> codec, Object value, CompoundTag encoded) {}

    private static volatile Session current = new Session(Mode.OFF);
    private final Session session;
    private Template air;
    private Template plains;

    private SavePalettes(Session session) {
        this.session = session;
    }

    public static SavePalettes begin(ChunkStatus status) {
        var session = current;
        if (session.effective() == Mode.OFF || status != ChunkStatus.STRUCTURE_STARTS) return null;
        return new SavePalettes(session);
    }

    public void store(CompoundTag target, String key, Codec<?> codec, Object input, Operation<Void> original) {
        // Only a zero-bit vanilla container has one value for every position.
        if (session.failed || !(input instanceof PalettedContainer<?> palette)
                || input.getClass() != PalettedContainer.class || palette.bitsPerEntry() != 0 || target.contains(key)) {
            original.call(target, key, codec, input);
            return;
        }
        Object value = palette.get(0, 0, 0);
        boolean block = key.equals("block_states") && value == Blocks.AIR.defaultBlockState();
        if (!block && !(key.equals("biomes") && value instanceof Holder.Reference<?> biome
                && Biomes.PLAINS.equals(biome.key()))) {
            original.call(target, key, codec, input);
            return;
        }
        var template = block ? air : plains;
        if (template == null || template.codec != codec || template.value != value) {
            original.call(target, key, codec, input);
            var encoded = target.get(key);
            if (matches(encoded, block ? "minecraft:air" : "minecraft:plains")) {
                var next = new Template(codec, value, ((CompoundTag) encoded).copy());
                if (block) air = next;
                else plains = next;
            }
            return;
        }
        if (session.mode == Mode.VERIFY) {
            original.call(target, key, codec, input);
            session.checked.increment();
            if (!template.encoded.equals(target.get(key))) {
                session.mismatches.increment();
                session.failed = true;
            }
            return;
        }
        target.put(key, template.encoded.copy());
        session.reused.increment();
    }

    // Reject unfamiliar shapes, including any extra fields attached by another codec.
    private static boolean matches(Tag tag, String id) {
        return tag instanceof CompoundTag data && data.size() == 1
                && data.get("palette") instanceof ListTag list && list.size() == 1
                && id.equals(list.getStringOr(0, ""));
    }

    static void clear() {
        current = new Session(current.effective());
    }

    static void enable() { current = new Session(Mode.ON); }

    static void stop() {
        current = new Session(Mode.OFF);
    }

    static String modeName() {
        return current.failed ? "failed" : current.effective().name().toLowerCase(Locale.ROOT);
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        var command = Commands.literal("palettes").executes(ctx -> show(ctx.getSource()));
        for (Mode mode : Mode.values()) {
            command.then(Commands.literal(mode.name().toLowerCase(Locale.ROOT)).executes(ctx -> {
                current = new Session(mode);
                return show(ctx.getSource());
            }));
        }
        return command;
    }

    private static int show(CommandSourceStack source) {
        var session = current;
        source.sendSuccess(() -> Component.literal("Dust | palettes " + session.effective().name().toLowerCase(Locale.ROOT)
                + " | checked=" + session.checked.sum() + " reused=" + session.reused.sum()
                + " mismatches=" + session.mismatches.sum()), false);
        return 1;
    }
}
