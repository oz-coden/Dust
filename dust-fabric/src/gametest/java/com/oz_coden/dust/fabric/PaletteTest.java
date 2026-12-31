package com.oz_coden.dust.fabric;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.function.UnaryOperator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;

final class PaletteTest {
    private static final String KEY = "block_states";

    private PaletteTest() {}

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var first = ChunkStatus.STRUCTURE_STARTS;
        var factory = test.getLevel().palettedContainerFactory();
        var air = factory.createForBlockStates();
        var codec = factory.blockStatesContainerCodec();
        var expected = new CompoundTag();
        expected.store(KEY, codec, air);
        Operation<Void> encode = args -> {
            ((CompoundTag) args[0]).store(KEY, codec, air);
            return null;
        };
        Operation<Void> hit = args -> { throw new AssertionError("Missed repeated air"); };
        Operation<Void> changed = args -> {
            ((CompoundTag) args[0]).putString(KEY, "different");
            return null;
        };
        test.assertTrue(SavePalettes.begin(first) == null, "Palette reuse enabled at startup");
        try {
            command.apply("palettes on");
            test.assertTrue(SavePalettes.begin(ChunkStatus.FULL) == null, "Full chunk entered shortcut");
            var scope = SavePalettes.begin(first);
            var original = new CompoundTag();
            scope.store(original, KEY, codec, air, encode);
            original.getCompound(KEY).orElseThrow().remove("palette");
            var copy = new CompoundTag();
            scope.store(copy, KEY, codec, air.copy(), hit);
            test.assertTrue(expected.equals(copy), "First section escaped into the cache");
            copy.getCompound(KEY).orElseThrow().remove("palette");
            var other = new CompoundTag();
            scope.store(other, KEY, codec, air, hit);
            test.assertTrue(expected.equals(other), "Reused sections share mutable tags");

            // The first cell stays air. Sampling it alone would lose the gold block.
            var mixed = air.copy();
            mixed.set(15, 15, 15, Blocks.GOLD_BLOCK.defaultBlockState());
            var actual = new CompoundTag();
            scope.store(actual, KEY, codec, mixed, args -> {
                ((CompoundTag) args[0]).store(KEY, codec, mixed);
                return null;
            });
            var mixedExpected = new CompoundTag();
            mixedExpected.store(KEY, codec, mixed);
            test.assertTrue(mixedExpected.equals(actual) && !expected.equals(actual), "Mixed palette lost data");
            var fresh = new CompoundTag();
            SavePalettes.begin(first).store(fresh, KEY, codec, air, changed);
            test.assertTrue(fresh.getStringOr(KEY, "").equals("different"), "Template leaked across saves");
            command.apply("palettes verify");
            var verify = SavePalettes.begin(first);
            verify.store(new CompoundTag(), KEY, codec, air, encode);
            var mismatch = new CompoundTag();
            verify.store(mismatch, KEY, codec, air, changed);
            test.assertTrue(mismatch.getStringOr(KEY, "").equals("different"), "Verification changed the output");
            test.assertTrue(command.apply("palettes").contains("palettes failed |") && command.apply("palettes").contains("mismatches=1") && SavePalettes.begin(first) == null,
                    "Verification failed to stop on mismatch");
            test.assertTrue(command.apply("status").contains("palettes=failed"), "Stale palette status");
            command.apply("reset");
            test.assertTrue(SavePalettes.begin(first) == null, "Reset rearmed failed palette verification");
            scope.store(new CompoundTag(), KEY, codec, air, hit);
            test.assertTrue(command.apply("palettes").endsWith("checked=0 reused=0 mismatches=0"),
                    "Old work affected a reset session");
        } finally {
            command.apply("palettes off");
        }
    }
}
