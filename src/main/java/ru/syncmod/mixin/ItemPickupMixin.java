package ru.syncmod.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemEntity.class)
public abstract class ItemPickupMixin {
    // Мобы проверяют этот метод, игроки в playerTouch проверяют само поле и UUID.
    @Inject(method = "hasPickUpDelay", at = @At("HEAD"), cancellable = true)
    private void syncmod$keepDrop(CallbackInfoReturnable<Boolean> cir) {
        if (((ItemEntity) (Object) this).entityTags().contains("syncmod.death_drop")) cir.setReturnValue(true);
    }
}
