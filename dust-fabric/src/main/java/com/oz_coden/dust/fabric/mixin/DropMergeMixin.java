package com.oz_coden.dust.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.oz_coden.dust.fabric.DropIndex;
import com.oz_coden.dust.fabric.DropPile;
import org.spongepowered.asm.mixin.Shadow;
import java.util.function.Predicate;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.oz_coden.dust.fabric.DropDensity;
import com.oz_coden.dust.fabric.ServerOptions;
import java.util.List;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ItemEntity.class)
abstract class DropMergeMixin implements DropIndex.Member, DropPile.Member {
    @Shadow private java.util.UUID target;
    @Shadow private void tryToMerge(ItemEntity other) { throw new AssertionError(); }
    @Shadow private boolean isMergable() { throw new AssertionError(); }

    @Override public boolean dust$eligible() { return target == null && isMergable(); }
    @Override public void dust$pair(ItemEntity other) { tryToMerge(other); }

    @Unique private DropIndex.Token dust$token;

    @Override public void dust$watch(DropIndex.Token token) { dust$token = token; }
    @Override public void dust$moved(AABB before, AABB after) {
        if (dust$token != null) dust$token.move(before, after);
    }

    @Inject(method = "setItem", at = @At("HEAD"))
    private void dust$invalidate(CallbackInfo ci) {
        if (dust$token != null) dust$token.invalidate();
    }

    @Unique private int dust$remaining;

    // Count ordinary tick opportunities only. Dimension transitions always merge immediately.
    @Inject(method = "tick", at = @At("HEAD"))
    private void dust$dry(CallbackInfo ci) {
        if (dust$remaining != 0 && (!((ItemEntity) (Object) this).isInWater()
                || ServerOptions.get().experiments().wetMerge() == 1)) dust$remaining = 0;
    }

    @WrapOperation(method = "tick", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/ItemEntity;mergeWithNeighbours()V"))
    private void dust$wet(ItemEntity item, Operation<Void> original) {
        int every = ServerOptions.get().experiments().wetMerge();
        if (every > 1 && item.getClass() == ItemEntity.class && item.isInWater() && target == null) {
            if (dust$remaining > 0 && dust$remaining < every) {
                dust$remaining--;
                return;
            }
            dust$remaining = every - 1;
        } else dust$remaining = 0;
        original.call(item);
    }

    // Retain vanilla's vertical range. Changing horizontal reach is opt-in.
    @ModifyConstant(method = "mergeWithNeighbours", constant = @Constant(doubleValue = 0.5), require = 2, allow = 2)
    private double dust$radius(double radius) {
        return ((Object) this).getClass() == ItemEntity.class ? radius * ServerOptions.get().dropRange() : radius;
    }

    @WrapOperation(method = "mergeWithNeighbours", allow = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;"
                    + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private List<ItemEntity> dust$adapt(Level world, Class<ItemEntity> type, AABB box,
            Predicate<? super ItemEntity> filter, Operation<List<ItemEntity>> original) {
        var found = DropIndex.query((ItemEntity) (Object) this, world, type, box, filter, original);
        var policy = ServerOptions.get();
        var self = (ItemEntity) (Object) this;
        if (policy.adaptiveDrops() && policy.dropRange() > 1 && !found.isEmpty()) {
            found = DropDensity.limit(self, found, policy);
        }
        return policy.pileDrops() && DropPile.compact(self, found) ? List.of() : found;
    }

    // Do not put different item types in the temporary result list. Vanilla still checks
    // components, owner, count, lifetime and pickup rules for the remaining candidates.
    @ModifyReturnValue(method = "lambda$mergeWithNeighbours$0", at = @At("RETURN"))
    private boolean dust$filter(boolean accepted, ItemEntity other) {
        if (!accepted) return false;
        var policy = ServerOptions.get();
        // Density-based range selection needs the original neighbour count.
        boolean fit = policy.fitDrops() && !(policy.adaptiveDrops() && policy.dropRange() > 1);
        if (!policy.dropFilter() && !fit) return true;
        var self = (ItemEntity) (Object) this;
        if (self.getClass() != ItemEntity.class || other.getClass() != ItemEntity.class) return true;
        var a = self.getItem();
        var b = other.getItem();
        if (a.getItem() != b.getItem()) return false;
        // Read the live counts. In-place stack edits need no invalidation hook.
        return !fit || a.getCount() + b.getCount() <= b.getMaxStackSize();
    }
}
