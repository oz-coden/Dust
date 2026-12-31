package com.oz_coden.dust.minecraft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleItemRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;

/** Only rule out a known vanilla cooking recipe whose ordinary ingredient cannot match. */
public final class CookingCandidates {
    private record Entry(RecipeType<?> type, Item item, List<RecipeHolder<?>> recipes) {}
    private final Entry[] cache = new Entry[128];

    public Collection<?> narrow(RecipeType<?> type, SingleRecipeInput input, Collection<?> all,
                                Predicate<Ingredient> ordinary, Runnable hit) {
        var stack = input.item();
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) return all;
        var item = stack.getItem();
        int pos = (System.identityHashCode(item) ^ System.identityHashCode(type)) & (cache.length - 1);
        for (int i = 0; cache[pos] != null; i++) {
            var entry = cache[pos];
            if (entry.type == type && entry.item == item) {
                hit.run();
                return entry.recipes;
            }
            if (i >= 15) return all;
            pos = (pos + 1) & (cache.length - 1);
        }
        var list = new ArrayList<RecipeHolder<?>>();
        for (var value : all) {
            if (!(value instanceof RecipeHolder<?> holder)) return all;
            var recipe = holder.value();
            var kind = recipe.getClass();
            if (kind == SmeltingRecipe.class || kind == BlastingRecipe.class
                    || kind == SmokingRecipe.class || kind == CampfireCookingRecipe.class) {
                var ingredient = ((SingleItemRecipe) recipe).input();
                if (ordinary.test(ingredient) && !ingredient.test(stack)) continue;
            }
            list.add(holder);
        }
        var selected = List.copyOf(list);
        cache[pos] = new Entry(type, item, selected);
        return selected;
    }
}
