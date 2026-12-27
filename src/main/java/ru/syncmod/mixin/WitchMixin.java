package ru.syncmod.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.syncmod.Events;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Mixin(Witch.class)
public abstract class WitchMixin {
    @Unique
    private boolean syncmod$lastWasDamage;

    @Inject(method = "performRangedAttack", at = @At("HEAD"), cancellable = true)
    private void syncmod$potions(LivingEntity target, float power, CallbackInfo ci) {
        Witch witch = (Witch) (Object) this;
        if (witch.getCustomName() == null || !Events.WITCH.equals(witch.getCustomName().getString())) return;
        ci.cancel();
        if (witch.isDrinkingPotion() || !(witch.level() instanceof ServerLevel level)) return;

        List<Holder<MobEffect>> effects = List.of(MobEffects.SLOWNESS, MobEffects.MINING_FATIGUE,
                MobEffects.POISON, MobEffects.INSTANT_DAMAGE, MobEffects.WEAKNESS);
        List<Integer> allowed = new ArrayList<>();
        if (target.getHealth() <= 8 && Events.POTIONS[3][0] == 1) {
            allowed.add(3); // 4 сердца и меньше: добивает уроном
        } else {
            for (int i : new int[]{0, 1, 4}) { // замедление, усталость, слабость
                if (Events.POTIONS[i][0] != 1) continue;
                MobEffectInstance has = target.getEffect(effects.get(i));
                if (has == null || has.getDuration() < Events.POTIONS[i][1] * 10) allowed.add(i);
            }
            // всё остальное уже висит минимум на половину срока: можно травить
            if (allowed.isEmpty() && Events.POTIONS[2][0] == 1) {
                MobEffectInstance poisoned = target.getEffect(MobEffects.POISON);
                if (poisoned == null || poisoned.getDuration() < Events.POTIONS[2][1] * 10) allowed.add(2);
            }
            if (allowed.isEmpty() && Events.POTIONS[3][0] == 1) allowed.add(3); // урон, только когда больше нечего
        }
        // выше 4 сердец два урона подряд не бросает
        if (syncmod$lastWasDamage && target.getHealth() > 8) allowed.remove(Integer.valueOf(3));
        syncmod$lastWasDamage = false;
        if (allowed.isEmpty()) return;
        int pick = allowed.get(witch.getRandom().nextInt(allowed.size()));

        syncmod$lastWasDamage = pick == 3;

        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("splash_potion")));
        int duration = pick == 3 ? 1 : Events.POTIONS[pick][1] * 20;
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Optional.empty(), Optional.empty(),
                List.of(new MobEffectInstance(effects.get(pick), duration, Events.POTIONS[pick][2] - 1)), Optional.empty()));

        double dx = target.getX() - witch.getX();
        double dz = target.getZ() - witch.getZ();
        double dy = target.getEyeY() - 1.1 - witch.getY();
        double flat = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(ThrownSplashPotion::new, level, stack, witch,
                dx, dy + flat * 0.2, dz, 0.75f, 8.0f);
    }

    // Злая ведьма ничего не пьёт, только атакует
    @Inject(method = "aiStep", at = @At("TAIL"))
    private void syncmod$noDrinking(CallbackInfo ci) {
        Witch witch = (Witch) (Object) this;
        if (witch.level().isClientSide() || !witch.isDrinkingPotion() || witch.getCustomName() == null
                || !Events.WITCH.equals(witch.getCustomName().getString())) return;
        witch.setUsingItem(false);
        witch.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        AttributeInstance speed = witch.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(Identifier.withDefaultNamespace("drinking"));
    }
}
