package ru.syncmod.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.syncmod.LootOption;

@Mixin(LivingEntity.class)
public abstract class DeathItemsMixin {
    // Inventory.dropAll и EntityEquipment.dropAll создают предметы с этими флагами.
    @Inject(method = "createItemStackToDrop", at = @At("RETURN"))
    private void syncmod$bindDrop(ItemStack stack, boolean scatter, boolean trace,
                                  CallbackInfoReturnable<ItemEntity> cir) {
        if (!scatter || trace || !((Object) this instanceof ServerPlayer player)
                || !player.isDeadOrDying()) return;
        ItemEntity item = cir.getReturnValue();
        if (item == null) return;
        if (LootOption.OWNER_ONLY.enabled()) {
            item.addTag("syncmod.death_drop");
            item.setTarget(player.getUUID());
        }
        if (LootOption.NO_DESPAWN.enabled()) item.setUnlimitedLifetime();
    }
}
