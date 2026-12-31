package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.mixin.ShapelessAccess;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import net.fabricmc.fabric.api.recipe.v1.ingredient.FabricIngredient;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/** Owned by one immutable RecipeMap. Preserve iteration order and leave matches() to Minecraft. */
public final class SingleRecipes {
    private final IdentityHashMap<Item, List<RecipeHolder<?>>> candidates = new IdentityHashMap<>();
    private static long hits;

    public static boolean eligible(RecipeType<?> type, RecipeInput input, Level level) {
        return type == RecipeType.CRAFTING && input.getClass() == CraftingInput.class
                && input.size() == 1 && ServerOptions.get().singleRecipes()
                && level instanceof ServerLevel server && server.getServer().isSameThread();
    }

    public Collection<?> narrow(Collection<?> recipes, ItemStack stack) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) return recipes;
        var item = stack.getItem();
        var existing = candidates.get(item);
        if (existing != null) {
            hits++;
            return existing;
        }
        if (candidates.size() >= 128) return recipes;
        var list = new ArrayList<RecipeHolder<?>>();
        for (var entry : recipes) {
            if (!(entry instanceof RecipeHolder<?> holder)) return recipes;
            if (possible(holder, stack)) list.add(holder);
        }
        var result = List.copyOf(list);
        candidates.put(item, result);
        return result;
    }

    static long hits() { return hits; }
    static void reset() { hits = 0; }

    private static boolean possible(RecipeHolder<?> holder, ItemStack stack) {
        var recipe = holder.value();
        Ingredient ingredient;
        if (recipe.getClass() == ShapedRecipe.class) {
            var shaped = (ShapedRecipe) recipe;
            if (shaped.getWidth() != 1 || shaped.getHeight() != 1) return false;
            ingredient = shaped.getIngredients().getFirst().orElse(null);
        } else if (recipe.getClass() == ShapelessRecipe.class && recipe instanceof ShapelessAccess access) {
            var ingredients = access.dust$ingredients();
            if (ingredients.size() != 1) return false;
            ingredient = ingredients.getFirst();
        } else return true;
        if (ingredient == null || ingredient.getClass() != Ingredient.class
                || !((Object) ingredient instanceof FabricIngredient api)
                || api.getCustomIngredient() != null || api.requiresTesting()) return true;
        return ingredient.test(stack);
    }
}
