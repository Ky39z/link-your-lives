package ru.syncmod;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

import java.util.*;

/** У каждого игрока свой случайный запрет. */
public final class Restrictions {
    private static final int BREAK = 0, PLACE = 1, BOAT = 2, KILL = 3;
    private static final String[] TEXT = {
            "нельзя ломать блоки", "нельзя ставить блоки", "нельзя пользоваться лодкой", "нельзя убивать мобов"};
    private static final Map<UUID, Integer> CURRENT = new HashMap<>();

    public static int current(ServerPlayer p) { return CURRENT.getOrDefault(p.getUUID(), -1); }
    public static void clear() { CURRENT.clear(); }
    public static boolean has(ServerPlayer p) { return CURRENT.containsKey(p.getUUID()); }

    /** selfRepeat: можно ли тот же запрет подряд; same: можно ли одинаковый у нескольких игроков сразу. */
    public static void assignAll(List<ServerPlayer> players, boolean change, RandomSource r,
                                 boolean selfRepeat, boolean same) {
        Set<Integer> taken = new HashSet<>();
        if (!change) {
            for (ServerPlayer p : players) if (has(p)) taken.add(CURRENT.get(p.getUUID()));
        }
        for (ServerPlayer p : players) {
            if (!change && has(p)) continue;
            Integer previous = CURRENT.get(p.getUUID());
            List<Integer> options = new ArrayList<>();
            for (int i = 0; i < TEXT.length; i++) {
                if (!selfRepeat && Integer.valueOf(i).equals(previous)) continue;
                if (!same && taken.contains(i)) continue;
                options.add(i);
            }
            if (options.isEmpty()) { // игроков больше, чем запретов
                for (int i = 0; i < TEXT.length; i++) {
                    if (selfRepeat || !Integer.valueOf(i).equals(previous)) options.add(i);
                }
            }
            int rule = options.get(r.nextInt(options.size()));
            taken.add(rule);
            assign(p, rule);
        }
    }

    private static void assign(ServerPlayer p, int rule) {
        CURRENT.put(p.getUUID(), rule);
        p.sendSystemMessage(Component.literal("Ваш запрет: " + TEXT[rule]));
        if (rule == BOAT && p.getVehicle() != null && isBoat(p.getVehicle())) p.stopRiding();
    }

    private static boolean banned(Player p, int rule) {
        return p instanceof ServerPlayer && !p.isCreative() && !Soup.immune(p.getUUID())
                && Integer.valueOf(rule).equals(CURRENT.get(p.getUUID()));
    }

    private static boolean isBoatName(String name) {
        return name.endsWith("boat") || name.endsWith("raft");
    }

    private static boolean isBoat(Entity e) {
        return isBoatName(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());
    }

    /** Отменяет действие и возвращает клиенту настоящий инвентарь. */
    private static InteractionResult deny(Player p) {
        ((ServerPlayer) p).containerMenu.sendAllDataToRemote();
        return InteractionResult.FAIL;
    }

    public static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !banned(player, BREAK));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (banned(player, PLACE) && stack.getItem() instanceof BlockItem) return deny(player);
            if (banned(player, BOAT) && isBoatName(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())) {
                return deny(player);
            }
            return InteractionResult.PASS;
        });

        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            return banned(player, BOAT) && isBoatName(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())
                    ? deny(player) : InteractionResult.PASS;
        });

        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                banned(player, BOAT) && isBoat(entity) ? InteractionResult.FAIL : InteractionResult.PASS);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                banned(player, BOAT) && isBoat(entity) ? InteractionResult.FAIL : InteractionResult.PASS);

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof Mob && source.getEntity() instanceof Player killer && banned(killer, KILL)) {
                entity.setHealth(1);
                return false;
            }
            return true;
        });

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (source.getEntity() instanceof ServerPlayer attacker) Events.onHit(entity, attacker);
            return true;
        });

        // Без тьмы эндермита нельзя ударить рукой или оружием
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(source.getDirectEntity() instanceof Player hitter && entity.getCustomName() != null
                        && Events.MITE.equals(entity.getCustomName().getString())
                        && !hitter.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)));

        // Эндермены не могут ранить пугливого эндермита
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            Entity attacker = source.getEntity();
            return !(attacker != null && entity.getCustomName() != null
                    && Events.MITE.equals(entity.getCustomName().getString())
                    && BuiltInRegistries.ENTITY_TYPE.getKey(attacker.getType()).getPath().equals("enderman"));
        });
    }
}
