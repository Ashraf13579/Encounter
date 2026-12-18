package com.ashraf.encounter.core.events;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** A player's points in a faction changed. Tiers are the tier names before and after (they may be equal). Server side. */
public final class AlignmentChangedEvent extends Event {
    private final ServerPlayer player;
    private final ResourceLocation faction;
    private final int oldPoints, newPoints;
    private final String oldTier, newTier;

    public AlignmentChangedEvent(ServerPlayer player, ResourceLocation faction, int oldPoints, int newPoints, String oldTier, String newTier) {
        this.player = player;
        this.faction = faction;
        this.oldPoints = oldPoints;
        this.newPoints = newPoints;
        this.oldTier = oldTier;
        this.newTier = newTier;
    }

    public ServerPlayer getPlayer() { return player; }
    public ResourceLocation getFaction() { return faction; }
    public int getOldPoints() { return oldPoints; }
    public int getNewPoints() { return newPoints; }
    public String getOldTier() { return oldTier; }
    public String getNewTier() { return newTier; }
    public boolean tierChanged() { return !oldTier.equals(newTier); }
}
