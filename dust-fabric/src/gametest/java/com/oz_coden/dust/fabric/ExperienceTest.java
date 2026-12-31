package com.oz_coden.dust.fabric;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class ExperienceTest {
    private ExperienceTest() {}

    @SuppressWarnings("removal")
    static void check(GameTestHelper test, BlockPos p) {
        var level = test.getLevel();
        var center = Vec3.atCenterOf(p);
        var box = AABB.ofSize(center, 2, 2, 2);
        var player = test.makeMockServerPlayerInLevel();
        try {
            for (boolean grouped : new boolean[]{false, true, true, false}) {
                ServerOptions.apply(List.of("xp.group=" + grouped));
                var tool = new ItemStack(Items.DIAMOND_PICKAXE);
                tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                        .getOrThrow(Enchantments.MENDING), 1);
                tool.setDamageValue(32);
                player.setItemSlot(EquipmentSlot.MAINHAND, tool);
                int before = player.totalExperience;
                long start = System.nanoTime();
                for (int i = 0; i < 128; i++) {
                    ExperienceOrb.award(level, center, 1);
                    ExperienceOrb.award(level, center, 3);
                }
                long elapsed = System.nanoTime() - start;
                var orbs = level.getEntitiesOfClass(ExperienceOrb.class, box);
                System.out.println("Dust Batch 8 xp.group=" + grouped + " awards=256 entities=" + orbs.size()
                        + " awardNs=" + elapsed);
                if (grouped && orbs.size() != 4) throw new AssertionError("XP buckets");
                int small = 0, large = 0;
                for (var orb : orbs) {
                    int units = 0;
                    while (!orb.isRemoved()) {
                        if (++units > 256) throw new AssertionError("XP pickup stalled");
                        player.takeXpDelay = 0;
                        orb.playerTouch(player);
                        if (player.takeXpDelay != 2) throw new AssertionError("XP cooldown");
                        if (!orb.isRemoved()) orb.playerTouch(player); // Must not consume another unit.
                    }
                    if (grouped && units != 64) throw new AssertionError("XP award capacity");
                    if (orb.getValue() == 1) small += units;
                    else if (orb.getValue() == 3) large += units;
                }
                if (small != 128 || large != 128 || tool.getDamageValue() != 0
                        || player.totalExperience - before != 496) throw new AssertionError("XP / repair conservation");
            }
            ServerOptions.apply(List.of("xp.combine=true"));
            var tool = new ItemStack(Items.DIAMOND_PICKAXE);
            tool.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                    .getOrThrow(Enchantments.MENDING), 1);
            tool.setDamageValue(32);
            player.setItemSlot(EquipmentSlot.MAINHAND, tool);
            int before = player.totalExperience;
            for (int i = 0; i < 257; i++) {
                ExperienceOrb.award(level, center, 1);
                ExperienceOrb.award(level, center, 3);
            }
            var combined = level.getEntitiesOfClass(ExperienceOrb.class, box);
            if (combined.size() != 2 || combined.stream().mapToInt(ExperienceOrb::getValue).sum() != 1028)
                throw new AssertionError("combined XP capacity");
            for (var orb : combined) {
                player.takeXpDelay = 0;
                orb.playerTouch(player);
                if (!orb.isRemoved() || player.takeXpDelay != 2) throw new AssertionError("combined pickup");
            }
            if (tool.getDamageValue() != 0 || player.totalExperience - before != 1012)
                throw new AssertionError("combined repair");
        } finally {
            for (var orb : level.getEntitiesOfClass(ExperienceOrb.class, box)) orb.discard();
            level.getServer().getPlayerList().remove(player);
            ServerOptions.apply(List.of());
        }
    }
}
