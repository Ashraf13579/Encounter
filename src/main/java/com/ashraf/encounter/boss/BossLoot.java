package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Rolls and hands out a boss's loot. */
final class BossLoot {
    private BossLoot() {}

    /** Rolls every entry once. Unknown items are skipped with a warning. */
    static List<ItemStack> roll(LootDef loot, RandomSource random) {
        List<ItemStack> out = new ArrayList<>();
        for (LootDef.Entry e : loot.entries()) {
            if (random.nextDouble() >= e.chance()) continue;
            ResourceLocation id = ResourceLocation.tryParse(e.item());
            Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
            if (item == null) {
                Encounter.LOG.warn("loot: unknown item {}", e.item());
                continue;
            }
            int count = e.min() + (e.max() > e.min() ? random.nextInt(e.max() - e.min() + 1) : 0);
            out.add(new ItemStack(item, count));
        }
        return out;
    }

    /** {@code drop}: everything falls at the boss. {@code per_player}: each participant (damage dealers and their nearby party, D9) gets their own roll. */
    static void award(BossEntity boss, ServerLevel level, LootDef loot, java.util.Set<UUID> participants) {
        if (loot.mode().equals("per_player")) {
            for (UUID id : participants) {
                ServerPlayer p = com.ashraf.encounter.party.Parties.player(level.getServer(), id);
                if (p == null || p.level() != level || p.distanceToSqr(boss) > 128 * 128) continue;
                // the boss_loot_bonus party perk (0.3, D15): a chance of one extra roll for this player
                double extra = com.ashraf.encounter.party.PartyProgress.bossLootChance(level.getServer(), id);
                int rolls = extra > 0 && boss.getRandom().nextDouble() < extra ? 2 : 1;
                for (int r = 0; r < rolls; r++) {
                    for (ItemStack s : roll(loot, boss.getRandom())) {
                        if (!p.getInventory().add(s)) p.drop(s, false);
                    }
                }
            }
        } else {
            for (ItemStack s : roll(loot, boss.getRandom())) boss.spawnAtLocation(s);
        }
    }
}
