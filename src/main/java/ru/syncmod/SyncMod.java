package ru.syncmod;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import ru.syncmod.mixin.ItemOwnerAccessor;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SyncMod implements ModInitializer {
    private final Shared shared = new Shared();
    private final Events events = new Events();
    private final Map<UUID, Payloads.Keys> pressed = new HashMap<>();
    private final Map<UUID, Payloads.Force> sent = new HashMap<>();

    private void apply(int code, int delta) {
        if (code >= LootOption.FIRST_CODE) {
            LootOption.apply(code, delta);
            return;
        }
        if (code >= 0 && code < events.on.length) {
            events.on[code] = !events.on[code];
            if (code == 2) shared.toggleHealth();
            if (code == 3) shared.toggleEffects();
            int[] slotOf = {-1, -1, -1, -1, Events.SWAP, Events.JUMP, -1, Events.BRUTE,
                    Events.WITCH_T, Events.MITE_T, Events.RULE, Events.DIZZY, -1};
            if (slotOf[code] >= 0) events.resetTimer(slotOf[code]);
        } else if (code >= 200 && code < 200 + events.extra.length) {
            int i = code - 200;
            int[] min = {1, 0, 1, 1, 0}, max = {10, 100, 180, 180, 100};
            // После числовых параметров идут переключатели.
            events.extra[i] = Math.clamp((long) events.extra[i] + delta,
                    i < min.length ? min[i] : 0, i < max.length ? max[i] : 1);
            // угол "от" не больше угла "до"
            if (i == Events.TURN_MIN) events.extra[Events.TURN_MAX] = Math.max(events.extra[Events.TURN_MAX], events.extra[i]);
            if (i == Events.TURN_MAX) events.extra[Events.TURN_MIN] = Math.min(events.extra[Events.TURN_MIN], events.extra[i]);
        } else if (code >= 100 && code < 100 + events.period.length * 3) {
            int slot = (code - 100) / 3, field = (code - 100) % 3;
            int[] p = events.period[slot];
            p[field] = Math.max(1, Math.min(3600, p[field] + delta));
            // держим порядок: минимум <= чаще всего <= максимум
            for (int i = field + 1; i < 3; i++) p[i] = Math.max(p[i], p[i - 1]);
            for (int i = field - 1; i >= 0; i--) p[i] = Math.min(p[i], p[i + 1]);
            events.resetTimer(slot);
        }
    }

    private static void trackDrop(Entity entity, ServerPlayer player, boolean tracked) {
        if (entity instanceof ItemEntity item && item.entityTags().contains("syncmod.death_drop")
                && player.getUUID().equals(((ItemOwnerAccessor) item).syncmod$target())
                && ServerPlayNetworking.canSend(player, Payloads.OwnDrop.TYPE)) {
            ServerPlayNetworking.send(player, new Payloads.OwnDrop(item.getUUID(), tracked));
        }
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.serverboundPlay().register(Payloads.Keys.TYPE, Payloads.Keys.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Payloads.Action.TYPE, Payloads.Action.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.State.TYPE, Payloads.State.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.Force.TYPE, Payloads.Force.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Payloads.OwnDrop.TYPE, Payloads.OwnDrop.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, player) -> trackDrop(entity, player, true));
        EntityTrackingEvents.STOP_TRACKING.register((entity, player) -> trackDrop(entity, player, false));

        ServerPlayNetworking.registerGlobalReceiver(Payloads.Keys.TYPE,
                (payload, context) -> pressed.put(context.player().getUUID(), payload));

        EventBars.register();
        StatusCommands.register();
        RuleEffects.register();
        Restrictions.register();
        WitchFight.register();

        ServerPlayerEvents.COPY_FROM.register((oldPlayer, player, alive) -> {
            if (!oldPlayer.entityTags().contains(Shared.KEEP_XP)) return;
            oldPlayer.removeTag(Shared.KEEP_XP);
            player.removeTag(Shared.KEEP_XP);
            player.experienceLevel = oldPlayer.experienceLevel;
            player.totalExperience = oldPlayer.totalExperience;
            player.experienceProgress = oldPlayer.experienceProgress;
        });

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer player)) return;
            if (!Shared.teamKill) Board.death(player, source);
        });

        ServerPlayNetworking.registerGlobalReceiver(Payloads.Action.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            if (!context.server().isSingleplayerOwner(player.nameAndId())) {
                player.sendSystemMessage(Component.literal("Настройки меняет только хост"));
                return;
            }
            if (payload.code() >= 300 && payload.code() < 300 + Events.POTIONS.length * 3) {
                int i = (payload.code() - 300) / 3, field = (payload.code() - 300) % 3;
                int[] min = {0, 1, 1}, max = {1, 120, i == 3 ? 2 : 5}; // урон не выше II
                Events.POTIONS[i][field] = Math.max(min[field], Math.min(max[field], payload.delta()));
                return; // без ответа, чтобы ползунок не сбрасывался во время перетаскивания
            }
            apply(payload.code(), payload.delta());
            List<Integer> values = new ArrayList<>();
            for (boolean value : events.on) values.add(value ? 1 : 0);
            for (int[] p : events.period) for (int value : p) values.add(value);
            for (int value : events.extra) values.add(value);
            for (LootOption option : LootOption.values()) values.add(option.enabled() ? 1 : 0);
            for (int[] potion : Events.POTIONS) for (int value : potion) values.add(value);
            ServerPlayNetworking.send(player, new Payloads.State(values));
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            shared.tick(server);
            events.tick(server);
            EventBars.tick(server, events);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                RuleEffects.sync(player, events.ruleTicksLeft());
                boolean jump = false, sneak = false;
                for (var entry : pressed.entrySet()) {
                    if (entry.getKey().equals(player.getUUID())) continue;
                    jump |= events.on[0] && entry.getValue().jump();
                    sneak |= events.on[1] && entry.getValue().sneak();
                }
                if (Soup.immune(player.getUUID())) jump = sneak = false;
                var force = new Payloads.Force(jump, sneak,
                        events.on[12] ? events.extra[Events.F3_DARK] : -1);
                var old = sent.getOrDefault(player.getUUID(), new Payloads.Force(false, false, -1));
                if (!force.equals(old) && ServerPlayNetworking.canSend(player, Payloads.Force.TYPE)) {
                    ServerPlayNetworking.send(player, force);
                    sent.put(player.getUUID(), force);
                }
            }
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> Board.join(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            pressed.remove(handler.getPlayer().getUUID());
            sent.remove(handler.getPlayer().getUUID());
            shared.forget(handler.getPlayer().getUUID());
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            pressed.clear();
            sent.clear();
            shared.reset();
            events.reset();
            Board.reset();
            EventBars.reset();
        });
    }
}
