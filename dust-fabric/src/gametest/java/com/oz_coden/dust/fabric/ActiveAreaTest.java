package com.oz_coden.dust.fabric;

import com.google.common.collect.ImmutableMap;
import java.util.List;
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
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.Vec3;

final class ActiveAreaTest {
    private ActiveAreaTest() {}

    private static final class Gate extends Behavior<LivingEntity> {
        Gate() {
            super(ImmutableMap.of(MemoryModuleType.WALK_TARGET, MemoryStatus.VALUE_ABSENT,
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
            ServerOptions.apply(List.of("sleep.furnace=true", "sleep.brewing=true", "recipes.cooking=true",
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
            pig.hurtTime = 1;
            test.assertTrue(!Livestock.pause(pig) && Livestock.repath(pig, 20) == 20, "Damage immunity");
            machines(test, level, pos);
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
            level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
            for (int i = 0; i < 3; i++) level.tickNonPassenger(item);
            var box = item.getBoundingBox().deflate(1.0E-7);
            var cache = ((ItemSpace.Member) item).dust$space();
            var policy = ServerOptions.get().experiments();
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

    private static void machines(GameTestHelper test, ServerLevel level, BlockPos p) {
        level.setBlock(p, Blocks.FURNACE.defaultBlockState(), 2);
        var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(p);
        furnace.setItem(0, new ItemStack(Items.RAW_IRON));
        for (int i = 0; i < 8; i++) AbstractFurnaceBlockEntity.serverTick(level, p, level.getBlockState(p), furnace);
        furnace.setItem(1, new ItemStack(Items.COAL));
        AbstractFurnaceBlockEntity.serverTick(level, p, level.getBlockState(p), furnace);
        test.assertTrue(furnace.getItem(1).isEmpty(), "Fuel write did not wake furnace");
        furnace.clearContent();
        level.setBlock(p, Blocks.BREWING_STAND.defaultBlockState(), 2);
        var stand = (BrewingStandBlockEntity) level.getBlockEntity(p);
        for (int i = 0; i < 8; i++) BrewingStandBlockEntity.serverTick(level, p, level.getBlockState(p), stand);
        stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
        BrewingStandBlockEntity.serverTick(level, p, level.getBlockState(p), stand);
        test.assertTrue(stand.getItem(4).isEmpty(), "Fuel write did not wake stand");
    }
}
