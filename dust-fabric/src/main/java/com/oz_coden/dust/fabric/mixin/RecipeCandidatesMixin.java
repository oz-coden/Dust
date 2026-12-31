package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.SingleRecipes;
import java.util.Collection;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(RecipeMap.class)
abstract class RecipeCandidatesMixin {
    @Unique private SingleRecipes dust$singles;

    @WrapOperation(method = "getRecipesFor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/RecipeMap;byType(Lnet/minecraft/world/item/crafting/RecipeType;)Ljava/util/Collection;"))
    private Collection<?> dust$narrow(RecipeMap map, RecipeType<?> type, Operation<Collection<?>> original,
                                       RecipeType<?> request, RecipeInput input, Level level) {
        var all = original.call(map, type);
        if (map != (Object) this || request != type || !SingleRecipes.eligible(type, input, level)) return all;
        if (dust$singles == null) dust$singles = new SingleRecipes();
        return dust$singles.narrow(all, input.getItem(0));
    }
}
