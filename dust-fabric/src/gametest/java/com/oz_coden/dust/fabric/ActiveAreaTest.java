package com.oz_coden.dust.fabric;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.Vec3;

final class ActiveAreaTest {
    private ActiveAreaTest() {}

    private static final class Gate extends Behavior<LivingEntity> {
        Gate() {
            super(Map.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT,
                    MemoryModuleType.HOME, MemoryStatus.VALUE_PRESENT));
        }

        boolean ready(LivingEntity entity) { return hasRequiredMemories(entity); }
    }

    static void check(GameTestHelper test) {
        var level = test.getLevel();
        var base = test.absolutePos(BlockPos.ZERO);
        var pos = new BlockPos((base.getX() & ~15) + 8, (base.getY() & ~15) + 72, (base.getZ() & ~15) + 8);
        var old = level.getBlockState(pos);
        var below = level.getBlockState(pos.below());
        var item = new ItemEntity(level, pos.getX() + .5, pos.getY() + .25, pos.getZ() + .5,
                new ItemStack(Items.KELP), 0, 0, 0);
        try {
            var input = new SingleRecipeInput(new ItemStack(Items.RAW_IRON));
            var recipes = level.getServer().getRecipeManager();
            var iron = recipes.getRecipeFor(RecipeType.SMELTING, input, level);
            var blast = recipes.getRecipeFor(RecipeType.BLASTING, input, level);
            ServerOptions.apply(List.of("sleep.furnace=true", "sleep.brewing=true", "sleep.events=true", "items.flow=true", "recipes.cooking=true",
                    "mob.range=1", "mob.inactive=4", "mob.repath=45", "mob.memories=true",
                    "feature.items=true", "items.water=true", "items.cells=true", "drops.wetMerge=2"));
            for (int i = 0; i < 5; i++) {
                test.assertTrue(iron.isPresent() && iron.equals(recipes.getRecipeFor(RecipeType.SMELTING, input, level))
                        && blast.isPresent() && blast.equals(recipes.getRecipeFor(RecipeType.BLASTING, input, level))
                        && recipes.getRecipeFor(RecipeType.SMOKING, input, level).isEmpty(), "Cooking recipe scope");
            }
            test.assertTrue(FabricRecipes.cookingHits() >= 8, "Cooking cache unused");
            var villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
            var gate = new Gate();
            var brain = villager.getBrain();
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
            brain.eraseMemory(MemoryModuleType.HOME);
            test.assertTrue(!gate.ready(villager) && !gate.ready(villager), "Missing home");
            brain.setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), pos));
            test.assertTrue(gate.ready(villager), "Missed memory write");
            brain.eraseMemory(MemoryModuleType.HOME);
            test.assertTrue(!gate.ready(villager), "Missed memory erase");
            var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            pig.snapTo(pos.getX(), pos.getY(), pos.getZ(), 0, 0);
            pig.setOnGround(true);
            pig.setDeltaMovement(Vec3.ZERO);
            int paused = 0;
            for (pig.tickCount = 40; pig.tickCount < 48; pig.tickCount++) if (Livestock.pause(pig)) paused++;
            test.assertTrue(paused == 6 && Livestock.repath(pig, 20) == 45, "Activation cadence");
            while (!Livestock.inactive(pig, 48, 4) && pig.tickCount < 52) pig.tickCount++;
            test.assertTrue(pig.tickCount < 52, "No inactive phase");
            pig.setOnGround(false);
            test.assertTrue(!Livestock.inactive(pig, 48, 4), "Airborne animal paused");
            pig.setOnGround(true);
            pig.setDeltaMovement(new Vec3(0.08, 0, 0));
            test.assertTrue(!Livestock.inactive(pig, 48, 4), "Moving animal paused");
            pig.setDeltaMovement(Vec3.ZERO);
            test.assertTrue(Livestock.inactive(pig, 48, 4), "Still animal stayed active");
            pig.hurtTime = 1;
            test.assertTrue(!Livestock.pause(pig) && Livestock.repath(pig, 20) == 20, "Damage immunity");
            machines(test, level, pos, false);
            machines(test, level, pos, true);
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            flow(test, level, pos);
            WaterBoundaryTest.check(test, level, pos);
            for (int i = 0; i < 3; i++) level.tickNonPassenger(item);
            var box = item.getBoundingBox().deflate(1.0E-7);
            var cache = ((ItemSpace.Member) item).dust$space();
            var policy = ServerOptions.get().items();
            test.assertTrue(item.isInWater() && cache.clear(level, item, box, policy)
                    && cache.clear(level, item, box, policy), "Water proof");
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(!cache.clear(level, item, box, policy)
                    && !RestingItems.noCollision(level, item, box), "Stale water proof");
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            test.assertTrue(RestingItems.noCollision(level, item, box) == level.noCollision(item, box), "Space restored");
        } finally {
            item.discard();
            level.setBlock(pos, old, 2);
            level.setBlock(pos.below(), below, 2);
            ServerOptions.apply(List.of());
        }
    }

    private static void flow(GameTestHelper test, ServerLevel level, BlockPos p) {
        var flow = new WaterFlow();
        var state = level.getFluidState(p);
        var east = p.east();
        var previous = level.getBlockState(east);
        try {
            var before = WaterFlow.hits();
            var expected = state.getFlow(level, p);
            test.assertTrue(expected.equals(flow.sample(level, p, state)) && expected.equals(flow.sample(level, p, state))
                    && WaterFlow.hits() == before + 1, "No flow reuse");
            level.setBlock(east, Blocks.WATER.defaultBlockState(), 2);
            test.assertTrue(state.getFlow(level, p).equals(flow.sample(level, p, state))
                    && WaterFlow.hits() == before + 1, "Stale neighbour flow");
            var next = level.getFluidState(east);
            flow.sample(level, east, next);
            test.assertTrue(flow.sample(level, p, state).equals(state.getFlow(level, p))
                    && WaterFlow.hits() == before + 2, "Cross-cell thrashing");
            level.setBlock(east, Blocks.STONE.defaultBlockState(), 2);
            test.assertTrue(flow.sample(level, p, state).equals(state.getFlow(level, p))
                    && WaterFlow.hits() == before + 2, "Second entry stale after neighbour write");
            WaterFlow.reset();
            test.assertTrue(state.getFlow(level, p).equals(flow.sample(level, p, state))
                    && WaterFlow.hits() == 0, "Stale reload flow");
        } finally {
            level.setBlock(east, previous, 2);
        }
    }

    private static void machines(GameTestHelper test, ServerLevel level, BlockPos p, boolean local) {
        ServerOptions.apply(List.of("sleep.furnace=true", "sleep.brewing=true", "sleep.events=true",
                "sleep.local=" + local));
        level.setBlock(p, Blocks.FURNACE.defaultBlockState(), 2);
        var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(p);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON));
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(furnace), "Cold furnace was not parked");
        long count = MachineSleep.parked();
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.parked() == count, "Repeated sleep");
        long resumed = MachineSleep.resumed();
        furnace.setItem(1, new ItemStack(Items.COAL));
        test.assertTrue(!MachineSleep.sleeping(furnace), "Silent slot write left furnace parked");
        furnace.setChanged();
        test.assertTrue(!MachineSleep.sleeping(furnace) && MachineSleep.resumed() == resumed + 1, "Duplicate wake");
        level.tickBlockEntities();
        test.assertTrue(furnace.getItem(1).isEmpty(), "Fuel write did not wake furnace");
        furnace.clearContent();
        level.setBlock(p, Blocks.BREWING_STAND.defaultBlockState(), 2);
        var stand = (BrewingStandBlockEntity) level.getBlockEntity(p);
        for (int i = 0; i < 3; i++) level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(stand), "Empty stand was not parked");
        stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        level.tickBlockEntities();
        test.assertTrue(stand.getItem(4).isEmpty(), "Fuel write did not wake stand");
        // Consuming the last powder can leave a mutable stack with count zero.
        // Only detach once the inventory holds the canonical empty stack again.
        stand.setItem(4, ItemStack.EMPTY);
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(stand), "Stand did not sleep again");
        level.setBlock(p, Blocks.BLAST_FURNACE.defaultBlockState(), 2);
        test.assertTrue(!MachineSleep.sleeping(stand), "Replaced stand retained");
        var blast = (AbstractFurnaceBlockEntity) level.getBlockEntity(p);
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(blast), "Blast furnace was not parked");
        ServerOptions.apply(List.of());
        test.assertTrue(!MachineSleep.sleeping(blast), "Reload retained machine");
        blast.setItem(0, new ItemStack(Items.RAW_IRON));
        blast.setItem(1, new ItemStack(Items.COAL));
        level.tickBlockEntities();
        test.assertTrue(blast.getItem(1).isEmpty(), "Reload lost binding");
        blast.clearContent();
        ServerOptions.apply(List.of("sleep.crafter=true", "sleep.shulker=true", "sleep.events=true",
                "sleep.local=" + local));
        level.setBlock(p, Blocks.CRAFTER.defaultBlockState().setValue(CrafterBlock.CRAFTING, true), 2);
        var crafter = (CrafterBlockEntity) level.getBlockEntity(p);
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(crafter), "Crafter was not parked");
        crafter.setCraftingTicksRemaining(2);
        test.assertTrue(!MachineSleep.sleeping(crafter), "Missed craft start");
        level.tickBlockEntities();
        test.assertTrue(level.getBlockState(p).getValue(CrafterBlock.CRAFTING), "Early craft finish");
        level.tickBlockEntities();
        test.assertTrue(!level.getBlockState(p).getValue(CrafterBlock.CRAFTING), "Lost craft countdown");
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(crafter), "Crafter did not sleep again");
        level.setBlock(p, Blocks.SHULKER_BOX.defaultBlockState(), 2);
        var box = (ShulkerBoxBlockEntity) level.getBlockEntity(p);
        level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(box) && !MachineSleep.sleeping(crafter), "Box binding");
        box.triggerEvent(1, 1);
        for (int i = 0; i < 12; i++) level.tickBlockEntities();
        test.assertTrue(!MachineSleep.sleeping(box) && box.getProgress(1) == 1, "Lid did not open");
        box.triggerEvent(1, 0);
        for (int i = 0; i < 14; i++) level.tickBlockEntities();
        test.assertTrue(MachineSleep.sleeping(box) && box.getProgress(1) == 0, "Closed lid still active");
        if (local) {
            MachineSleep.unload(level);
            test.assertTrue(!MachineSleep.sleeping(box) && MachineSleep.count() == 0, "Unloaded level retained");
            level.tickBlockEntities();
            test.assertTrue(MachineSleep.sleeping(box), "Stale local generation");
        }
        level.removeBlock(p, false);
        ServerOptions.apply(List.of("feature.items=true", "items.water=true", "items.flow=true", "items.cells=true"));
    }
}
