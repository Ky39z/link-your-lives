package ru.syncmod;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.List;

final class RuleEffects extends MobEffect {
    private RuleEffects() {
        super(MobEffectCategory.HARMFUL, 0xE84444);
    }

    private static final List<Holder<MobEffect>> rules = new java.util.ArrayList<>();

    static void register() {
        for (String id : List.of("no_break", "no_place", "no_boat", "no_kill")) {
            rules.add(Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
                    Identifier.fromNamespaceAndPath("syncmod", id), new RuleEffects()));
        }
    }

    static void sync(ServerPlayer player, int remaining) {
        int wanted = remaining > 0 && player.isAlive() && !player.isCreative() && !player.isSpectator()
                && !Soup.immune(player.getUUID()) ? Restrictions.current(player) : -1;
        for (int i = 0; i < rules.size(); i++) {
            var effect = rules.get(i);
            var current = player.getEffect(effect);
            if (current != null && (i != wanted || current.getDuration() != remaining)) {
                player.removeEffect(effect);
                current = null;
            }
            if (i == wanted && current == null)
                player.addEffect(new MobEffectInstance(effect, remaining, 0, false, false, true));
        }
    }
}
