package com.ashraf.encounter.quest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.party.PartyProgress;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

/** Quest rewards (D115): {@link #give} is one player's share; {@link #partyXp} is paid once per party. */
final class QuestRewards {
    private QuestRewards() {}

    static void give(ServerPlayer p, QuestDef def) {
        QuestDef.Rewards r = def.rewards();
        for (QuestDef.ItemReward ir : r.items()) {
            ResourceLocation id = ResourceLocation.tryParse(ir.item());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null) {
                Encounter.LOG.warn("Quest {}: reward item {} does not exist", def.title(), ir.item());
                continue;
            }
            int left = ir.count();
            while (left > 0) {
                int n = Math.min(left, item.getDefaultMaxStackSize());
                hand(p, new ItemStack(item, n));
                left -= n;
            }
        }
        if (r.xp() > 0) p.giveExperiencePoints(r.xp());
        for (QuestDef.FactionReward fr : r.factions()) {
            ResourceLocation fid = ResourceLocation.tryParse(fr.id());
            if (fid != null) Factions.add(p, fid, fr.points());
        }
        if (!r.lootTable().isBlank()) loot(p, def, r.lootTable());
        MinecraftServer server = p.getServer();
        if (server != null)
            for (String cmd : r.commands())
                server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2).withSuppressedOutput(), cmd);
    }

    static void partyXp(MinecraftServer server, UUID party, QuestDef def) {
        if (def.rewards().partyXp() > 0) PartyProgress.grant(server, party, def.rewards().partyXp(), "quest");
    }

    private static void loot(ServerPlayer p, QuestDef def, String table) {
        ResourceLocation id = ResourceLocation.tryParse(table);
        MinecraftServer server = p.getServer();
        if (id == null || server == null) return;
        LootTable t = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
        if (t == LootTable.EMPTY) {
            Encounter.LOG.warn("Quest {}: loot table {} is empty or missing", def.title(), table);
            return;
        }
        LootParams params = new LootParams.Builder(p.serverLevel()).withParameter(LootContextParams.ORIGIN, p.position())
                .withParameter(LootContextParams.THIS_ENTITY, p).withLuck(p.getLuck()).create(LootContextParamSets.CHEST);
        t.getRandomItems(params).forEach(s -> hand(p, s));
    }

    /** Into the inventory, or dropped at the player's feet when it is full. */
    private static void hand(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s) && !s.isEmpty()) p.drop(s, false);
    }
}
