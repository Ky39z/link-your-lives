package ru.syncmod;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Старый syncdeaths сохраняется отдельно, в нём нет причин смерти. */
public final class Board {
    private static final String[] ICONS = {"[⛏✖] ", "[■✖] ", "[⛵✖] ", "[🗡✖] "}; // ломать, ставить, лодка, убивать
    private static final Map<UUID, Integer> SHOWN = new HashMap<>();
    private static boolean ready;

    public static void reset() {
        SHOWN.clear();
        ready = false;
    }

    private static void run(MinecraftServer server, String command) {
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void setup(MinecraftServer server) {
        if (ready) return;
        ready = true;
        run(server, "scoreboard objectives add syncpve dummy \"Кто больше сосал\"");
        run(server, "scoreboard objectives setdisplay sidebar syncpve");
        run(server, "scoreboard objectives add syncpvp dummy \"Кто больше сын шлюхи\"");
        var board = server.getScoreboard();
        board.startTrackingObjective(board.getObjective("syncpvp"));
        for (int i = 0; i < ICONS.length; i++) {
            run(server, "team add syncrule" + i);
            run(server, "team modify syncrule" + i + " prefix \"" + ICONS[i] + "\"");
            run(server, "team empty syncrule" + i); // убираем значки с прошлого запуска
        }
    }

    static void title(MinecraftServer server, String text) {
        setup(server);
        run(server, "scoreboard objectives modify syncpve displayname \"" + text + "\"");
    }

    static void join(ServerPlayer player) {
        if (!ready) return; // Первая инициализация сама рассылает таблицу всем.
        var board = player.level().getServer().getScoreboard();
        var objective = board.getObjective("syncpvp");
        if (objective != null) board.getStartTrackingPackets(objective).forEach(player.connection::send);
    }

    public static void death(ServerPlayer player, DamageSource source) {
        MinecraftServer server = player.level().getServer();
        setup(server);
        if (source != null && source.getEntity() instanceof ServerPlayer killer && killer != player)
            run(server, "scoreboard players add " + killer.getScoreboardName() + " syncpvp 1");
        else run(server, "scoreboard players add " + player.getScoreboardName() + " syncpve 1");
    }

    public static void update(MinecraftServer server, List<ServerPlayer> players, boolean rulesOn) {
        setup(server);
        for (ServerPlayer p : players) {
            int rule = rulesOn && !Soup.immune(p.getUUID()) ? Restrictions.current(p) : -1;
            if (rule == SHOWN.getOrDefault(p.getUUID(), -1)) continue;
            run(server, rule < 0 ? "team leave " + p.getScoreboardName()
                    : "team join syncrule" + rule + " " + p.getScoreboardName());
            SHOWN.put(p.getUUID(), rule);
        }
        for (ServerPlayer p : players) { // чтобы в таблице были и те, у кого ноль
            run(server, "scoreboard players add " + p.getScoreboardName() + " syncpve 0");
            run(server, "scoreboard players add " + p.getScoreboardName() + " syncpvp 0");
        }
    }
}
