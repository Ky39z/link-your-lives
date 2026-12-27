package ru.syncmod.mixin;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.syncmod.Events;
import ru.syncmod.WitchFight;

@Mixin(Mob.class)
public abstract class MobTargetMixin {
    // Пугливый эндермит не выбирает целью игрока без тьмы
    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void syncmod$shy(LivingEntity target, CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (WitchFight.protects(self, target)) {
            ci.cancel();
            return;
        }
        if (target instanceof Player && self.getCustomName() != null
                && Events.MITE.equals(self.getCustomName().getString())
                && !target.hasEffect(MobEffects.DARKNESS)) {
            ci.cancel();
        }
    }
}
