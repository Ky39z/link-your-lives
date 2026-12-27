package ru.syncmod;

import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.*;

/** Общее здоровье и общие негативные эффекты. */
public class Shared {
    public boolean health = true;
    public boolean effects = true;

    /** Сколько здоровья за этот тик отнял яд. */
    public static float poisonLoss;
    /** true, пока мод сам убивает остальных: такие смерти не считаются. */
    public static boolean teamKill;
    static final String KEEP_XP = "syncmod.keep_xp";
    private float pool;
    private final Map<UUID, Float> lastHealth = new HashMap<>();
    private final Map<UUID, Map<Holder<MobEffect>, Integer>> lastEffects = new HashMap<>();

    public void toggleHealth() { health = !health; lastHealth.clear(); }
    public void toggleEffects() { effects = !effects; lastEffects.clear(); }
    public void forget(UUID id) { lastHealth.remove(id); lastEffects.remove(id); }
    public void reset() { lastHealth.clear(); lastEffects.clear(); }

    public void tick(MinecraftServer server) {
        List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
                .filter(p -> !p.isCreative() && !p.isSpectator()).toList();
        float poison = poisonLoss;
        poisonLoss = 0;
        if (health) tickHealth(players, poison);
        if (effects) tickEffects(players);
    }

    private void tickHealth(List<ServerPlayer> players, float poison) {
        // Кто-то из отслеживаемых умер: умирают все
        boolean died = players.stream().anyMatch(p -> lastHealth.containsKey(p.getUUID()) && p.getHealth() <= 0);
        List<ServerPlayer> alive = players.stream().filter(p -> p.getHealth() > 0).toList();
        if (died) {
            killTeam(alive, null);
            lastHealth.clear();
            return;
        }
        if (alive.isEmpty()) return;
        if (lastHealth.isEmpty()) {
            pool = (float) alive.stream().mapToDouble(ServerPlayer::getHealth).min().orElse(20);
        }

        float max = 0;
        ServerPlayer worst = null; // кто получил больше всего урона за этот тик
        float worstDelta = 0;
        for (ServerPlayer p : alive) {
            Float old = lastHealth.get(p.getUUID());
            if (old != null) {
                float delta = p.getHealth() - old;
                pool += delta; // урон и лечение в общий запас
                if (delta < worstDelta) {
                    worstDelta = delta;
                    worst = p;
                }
            }
            max = Math.max(max, p.getMaxHealth());
        }
        pool = Math.min(pool, max);
        // Яд не добивает: даже если отравлены несколько игроков сразу, остаётся хотя бы 1 HP
        if (pool < 1 && poison > 0 && pool + poison >= 1) pool = 1;

        if (pool <= 0) {
            if (worst != null) Board.death(worst, worst.getLastDamageSource(1));
            killTeam(alive, worst);
            lastHealth.clear();
            return;
        }
        for (ServerPlayer p : alive) {
            p.setHealth(pool);
            lastHealth.put(p.getUUID(), p.getHealth());
        }
    }

    private static void killTeam(List<ServerPlayer> alive, ServerPlayer responsible) {
        teamKill = true;
        try {
            for (ServerPlayer p : alive) {
                if (p != responsible && LootOption.KEEP_XP.enabled()) {
                    p.addTag(KEEP_XP);
                    p.skipDropExperience();
                }
                p.kill(p.level());
                if (p.isAlive()) p.removeTag(KEEP_XP);
            }
        } finally {
            teamKill = false;
        }
    }

    private void tickEffects(List<ServerPlayer> players) {
        List<ServerPlayer> alive = players.stream().filter(p -> p.getHealth() > 0).toList();
        lastEffects.keySet().retainAll(alive.stream().map(ServerPlayer::getUUID).toList());

        // Эффект пропал раньше времени (молоко и т.п.): снимаем у всех
        Set<Holder<MobEffect>> cured = new HashSet<>();
        for (ServerPlayer p : alive) {
            lastEffects.getOrDefault(p.getUUID(), Map.of()).forEach((effect, duration) -> {
                if ((duration == -1 || duration > 20) && p.getEffect(effect) == null) cured.add(effect);
            });
        }
        for (ServerPlayer p : alive) cured.forEach(p::removeEffect);

        Map<Holder<MobEffect>, MobEffectInstance> best = new HashMap<>();
        for (ServerPlayer p : alive) {
            for (MobEffectInstance e : p.getActiveEffects()) {
                if (e.getEffect().value() instanceof RuleEffects) continue;
                if (e.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) continue;
                if (e.getEffect().equals(net.minecraft.world.effect.MobEffects.BLINDNESS)) continue; // только одному игроку
                if (e.getEffect().equals(net.minecraft.world.effect.MobEffects.DARKNESS)) continue; // тьмой управляет Events
                MobEffectInstance current = best.get(e.getEffect());
                if (current == null || stronger(e, current)) best.put(e.getEffect(), e);
            }
        }

        for (ServerPlayer p : alive) {
            Map<Holder<MobEffect>, Integer> now = new HashMap<>();
            best.forEach((effect, source) -> {
                MobEffectInstance own = p.getEffect(effect);
                if (own == null || stronger(source, own)) p.addEffect(new MobEffectInstance(source));
                MobEffectInstance result = p.getEffect(effect);
                if (result != null) now.put(effect, result.getDuration());
            });
            lastEffects.put(p.getUUID(), now);
        }
    }

    private static boolean stronger(MobEffectInstance a, MobEffectInstance b) {
        if (a.getAmplifier() != b.getAmplifier()) return a.getAmplifier() > b.getAmplifier();
        if (b.isInfiniteDuration()) return false;
        return a.isInfiniteDuration() || a.getDuration() > b.getDuration() + 20;
    }
}
