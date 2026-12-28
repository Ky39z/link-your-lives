package ru.syncmod;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.Locale;

final class StatusCommands {
    static void register() {
        TickWindow ticks = new TickWindow();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> ticks.reset());
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            if (server.isPaused()) ticks.reset();
            else ticks.record(System.nanoTime());
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            dispatcher.register(Commands.literal("ping").executes(context -> {
                var source = context.getSource();
                int ping = source.getPlayerOrException().connection.latency();
                source.sendSuccess(() -> Component.literal("Ваш пинг: " + ping + " мс"), false);
                return 1;
            }));
            dispatcher.register(Commands.literal("tps").executes(context -> {
                var source = context.getSource();
                double tps = ticks.rate();
                String message = tps == 0 ? "TPS: идёт замер, повторите через секунду"
                        : String.format(Locale.ROOT, "TPS сервера: %.2f", tps);
                source.sendSuccess(() -> Component.literal(message), false);
                return 1;
            }));
        });
    }

    // Для 100 интервалов между началами тиков нужна 101 отметка времени.
    static final class TickWindow {
        private final long[] starts = new long[101];
        private int next, size;

        void reset() {
            next = size = 0;
        }

        void record(long now) {
            starts[next] = now;
            next = (next + 1) % starts.length;
            if (size < starts.length) size++;
        }

        double rate() {
            if (size < 2) return 0;
            int oldest = size == starts.length ? next : 0;
            int newest = (next + starts.length - 1) % starts.length;
            long elapsed = starts[newest] - starts[oldest];
            return elapsed > 0 ? (size - 1) * 1_000_000_000.0 / elapsed : 0;
        }
    }
}
