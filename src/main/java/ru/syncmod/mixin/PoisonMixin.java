package ru.syncmod.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.syncmod.Shared;

// Считает урон от яда по игрокам, чтобы общий запас HP не дал яду убить
@Mixin(targets = "net.minecraft.world.effect.PoisonMobEffect")
public abstract class PoisonMixin {
    @Unique
    private float syncmod$before;

    @Inject(method = "applyEffectTick", at = @At("HEAD"))
    private void syncmod$start(ServerLevel level, LivingEntity mob, int amplifier, CallbackInfoReturnable<Boolean> cir) {
        syncmod$before = mob.getHealth();
    }

    @Inject(method = "applyEffectTick", at = @At("RETURN"))
    private void syncmod$end(ServerLevel level, LivingEntity mob, int amplifier, CallbackInfoReturnable<Boolean> cir) {
        if (mob instanceof ServerPlayer) Shared.poisonLoss += Math.max(0, syncmod$before - mob.getHealth());
    }
}
