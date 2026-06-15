package com.danyulnorman.silenceintheforest;

public class SifConfig {
    // Set to true to render red/magenta outlines on active trees and infected logs
    public static boolean DEBUG_TREES = false;

    public static float TREE_ACTIVATION_RATE     = 0.05f;  // 1 in 20 oak trees in forest biomes
    public static double PROXIMITY_RADIUS        = 8.0;    // blocks from tree root to trigger mark
    public static int    PROXIMITY_SECONDS_MIN   = 30;     // min seconds near tree before marked
    public static int    PROXIMITY_SECONDS_MAX   = 60;     // max seconds near tree before marked (2× at night)
    public static long   HATCH_MIN_TICKS         = 48000L; // 2 in-game days
    public static long   HATCH_MAX_TICKS         = 120000L; // 5 in-game days
    public static float  HATCH_CHANCE            = 0.35f;  // probability an infected block placed will hatch
    public static double SPREAD_RADIUS           = 20.0;   // blocks for cluster spreading
    public static float  SPREAD_CHANCE           = 0.05f;  // probability per marking event
}
