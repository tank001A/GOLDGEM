package dev.goldgem;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** Persistent per-player data, stored as JSON in the world folder. */
public final class Data {
    public static final class Mark { String name; long markedAt; long glowUntil; String oldTeam; boolean glowing; }
    public static final class Holder {
        int hearts, streak, saves;
        boolean flight; // flight was granted by the Gem
        long totalityAt, lilyAt, orchidAt;
        int swatterSaves;
        boolean pendingShard, nameHidden;
        String nameTeam;
        String phaseMode; // game mode to return to while phased out of reality
        boolean phaseFlying;
        double phaseX, phaseY, phaseZ;
        long raylerAt, blitzAt, ladderAt; // real time, milliseconds
        Map<String, Mark> marks = new HashMap<>();
    }
    private static final Gson GSON = new Gson();
    private static Map<String, Holder> all = new HashMap<>();
    private static Path file;

    static void load(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve("goldgem.json");
        all = new HashMap<>();
        if (!Files.exists(file)) return;
        try {
            Map<String, Holder> read = GSON.fromJson(Files.readString(file), new TypeToken<Map<String, Holder>>() {}.getType());
            if (read != null) all = read;
        } catch (IOException e) {
            throw new RuntimeException("Could not read " + file, e);
        }
    }
    static void save() {
        if (file == null) return;
        try { Files.writeString(file, GSON.toJson(all)); }
        catch (IOException e) { System.err.println("[goldgem] save failed: " + e); }
    }
    static Holder of(UUID id) { return all.computeIfAbsent(id.toString(), k -> new Holder()); }
    static Map<String, Holder> all() { return all; }
}
