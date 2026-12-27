package ru.syncmod.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.syncmod.Soup;

@Mixin(ItemStack.class)
public abstract class SoupMixin {
    @Inject(method = "finishUsingItem", at = @At("HEAD"))
    private void syncmod$eat(Level level, LivingEntity entity, CallbackInfoReturnable<ItemStack> cir) {
        if (entity instanceof ServerPlayer player && Soup.isSoup((ItemStack) (Object) this)) Soup.eat(player);
    }
}
