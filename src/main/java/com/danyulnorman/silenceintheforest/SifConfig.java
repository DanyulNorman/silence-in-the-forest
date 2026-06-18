package com.danyulnorman.silenceintheforest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public class SifConfig {

    // Runtime-only debug toggles — not persisted to file
    public static boolean DEBUG_TREES           = false;
    public static boolean DEBUG_SHADOW_VISIBLE  = false; // show the companion entity with Steve skin
    public static float   DEBUG_SHADOW_TILT     = 30f;   // sideways lean in degrees (0–30)
    public static double  DEBUG_SHADOW_DISTANCE = 0.4;   // side offset in blocks (0.1–3.0)

    // --- Configurable values (loaded from config/silence_in_the_forest.json) ---

    // Death countdown: seconds from marking to death (default 5 minutes)
    public static float  COUNTDOWN_SECONDS      = 300f;
    // Seconds of continuous sprinting needed to escape the mark
    public static float  SPRINT_ESCAPE_SECONDS  = 10f;
    // How long after placement before an infected block hatches (in-game days)
    public static float  HATCH_MIN_DAYS = 2f;
    public static float  HATCH_MAX_DAYS = 5f;
    // Internal tick representation — derived from the day values above
    public static long   HATCH_MIN_TICKS = daysToTicks(2f);
    public static long   HATCH_MAX_TICKS = daysToTicks(5f);
    // Distance from an active tree that triggers proximity accumulation
    public static double PROXIMITY_RADIUS = 8.0;
    // Randomised window (seconds near a tree) before the player is marked
    public static int    PROXIMITY_SECONDS_MIN  = 30;
    public static int    PROXIMITY_SECONDS_MAX  = 60;
    // How much faster proximity accumulates at night (1 = same as day, 2 = double)
    public static int    NIGHT_MULTIPLIER = 2;
    // How far the Vashta Shadow wanders from its anchor point (blocks)
    public static int    SHADOW_PATROL_RADIUS = 10;

    // --- Non-configurable balance constants ---
    public static final float  TREE_ACTIVATION_RATE = 0.05f;
    public static final float  HATCH_CHANCE = 0.35f;
    public static final double SPREAD_RADIUS = 20.0;
    public static final float  SPREAD_CHANCE = 0.05f;

    private static final Gson   GSON   = new GsonBuilder().setPrettyPrinting().create();
    private static final Logger LOGGER = LoggerFactory.getLogger("sif-config");

    /** Loads config from disk, writing defaults if the file does not exist yet. */
    public static void load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("silence_in_the_forest.json");
        Data data;
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file)) {
                data = GSON.fromJson(r, Data.class);
                if (data == null) data = new Data();
            } catch (IOException e) {
                LOGGER.error("[SiF] Failed to read config — using defaults", e);
                data = new Data();
            }
        } else {
            data = new Data();
        }
        apply(data);
        // Always write back so newly added fields appear with their defaults in existing files
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                GSON.toJson(data, w);
            }
        } catch (IOException e) {
            LOGGER.error("[SiF] Failed to write config", e);
        }
    }

    private static void apply(Data d) {
        COUNTDOWN_SECONDS = d.countdown_seconds= Math.max(1f,  d.countdown_seconds);
        SPRINT_ESCAPE_SECONDS = d.sprint_escape_seconds = Math.max(1f,  d.sprint_escape_seconds);
        HATCH_MIN_DAYS = d.hatch_min_days= Math.max(0.1f, d.hatch_min_days);
        HATCH_MAX_DAYS = d.hatch_max_days= Math.max(HATCH_MIN_DAYS, d.hatch_max_days);
        HATCH_MIN_TICKS = daysToTicks(HATCH_MIN_DAYS);
        HATCH_MAX_TICKS = daysToTicks(HATCH_MAX_DAYS);
        PROXIMITY_RADIUS = d.proximity_radius_blocks = Math.max(1.0, d.proximity_radius_blocks);
        PROXIMITY_SECONDS_MIN = d.proximity_seconds_min = Math.max(1,   d.proximity_seconds_min);
        PROXIMITY_SECONDS_MAX = d.proximity_seconds_max = Math.max(PROXIMITY_SECONDS_MIN, d.proximity_seconds_max);
        NIGHT_MULTIPLIER= d.night_multiplier= Math.max(1,   d.night_multiplier);
        SHADOW_PATROL_RADIUS  = d.shadow_patrol_radius  = Math.max(1,   d.shadow_patrol_radius);
    }

    private static long daysToTicks(float days) {
        return (long)(days * 24000);
    }

    /** JSON shape — field names become the config file keys. */
    private static class Data {
        float countdown_seconds = 300f;
        float sprint_escape_seconds = 10f;
        float hatch_min_days = 2f;
        float hatch_max_days = 5f;
        double proximity_radius_blocks = 8.0;
        int proximity_seconds_min = 30;
        int proximity_seconds_max = 60;
        int night_multiplier = 2;
        int shadow_patrol_radius = 10;
    }
}
