package com.danyulnorman.silenceintheforest;

import net.minecraft.resources.ResourceLocation;

public class SifPackets {
    public static final ResourceLocation MARK_SYNC =
            new ResourceLocation("silence_in_the_forest", "mark_sync");
    // Debug packet: sends active tree roots + infected block positions to client
    public static final ResourceLocation TREE_DEBUG_SYNC =
            new ResourceLocation("silence_in_the_forest", "tree_debug_sync");
}
