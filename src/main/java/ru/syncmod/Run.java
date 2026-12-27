package ru.syncmod;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Прогресс забега, хранится в папке мира: время, убит ли дракон, сколько было ведьм. */
public final class Run {
    private static boolean loaded;
    private static int seconds;
    private static boolean done;
    private static int witches;

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("syncmod-run.txt");
    }

    private static void load(MinecraftServer server) {
        if (loaded) return;
        loaded = true;
        seconds = witches = 0;
        done = false;
        try {
            if (!Files.exists(file(server))) return;
            String[] parts = Files.readString(file(server)).trim().split(" ");
            seconds = Integer.parseInt(parts[0]);
            done = parts[1].equals("1");
            witches = Integer.parseInt(parts[2]);
        } catch (IOException | RuntimeException e) {
            System.err.println("syncmod: не удалось прочитать прогресс: " + e);
        }
    }

    private static void save(MinecraftServer server) {
        try {
            Files.writeString(file(server), seconds + " " + (done ? 1 : 0) + " " + witches);
        } catch (IOException e) {
            System.err.println("syncmod: не удалось сохранить прогресс: " + e);
        }
    }

    /** Раз в секунду: идёт таймер и обновляется заголовок таблицы. */
    static void second(MinecraftServer server) {
        load(server);
        if (!done) {
            seconds++;
            save(server);
        }
        String time = String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
        Board.title(server, "Кто больше сосал | " + time + (done ? " ✔" : ""));
    }

    static void dragonKilled(MinecraftServer server) {
        load(server);
        if (done) return;
        done = true;
        save(server);
    }

    /** Сколько ведьм уже было до этой. */
    static int nextWitch(MinecraftServer server) {
        load(server);
        int before = witches++;
        save(server);
        return before;
    }

    static void reset() { loaded = false; }
}
