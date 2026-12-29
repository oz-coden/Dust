package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.testmixin.NavigationAccess;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

final class EntityTest {
    private EntityTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
        var level = test.getLevel();
        var pos = test.absolutePos(BlockPos.ZERO).above(2);
        var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
        test.assertTrue(command.apply("entities").equals("Dust | entities stopped"), "Unexpected capture");
        attributes(test, command, pig);

        pig.snapTo(pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1, 0, 0);
        test.assertTrue(level.addFreshEntity(pig), "Could not register a mob");
        try {
            command.apply("entities start");
            pig.aiStep();
            test.assertTrue(command.apply("entities stop").contains(" aiSteps=1 "), "AI step missing");
            pig.snapTo(pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1, 0, 0);
            var nav = pig.getNavigation();
            var access = (NavigationAccess) nav;
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            var path = new Path(List.of(new Node(x - 1, y, z), new Node(x, y, z)), pos, true);
            access.dust$path(path);
            access.dust$delayed(false);
            var air = Blocks.AIR.defaultBlockState();
            var stone = Blocks.STONE.defaultBlockState();
            command.apply("entities start");
            level.sendBlockUpdated(pos, stone, Blocks.GOLD_BLOCK.defaultBlockState(), 2);
            test.assertTrue(command.apply("entities").contains(" scans=0 checks=0 matches=0 "), "Equal shape");
            test.assertTrue(!nav.shouldRecomputePath(pos.east(2)) && nav.shouldRecomputePath(pos.east()), "Radius");
            level.sendBlockUpdated(pos.east(2), air, stone, 2);
            path.setNextNodeIndex(1);
            test.assertTrue(!nav.shouldRecomputePath(pos.east()), "Path progress ignored");
            level.sendBlockUpdated(pos.east(), air, stone, 2);
            access.dust$delayed(true);
            level.sendBlockUpdated(pos, air, stone, 2);
            access.dust$delayed(false);
            level.sendBlockUpdated(pos, air, stone, 2);
            String report = command.apply("entities stop");
            System.out.println(report);
            test.assertTrue(report.matches(".* scans=4 checks=[1-9][0-9]* matches=1 .*"), "Scan report " + report);
            level.sendBlockUpdated(pos, stone, air, 2);
            test.assertTrue(command.apply("entities").equals(report), "Capture changed after stop");
        } finally {
            pig.discard();
            command.apply("reset");
        }
        command.apply("entities start");
        for (int i = 0; i < EntityProfile.LIMIT; i++) EntityProfile.tick();
        test.assertTrue(command.apply("entities").contains("stopped | ticks=1200/1200"), "Capture did not expire");
        command.apply("entities start");
        command.apply("reset");
        test.assertTrue(command.apply("entities").equals("Dust | entities stopped"), "Reset left entity data");
    }

    private static void attributes(GameTestHelper test, Function<String, String> command, Mob mob) {
        var key = Attributes.MAX_HEALTH;
        var instance = mob.getAttribute(key);
        double original = instance.getValue();
        command.apply("entities start");
        mob.getAttributeValue(key);
        test.assertTrue(command.apply("entities start").contains(" mobReads=1 "), "Restart cleared counters");
        mob.getAttributeValue(key);
        EntityProfile.tick();
        mob.getAttributeValue(key);
        instance.setBaseValue(original + 1);
        test.assertTrue(mob.getAttributeValue(key) == original + 1, "Stale attribute value");
        String report = command.apply("entities stop");
        System.out.println(report);
        test.assertTrue(report.endsWith("mobReads=4 repeats=2 values=4 clean=3"), "Attribute report " + report);
        instance.setBaseValue(original);
    }
}
