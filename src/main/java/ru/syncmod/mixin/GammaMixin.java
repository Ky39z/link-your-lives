package ru.syncmod.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.syncmod.SyncClient;

@Mixin(OptionInstance.class)
public abstract class GammaMixin {
    // Пока функция включена, игра всегда читает 125% (при F3 - 0%), что бы ни стояло в настройках
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void syncmod$gamma(CallbackInfoReturnable<Object> cir) {
        Minecraft client = Minecraft.getInstance();
        if (SyncClient.dim < 0 || client == null || client.options == null) return;
        if ((Object) this != client.options.gamma()) return;
        cir.setReturnValue(client.debugEntries.isOverlayVisible() ? 0.0 : 1.25);
    }
}
