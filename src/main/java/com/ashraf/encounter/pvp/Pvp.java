package com.ashraf.encounter.pvp;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.npc.JsonRegistry;
import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 0.9 PvP matches (D150 to D162): arena and mode files, matches, challenges and the queue, the fight HUD, snapshots and stats.
 * {@link #register} is the one line in {@code Encounter}.
 */
public final class Pvp {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Encounter.MOD_ID);

    /** What a player brought into a match (D154); empty when not in one. Saved with the player. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> SNAPSHOT = ATTACHMENTS.register("pvp_snapshot",
            () -> AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC).build());
    /** Wins, losses and draws per match type ("duel.win"), D158. */
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Map<String, Integer>>> STATS = ATTACHMENTS.register("pvp_stats",
            () -> AttachmentType.<Map<String, Integer>>builder(() -> Map.of()).serialize(Codec.unboundedMap(Codec.STRING, Codec.INT)).copyOnDeath().build());

    /** The tag on a boss spawned for a match: no loot, no XP, no participants (D157). */
    public static final String MATCH_BOSS_TAG = "encounter_match_boss";

    public static final JsonRegistry<ArenaDef> ARENAS = new JsonRegistry<>("encounter/pvp/arena", ArenaDef.CODEC, "PvP arena");
    public static final JsonRegistry<ModeDef> MODES = new JsonRegistry<>("encounter/pvp/mode", ModeDef.CODEC, "PvP mode");

    private Pvp() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(ARENAS);
            e.addListener(MODES);
        });
        PvpNet.register(modBus);
        Matches.register();
        PvpCommands.register();
    }

    /** Problems for {@code /encounter errors}. */
    public static List<String> problems() {
        List<String> out = new ArrayList<>();
        ARENAS.errors().forEach((id, err) -> out.add("PvP arena " + id + ": " + err));
        MODES.errors().forEach((id, err) -> out.add("PvP mode " + id + ": " + err));
        ARENAS.all().forEach((id, a) -> {
            for (var m : a.modes()) if (MODES.get(m).isEmpty()) out.add("PvP arena " + id + ": unknown mode " + m);
        });
        MODES.all().forEach((id, m) -> {
            m.boss().ifPresent(b -> {
                if (com.ashraf.encounter.boss.BossRegistry.get(b.id()).isEmpty()) out.add("PvP mode " + id + ": unknown boss " + b.id());
            });
            for (var r : m.rewards()) {
                if (com.ashraf.encounter.faction.FactionRegistry.get(r.faction()).isEmpty()) out.add("PvP mode " + id + ": unknown faction " + r.faction());
            }
        });
        return out;
    }
}
