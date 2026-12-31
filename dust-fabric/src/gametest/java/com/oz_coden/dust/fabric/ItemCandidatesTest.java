package com.oz_coden.dust.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ItemCandidatesTest {
    private ItemCandidatesTest() {}

    static void check(GameTestHelper test, Function<String, String> command) {
        var level = test.getLevel();
        var origin = test.absolutePos(BlockPos.ZERO);
        double x = (origin.getX() & ~15) + 8.5;
        double z = (origin.getZ() & ~15) + 8.5;
        double y = (origin.getY() & ~15) + 40;
        var source = new ItemEntity(level, x, y, z, new ItemStack(Items.STONE));
        var other = new ItemEntity(level, x, y, z, new ItemStack(Items.STONE));
        var boat = new Boat(EntityTypes.OAK_BOAT, level, () -> Items.OAK_BOAT);
        var custom = new ItemEntity(level, x, y, z, new ItemStack(Items.STONE)) {
            @Override public boolean canBeCollidedWith(Entity e) { return true; }
            @Override public boolean canCollideWith(Entity e) { return true; }
        };
        var box = source.getBoundingBox();
        var extra = new ArrayList<ItemEntity>();
        try {
            test.assertTrue(level.addFreshEntity(source) && level.addFreshEntity(other), "Missing items");
            ServerOptions.apply(List.of("candidates.minimum=3"));
            command.apply("candidates verify");
            test.assertTrue(level.noEntityCollision(source, box)
                    && command.apply("candidates").endsWith("sections=0 entries=0 fallback=1 mismatches=0"), "sparse");
            ServerOptions.apply(List.of("candidates.minimum=2"));
            command.apply("candidates verify");
            test.assertTrue(level.noEntityCollision(source, box), "Item collision");
            var report = command.apply("candidates");
            test.assertTrue(report.endsWith("sections=1 entries=2 fallback=0 mismatches=0"), report);
            command.apply("candidates on");
            test.assertTrue(level.noEntityCollision(source, box), "Item-only section");
            // Use verify mode so the engine visits each item and invokes the real filter.
            command.apply("candidates verify");
            var inner = box.inflate(0.1);
            var stop = new IllegalStateException("test");
            try {
                ItemCandidates.query(level, source, box, candidate -> {
                    test.assertTrue(ItemCandidates.current(box) != null, "outer query missing");
                    ItemCandidates.query(level, source, inner, nested -> {
                        test.assertTrue(ItemCandidates.current(inner) != null
                                && ItemCandidates.current(box) == null, "nested query not isolated");
                        return false;
                    });
                    test.assertTrue(ItemCandidates.current(box) != null, "outer query lost");
                    throw stop;
                });
                throw new AssertionError("missing test filter");
            } catch (IllegalStateException failure) {
                if (failure != stop) throw failure;
            }
            test.assertTrue(ItemCandidates.current(box) == null && ItemCandidates.current(inner) == null,
                    "retained collision query");
            command.apply("candidates on");
            test.assertTrue(level.getEntities(source, box, e -> true).contains(other), "Lost ordinary query");
            test.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box).size() == 2, "Lost typed query");
            boat.setPos(x, y, z);
            test.assertTrue(level.addFreshEntity(boat), "Missing boat");
            test.assertTrue(!level.noEntityCollision(source, box), "Skipped newly added boat");
            boat.setPos(x, y + 32, z);
            test.assertTrue(level.noEntityCollision(source, box), "Boat left section");
            boat.setPos(x, y, z);
            test.assertTrue(!level.noEntityCollision(source, box), "Boat returned to section");
            for (int i = 0; i < 15; i++) {
                var item = new ItemEntity(level, x, y, z, new ItemStack(Items.STONE));
                test.assertTrue(level.addFreshEntity(item), "mixed sample");
                extra.add(item);
            }
            for (String priority : List.of("memory", "cpu", "balanced")) {
                ServerOptions.apply(List.of("priority=" + priority, "candidates.minimum=1"));
                command.apply("candidates verify");
                test.assertTrue(!level.noEntityCollision(source, box), "Boat with drops");
                report = command.apply("candidates");
                test.assertTrue(report.endsWith(priority.equals("memory")
                        ? "sections=0 entries=0 fallback=1 mismatches=0"
                        : "sections=1 entries=17 fallback=0 mismatches=0"), report);
                command.apply("candidates on");
                boat.setPos(x, y + 32, z);
                test.assertTrue(level.noEntityCollision(source, box), "Stale mixed section");
                boat.setPos(x, y, z);
                test.assertTrue(!level.noEntityCollision(source, box), "Missing re-entry");
            }
            extra.forEach(Entity::discard);
            boat.discard();
            test.assertTrue(level.noEntityCollision(source, box), "Removed boat");
            test.assertTrue(!level.noEntityCollision(custom, box), "Custom source used shortcut");
            test.assertTrue(level.addFreshEntity(custom), "Missing custom item");
            test.assertTrue(!level.noEntityCollision(source, box), "Skipped custom item");
            command.apply("candidates verify");
            test.assertTrue(!level.noEntityCollision(source, box), "Changed verification result");
            report = command.apply("candidates");
            test.assertTrue(report.endsWith("sections=0 entries=0 fallback=1 mismatches=0"), report);
            custom.discard();
            test.assertTrue(level.noEntityCollision(source, box), "Removed custom item");
            report = command.apply("candidates");
            test.assertTrue(report.endsWith("sections=1 entries=2 fallback=1 mismatches=0"), report);
        } finally {
            for (var item : extra) if (!item.isRemoved()) item.discard();
            command.apply("candidates off");
            for (var entity : new Entity[]{custom, boat, other, source}) {
                if (!entity.isRemoved()) entity.discard();
            }
        }
    }
}
