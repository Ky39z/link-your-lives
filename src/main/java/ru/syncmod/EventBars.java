package ru.syncmod;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Mob;

import java.util.LinkedHashMap;
import java.util.Map;

final class EventBars {
    enum Kind {
        WITCH(Events.WITCH, BossEvent.BossBarColor.PURPLE),
        BRUTE("Брутальный пиглин", BossEvent.BossBarColor.RED);

        final String label;
        final BossEvent.BossBarColor color;
        final String tag;

        Kind(String label, BossEvent.BossBarColor color) {
            this.label = label;
            this.color = color;
            this.tag = "syncmod.boss." + name();
        }
    }

    private static final class Entry {
        final Kind kind;
        final ServerBossEvent bar;
        boolean hit;

        Entry(Kind kind) {
            this.kind = kind;
            this.bar = createBar(kind);
        }
    }
    private static final Map<Mob, Entry> active = new LinkedHashMap<>();
    private static final int RANGE = 100;

    static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, damage, blocked) -> {
            if (blocked || damage <= 0 || !(source.getEntity() instanceof ServerPlayer)
                    || !(entity instanceof Mob mob)) return;
            for (Kind kind : Kind.values()) {
                if (mob.entityTags().contains(kind.tag)) {
                    active.computeIfAbsent(mob, m -> new Entry(kind)).hit = true;
                    break;
                }
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            Entry entry = active.remove(entity);
            if (entry != null) entry.bar.removeAllPlayers();
        });
    }

    static void track(Mob mob, Kind kind) {
        mob.addTag(kind.tag);
    }

    private static ServerBossEvent createBar(Kind kind) {
        return new ServerBossEvent(java.util.UUID.randomUUID(), Component.empty(),
                kind.color, BossEvent.BossBarOverlay.PROGRESS);
    }

    private static boolean nearby(ServerPlayer player, Mob mob) {
        return player.level() == mob.level() && player.distanceToSqr(mob) < RANGE * RANGE;
    }

    private static void syncPlayers(MinecraftServer server, Mob mob, Entry entry) {
        ServerBossEvent bar = entry.bar;
        var players = server.getPlayerList().getPlayers();
        for (var old : java.util.List.copyOf(bar.getPlayers()))
            if (!players.contains(old) || !nearby(old, mob)) bar.removePlayer(old);
        // Возвращение в радиус само по себе не возобновляет показ.
        if (entry.hit) {
            for (var player : players)
                if (nearby(player, mob)) bar.addPlayer(player);
            entry.hit = false;
        }
    }

    static void tick(MinecraftServer server, Events events) {
        int[] counts = new int[Kind.values().length];
        active.entrySet().removeIf(pair -> {
            Mob mob = pair.getKey();
            Entry entry = pair.getValue();
            ServerBossEvent bar = entry.bar;
            int setting = entry.kind == Kind.WITCH ? Events.WITCH_BAR : Events.BRUTE_BAR;
            if (!mob.isAlive() || events.extra[setting] == 0) {
                bar.removeAllPlayers();
                return true;
            }
            int number = ++counts[entry.kind.ordinal()];
            String suffix = number > 1 ? " #" + number : "";
            int hp = (int) Math.ceil(mob.getHealth());
            int max = (int) Math.ceil(mob.getMaxHealth());
            bar.setName(Component.literal(entry.kind.label + suffix + "  •  " + hp + " / " + max + " HP"));
            bar.setProgress(Math.clamp(mob.getHealth() / mob.getMaxHealth(), 0f, 1f));
            syncPlayers(server, mob, entry);
            return bar.getPlayers().isEmpty();
        });
    }

    static void reset() {
        active.values().forEach(entry -> entry.bar.removeAllPlayers());
        active.clear();
    }
}
