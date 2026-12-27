package ru.syncmod.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.syncmod.Events;
import ru.syncmod.LootOption;
import ru.syncmod.Soup;
import ru.syncmod.WitchFight;

@Mixin(LivingEntity.class)
public abstract class WitchLootMixin {
    // Злая ведьма даёт суп и опыт с нулевого до десятого уровня.
    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void syncmod$loot(ServerLevel level, DamageSource source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (WitchFight.isMinion(self)) {
            if (LootOption.NO_MINION_LOOT.enabled()) ci.cancel();
            return;
        }
        if (self.getCustomName() == null || !Events.WITCH.equals(self.getCustomName().getString())) return;
        ci.cancel();
        self.spawnAtLocation(level, Soup.create());
        ExperienceOrb.award(level, self.position(), LootOption.BONUS_XP.enabled() ? 160 : 55);
    }
}
