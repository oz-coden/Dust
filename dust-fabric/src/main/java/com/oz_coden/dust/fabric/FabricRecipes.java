package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.mixin.ShapelessAccess;
import com.oz_coden.dust.minecraft.CraftingCandidates;
import com.oz_coden.dust.minecraft.CookingCandidates;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import java.util.Collection;
import net.fabricmc.fabric.api.recipe.v1.ingredient.FabricIngredient;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/** Fabric-specific ingredient checks. Each adapter supplies its own conservative rules. */
public final class FabricRecipes {
    private CookingCandidates cooking;
    private static long cookingHits;
    private static long hits;
    private static long gridHits;
    private final CraftingCandidates singles = index();
    private final CraftingCandidates grids = index();

    private static boolean ordinary(Ingredient ingredient) {
        return ingredient.getClass() == Ingredient.class
                && (Object) ingredient instanceof FabricIngredient api
                && api.getCustomIngredient() == null && !api.requiresTesting();
    }

    private static CraftingCandidates index() {
        return new CraftingCandidates(FabricRecipes::ordinary,
                recipe -> recipe instanceof ShapelessAccess access ? access.dust$ingredients() : null);
    }

    public static boolean eligible(RecipeType<?> type, RecipeInput input, Level level) {
        if (input instanceof SingleRecipeInput && ServerOptions.get().experiments().cooking()
                && (type == RecipeType.SMELTING || type == RecipeType.BLASTING
                || type == RecipeType.SMOKING || type == RecipeType.CAMPFIRE_COOKING)) {
            return level instanceof ServerLevel server && server.getServer().isSameThread();
        }
        return type == RecipeType.CRAFTING && input.getClass() == CraftingInput.class
                && (input.size() == 1 ? ServerOptions.get().singleRecipes() : ServerOptions.get().gridRecipes())
                && level instanceof ServerLevel server && server.getServer().isSameThread();
    }

    public Collection<?> narrow(Collection<?> recipes, RecipeInput input, RecipeType<?> type) {
        if (input instanceof SingleRecipeInput single) {
            if (cooking == null) cooking = new CookingCandidates();
            return cooking.narrow(type, single, recipes, FabricRecipes::ordinary, () -> cookingHits++);
        }
        if (input.size() == 1) return singles.narrow(recipes, (CraftingInput) input, () -> hits++);
        return grids.narrow(recipes, (CraftingInput) input, () -> gridHits++);
    }

    static long hits() { return hits; }
    static long gridHits() { return gridHits; }
    static long cookingHits() { return cookingHits; }
    static void reset() { cookingHits = 0; hits = 0; gridHits = 0; }
}
