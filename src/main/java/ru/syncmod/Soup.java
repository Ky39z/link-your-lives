package ru.syncmod;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Таинственный суп: 30 секунд защиты от части испытаний. */
public final class Soup {
    private static final String NAME = "Таинственный суп";
    private static final Map<UUID, Integer> IMMUNE = new HashMap<>();
    /** Эндермит -> игрок, вокруг которого он появился. */
    static final Map<UUID, UUID> MITES = new HashMap<>();

    public static ItemStack create() {
        // подозрительная похлёбка: грибной суп, который можно есть на полный желудок
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(
                Identifier.withDefaultNamespace("suspicious_stew")));
        stack.set(DataComponents.ITEM_NAME, Component.literal(NAME));
        return stack;
    }

    public static boolean isSoup(ItemStack stack) {
        Component name = stack.get(DataComponents.ITEM_NAME);
        return name != null && NAME.equals(name.getString());
    }

    public static boolean immune(UUID player) { return IMMUNE.containsKey(player); }

    static void tick() {
        IMMUNE.entrySet().removeIf(e -> {
            e.setValue(e.getValue() - 1);
            return e.getValue() <= 0;
        });
    }

    static void reset() {
        IMMUNE.clear();
        MITES.clear();
    }

    public static void eat(ServerPlayer player) {
        IMMUNE.put(player.getUUID(), 30 * 20);
        player.sendSystemMessage(Component.literal("Суп действует 30 секунд"));
        if (player.level().dimension() != Level.END) return;
        MITES.entrySet().removeIf(e -> {
            if (!e.getValue().equals(player.getUUID())) return false;
            Entity mite = player.level().getEntity(e.getKey());
            if (mite instanceof Mob mob && mob.isAlive()) mob.kill(player.level());
            return true;
        });
    }
}
