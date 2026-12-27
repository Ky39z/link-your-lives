package ru.syncmod.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.syncmod.SyncClient;

@Mixin(ItemEntityRenderer.class)
public abstract class DropGlowMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;F)V",
            at = @At("TAIL"))
    private void syncmod$outline(ItemEntity item, ItemEntityRenderState state, float partial, CallbackInfo ci) {
        if (!SyncClient.ownDrops.contains(item.getUUID())) return;
        var client = Minecraft.getInstance();
        if (client.player == null) return;
        var camera = client.gameRenderer.mainCamera().position();
        var center = item.getPosition(partial).add(0, item.getBbHeight() * 0.5, 0);
        var hit = item.level().clip(new ClipContext(camera, center, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, client.player));
        if (hit.getType() == HitResult.Type.MISS) state.outlineColor = 0xFFFFFFFF;
    }
}
