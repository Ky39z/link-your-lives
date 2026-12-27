package ru.syncmod.mixin;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.syncmod.SyncClient;

@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("TAIL"))
    private void syncmod$force(CallbackInfo ci) {
        boolean jump = SyncClient.forceJump || SyncClient.jumpTicks > 0;
        if (SyncClient.jumpTicks > 0) SyncClient.jumpTicks--;
        if (!jump && !SyncClient.forceSneak) return;

        Input k = this.keyPresses;
        this.keyPresses = new Input(k.forward(), k.backward(), k.left(), k.right(),
                k.jump() || jump, k.shift() || SyncClient.forceSneak, k.sprint());
    }
}
