package com.oz_coden.dust.fabric.mixin;

import com.google.common.base.Supplier;
import com.google.common.base.Suppliers;
import com.llamalad7.mixinextras.sugar.Local;
import com.oz_coden.dust.fabric.FeatureTrial;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(AbstractContainerMenu.class)
abstract class EmptySlotMixin {
    @Unique private static final Supplier<ItemStack> DUST_EMPTY = () -> ItemStack.EMPTY;
    @Unique private static volatile Class<?> dust$copyType;

    // Keep both comparisons, listener callbacks and remote updates in the menu itself.
    @Redirect(method = "broadcastChanges", allow = 1, at = @At(value = "INVOKE",
            target = "Lcom/google/common/base/Suppliers;memoize(Lcom/google/common/base/Supplier;)"
                    + "Lcom/google/common/base/Supplier;"))
    private Supplier<ItemStack> dust$emptySlot(Supplier<ItemStack> copy, @Local ItemStack stack) {
        var session = FeatureTrial.SLOTS.active();
        if (stack != ItemStack.EMPTY) {
            if (session != null && session.verifying()) session.record(0);
            return Suppliers.memoize(copy);
        }
        if (session == null) return Suppliers.memoize(copy);
        if (session.verifying()) session.record(1);
        Class<?> type = copy.getClass();
        if (type != dust$copyType) {
            if (dust$copyType != null || !type.isHidden() || type.getNestHost() != AbstractContainerMenu.class) {
                session.fallback();
                return Suppliers.memoize(copy);
            }
            dust$copyType = type;
        }
        if (!session.verifying()) return DUST_EMPTY;
        // Preserve lazy execution and share one snapshot even if both consumers ask for it.
        return Suppliers.memoize(() -> {
            var result = copy.get();
            if (result != DUST_EMPTY.get()) session.mismatch();
            return result;
        });
    }
}
