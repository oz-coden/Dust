package com.oz_coden.dust.fabric;

import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;

final class UniformTest {
    private UniformTest() {}

    static void check(GameTestHelper test, UnaryOperator<String> command) {
        var factory = test.getLevel().palettedContainerFactory();
        var strategy = factory.blockStatesStrategy();
        var codec = factory.blockStatesContainerCodec();
        var solid = new PalettedContainer<>(Blocks.GOLD_BLOCK.defaultBlockState(), strategy);
        var mixed = solid.copy();
        mixed.set(15, 15, 15, Blocks.AIR.defaultBlockState());

        command.apply("uniform off");
        var reference = new CompoundTag();
        reference.store("solid", codec, solid);
        reference.store("mixed", codec, mixed);
        test.assertTrue(command.apply("uniform").endsWith("checked=0 skipped=0 mismatches=0"), "Enabled at off");

        try {
            for (String mode : new String[]{"verify", "on"}) {
                command.apply("uniform " + mode);
                var tag = new CompoundTag();
                tag.store("solid", codec, solid);
                tag.store("mixed", codec, mixed);
                test.assertTrue(reference.equals(tag), "Different block states " + mode);
                String report = command.apply("uniform");
                String expected = mode.equals("on") ? "checked=0 skipped=1" : "checked=1 skipped=0";
                test.assertTrue(report.endsWith(expected + " mismatches=0"), report);
            }
            factory.createForNoiseBiomes().pack(factory.noiseBiomeStrategy());
            test.assertTrue(command.apply("uniform").contains("skipped=1 "), "Small palette entered shortcut");
            factory.createForBiomes().pack(factory.biomeStrategy());
            test.assertTrue(command.apply("uniform").contains("skipped=2 "), "Uniform biome missed");
            var encoded = solid.pack(strategy);
            encoded.paletteEntries().clear();
            test.assertTrue(solid.pack(strategy).paletteEntries().size() == 1, "Shared output list");
            solid.set(0, 0, 0, Blocks.AIR.defaultBlockState());
            test.assertTrue(solid.pack(strategy).paletteEntries().size() == 2, "Stale uniform section");
            command.apply("reset");
            test.assertTrue(command.apply("uniform").endsWith("on | checked=0 skipped=0 mismatches=0"),
                    "Reset did not preserve uniform mode and clear counters");

            command.apply("uniform verify");
            int[] wrong = new int[4096];
            wrong[4095] = 1;
            var value = Blocks.GOLD_BLOCK.defaultBlockState();
            var target = new HashMapPalette<BlockState>(0);
            int[] actual = UniformPacking.encode(new ZeroBitStorage(4096), new SingleValuePalette<>(List.of(value)),
                    target, strategy, args -> {
                        target.idFor(value, PaletteResize.noResizeExpected());
                        return wrong;
                    });
            test.assertTrue(actual == wrong, "Verification replaced the original array");
            factory.createForBlockStates().pack(strategy);
            test.assertTrue(command.apply("uniform").endsWith("uniform failed | checked=1 skipped=0 mismatches=1"),
                    "Verification did not disarm on a nonzero index");
            test.assertTrue(command.apply("status").contains("uniform=failed"), "Stale uniform status");
            command.apply("reset");
            factory.createForBlockStates().pack(strategy);
            test.assertTrue(command.apply("uniform").endsWith("uniform off | checked=0 skipped=0 mismatches=0"),
                    "Reset rearmed failed uniform verification");
        } finally {
            command.apply("uniform off");
        }
    }
}
