package com.oz_coden.dust.minecraft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/** Per RecipeMap. Keeps the original order and never substitutes the result of matches(). */
public final class CraftingCandidates {
    private static final int SIZE = 128;
    private record Entry(int width, int height, Item[] items, List<RecipeHolder<?>> recipes) {
        boolean matches(CraftingInput input) {
            if (input.width() != width || input.height() != height) return false;
            for (int i = 0; i < items.length; i++) {
                if (item(input.getItem(i)) != items[i]) return false;
            }
            return true;
        }
    }

    private final Entry[] entries = new Entry[SIZE];
    private final Predicate<Ingredient> ordinary;
    private final Function<ShapelessRecipe, List<Ingredient>> ingredients;

    public CraftingCandidates(Predicate<Ingredient> ordinary, Function<ShapelessRecipe, List<Ingredient>> ingredients) {
        this.ordinary = ordinary;
        this.ingredients = ingredients;
    }

    private static Item item(ItemStack stack) { return stack.isEmpty() ? null : stack.getItem(); }

    public Collection<?> narrow(Collection<?> recipes, CraftingInput input, Runnable hit) {
        if (input.isEmpty() || input.width() > 3 || input.height() > 3) return recipes;
        int hash = 31 * input.width() + input.height();
        for (int i = 0; i < input.size(); i++) {
            var stack = input.getItem(i);
            if (!stack.isEmpty() && !stack.getComponentsPatch().isEmpty()) return recipes;
            hash = 31 * hash + System.identityHashCode(item(stack));
        }
        int slot = (hash ^ (hash >>> 16)) & (SIZE - 1);
        for (int probe = 0; entries[slot] != null; probe++) {
            var cached = entries[slot];
            if (cached.matches(input)) {
                hit.run();
                return cached.recipes;
            }
            if (probe == 15) return recipes;
            slot = (slot + 1) & (SIZE - 1);
        }
        var list = new ArrayList<RecipeHolder<?>>();
        for (var entry : recipes) {
            if (!(entry instanceof RecipeHolder<?> holder)) return recipes;
            if (possible(holder, input)) list.add(holder);
        }
        var items = new Item[input.size()];
        for (int i = 0; i < items.length; i++) items[i] = item(input.getItem(i));
        var result = List.copyOf(list);
        entries[slot] = new Entry(input.width(), input.height(), items, result);
        return result;
    }

    private boolean possible(RecipeHolder<?> holder, CraftingInput input) {
        var recipe = holder.value();
        if (recipe.getClass() == ShapedRecipe.class) {
            var shaped = (ShapedRecipe) recipe;
            if (shaped.getWidth() != input.width() || shaped.getHeight() != input.height()) return false;
            return fits(shaped, input, false) || (input.width() > 1 && fits(shaped, input, true));
        }
        if (recipe.getClass() != ShapelessRecipe.class) return true;
        var required = ingredients.apply((ShapelessRecipe) recipe);
        if (required == null) return true;
        if (required.size() != input.ingredientCount()) return false;
        // A necessary condition only. Minecraft resolves overlaps and multiplicity.
        for (var ingredient : required) {
            if (!ordinary.test(ingredient)) continue;
            boolean found = false;
            for (int i = 0; i < input.size(); i++) {
                var stack = input.getItem(i);
                if (!stack.isEmpty() && ingredient.test(stack)) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    private boolean fits(ShapedRecipe recipe, CraftingInput input, boolean mirrored) {
        var pattern = recipe.getIngredients();
        int width = input.width();
        for (int i = 0; i < input.size(); i++) {
            var ingredient = pattern.get(i).orElse(null);
            int index = mirrored ? i + width - 1 - 2 * (i % width) : i;
            var stack = input.getItem(index);
            if (ingredient == null) {
                if (!stack.isEmpty()) return false;
            } else if (ordinary.test(ingredient) && (stack.isEmpty() || !ingredient.test(stack))) return false;
        }
        return true;
    }
}
