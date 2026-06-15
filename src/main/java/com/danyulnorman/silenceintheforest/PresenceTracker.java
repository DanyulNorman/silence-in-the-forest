package com.danyulnorman.silenceintheforest;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class PresenceTracker {
    public static float COUNTDOWN_SECONDS    = 300f;
    // How long to sprint continuously to escape the mark
    public static final float SPRINT_ESCAPE_SECONDS = 10f;

    /** Debug override — also clamps any active countdowns to the new ceiling. */
    public static void setCountdownSeconds(float seconds) {
        COUNTDOWN_SECONDS = seconds;
        countdowns.replaceAll((uuid, remaining) -> Math.min(remaining, seconds));
    }

    private static final Set<UUID> marked  = new HashSet<>();
    private static final Set<UUID> immune  = new HashSet<>();
    // Remaining death countdown seconds per player
    private static final Map<UUID, Float> countdowns   = new HashMap<>();
    // Accumulated continuous sprint seconds per player — resets on any non-sprint tick
    private static final Map<UUID, Float> sprintTimers = new HashMap<>();

    public static void mark(UUID uuid) {
        if (!marked.contains(uuid)) {
            countdowns.put(uuid, COUNTDOWN_SECONDS);
        }
        marked.add(uuid);
    }

    public static void unmark(UUID uuid) {
        marked.remove(uuid);
        countdowns.remove(uuid);
        sprintTimers.remove(uuid);
    }

    public static boolean isMarked(UUID uuid) { return marked.contains(uuid); }
    public static Set<UUID> getAll() { return Collections.unmodifiableSet(marked); }

    public static boolean isImmune(UUID uuid) { return immune.contains(uuid); }

    /** Toggles immunity. Returns true if immunity was just enabled, false if disabled. */
    public static boolean toggleImmune(UUID uuid) {
        if (immune.remove(uuid)) return false;
        immune.add(uuid);
        return true;
    }

    public static float getRemaining(UUID uuid) {
        return countdowns.getOrDefault(uuid, 0f);
    }

    /**
     * Decrements the countdown by deltaSeconds. Returns true if the timer just expired.
     * Caller is responsible for killing the player and calling unmark().
     */
    public static boolean tickCountdown(UUID uuid, float deltaSeconds) {
        if (!countdowns.containsKey(uuid)) return false;
        float remaining = countdowns.get(uuid) - deltaSeconds;
        if (remaining <= 0f) {
            countdowns.remove(uuid);
            return true;
        }
        countdowns.put(uuid, remaining);
        return false;
    }

    /**
     * Accumulates sprint time. Returns true if the player has sprinted long enough to escape.
     * Call resetSprintTimer() when the player stops sprinting.
     */
    public static boolean tickSprint(UUID uuid, float deltaSeconds) {
        float accumulated = sprintTimers.getOrDefault(uuid, 0f) + deltaSeconds;
        if (accumulated >= SPRINT_ESCAPE_SECONDS) {
            sprintTimers.remove(uuid);
            return true;
        }
        sprintTimers.put(uuid, accumulated);
        return false;
    }

    public static void resetSprintTimer(UUID uuid) {
        sprintTimers.remove(uuid);
    }
}
