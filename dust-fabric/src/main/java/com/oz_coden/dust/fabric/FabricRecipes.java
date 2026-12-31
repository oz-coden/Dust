package com.oz_coden.dust.fabric;

import com.oz_coden.dust.fabric.mixin.ShapelessAccess;
import com.oz_coden.dust.minecraft.CraftingCandidates;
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
    private static long hits;
    private static long gridHits;
    private final CraftingCandidates singles = index();
    private final CraftingCandidates grids = index();

    private static CraftingCandidates index() {
        return new CraftingCandidates(ingredient -> ingredient.getClass() == Ingredient.class
                && (Object) ingredient instanceof FabricIngredient api
                && api.getCustomIngredient() == null && !api.requiresTesting(),
                recipe -> recipe instanceof ShapelessAccess access ? access.dust$ingredients() : null);
    }

    public static boolean eligible(RecipeType<?> type, RecipeInput input, Level level) {
        return type == RecipeType.CRAFTING && input.getClass() == CraftingInput.class
                && (input.size() == 1 ? ServerOptions.get().singleRecipes() : ServerOptions.get().gridRecipes())
                && level instanceof ServerLevel server && server.getServer().isSameThread();
    }

    public Collection<?> narrow(Collection<?> recipes, RecipeInput input) {
        if (input.size() == 1) return singles.narrow(recipes, (CraftingInput) input, () -> hits++);
        return grids.narrow(recipes, (CraftingInput) input, () -> gridHits++);
    }

    static long hits() { return hits; }
    static long gridHits() { return gridHits; }
    static void reset() { hits = 0; gridHits = 0; }
}
