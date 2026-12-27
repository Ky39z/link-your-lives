package ru.syncmod;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;

public class SyncClient implements ClientModInitializer {
    public static final java.util.Set<java.util.UUID> ownDrops = new java.util.HashSet<>();
    public static boolean forceJump, forceSneak;
    /** Чтобы короткое нажатие не потерялось. */
    public static int jumpTicks;
    public static int dim = -1; // -1 = функция выключена
    private static Payloads.Keys last = new Payloads.Keys(false, false);

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Payloads.OwnDrop.TYPE, (payload, context) -> {
            if (payload.tracked()) ownDrops.add(payload.id());
            else ownDrops.remove(payload.id());
        });
        KeyMapping menuKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.syncmod.menu", InputConstants.KEY_M, KeyMapping.Category.MISC));

        // чёрная пелена поверх мира, пока открыт F3 (под интерфейсом)
        HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath("syncmod", "f3_dark"), graphics -> {
            if (dim > 0 && Minecraft.getInstance().debugEntries.isOverlayVisible()) {
                graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (dim * 255 / 100) << 24);
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(Payloads.State.TYPE, (payload, context) ->
                context.client().gui.setScreen(new MenuScreen(payload.values())));

        ClientPlayNetworking.registerGlobalReceiver(Payloads.Force.TYPE, (payload, context) -> {
            if (payload.jump() && !forceJump) jumpTicks = 3;
            forceJump = payload.jump();
            forceSneak = payload.sneak();
            dim = payload.dim();
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || !ClientPlayNetworking.canSend(Payloads.Keys.TYPE)) return;
            while (menuKey.consumeClick()) {
                MenuScreen.editing = -1;
                MenuScreen.potions = false;
                ClientPlayNetworking.send(new Payloads.Action(-1, 0));
            }
            var now = new Payloads.Keys(client.options.keyJump.isDown(), client.options.keyShift.isDown());
            if (!now.equals(last)) {
                ClientPlayNetworking.send(now);
                last = now;
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            ownDrops.clear();
            forceJump = forceSneak = false;
            dim = -1;
            jumpTicks = 0;
            last = new Payloads.Keys(false, false);
        });
    }
}
