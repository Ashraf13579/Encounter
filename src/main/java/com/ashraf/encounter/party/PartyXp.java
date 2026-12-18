package com.ashraf.encounter.party;

import java.util.List;

/** Pure party XP rules (0.3, D14): when XP is earned and how much. No Minecraft classes, so JUnit tests every rule. */
public final class PartyXp {
    private PartyXp() {}

    /** A member's place: dimension id and position. */
    public record Spot(String dimension, double x, double y, double z) {
        double distSqr(Spot o) {
            double dx = x - o.x, dy = y - o.y, dz = z - o.z;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    /** True when at least two of these members are in the same dimension within {@code radius} blocks of each other ("together"). */
    public static boolean together(List<Spot> members, double radius) {
        double r2 = radius * radius;
        for (int i = 0; i < members.size(); i++) {
            for (int j = i + 1; j < members.size(); j++) {
                Spot a = members.get(i), b = members.get(j);
                if (a.dimension().equals(b.dimension()) && a.distSqr(b) <= r2) return true;
            }
        }
        return false;
    }

    /** True when {@code me} has another member (from {@code others}) in the same dimension within {@code radius}. */
    public static boolean anyNear(Spot me, List<Spot> others, double radius) {
        double r2 = radius * radius;
        for (Spot o : others) if (o.dimension().equals(me.dimension()) && o.distSqr(me) <= r2) return true;
        return false;
    }

    /**
     * Party XP for a boss kill: {@code boss_base + boss_per_health x health} when at least {@code boss_min_members} members of the party
     * took part, else 0. {@code health} is the boss's own (unscaled) max health (D18).
     */
    public static long bossXp(PartyProgression.XpRules rules, int membersWhoTookPart, double health) {
        if (membersWhoTookPart < rules.bossMinMembers()) return 0;
        return Math.max(0, Math.round(rules.bossBase() + rules.bossPerHealth() * Math.max(0, health)));
    }

    /** {@code amount} with the party's {@code party_xp_bonus} (0.1 = +10%), rounded half up. */
    public static long withBonus(long amount, double bonus) {
        if (amount <= 0) return 0;
        return Math.round(amount * (1.0 + Math.max(0, bonus)));
    }

    /**
     * How much of a kill's XP may still be given this minute: the cap minus what was already earned from kills (0 = no cap).
     * Stops two players at a mob farm from levelling a party in an hour (D18).
     */
    public static long underKillCap(long earnedThisMinute, long amount, int capPerMinute) {
        if (capPerMinute <= 0) return amount;
        return Math.max(0, Math.min(amount, capPerMinute - earnedThisMinute));
    }

    /**
     * Vanilla experience with the {@code xp_bonus} perk: whole part always, the fraction as a chance ({@code roll} in [0,1)), so small
     * orbs get the right bonus on average instead of always rounding down.
     */
    public static int vanillaXpWithBonus(int amount, double bonus, double roll) {
        if (amount <= 0 || bonus <= 0) return amount;
        double exact = amount * (1.0 + bonus);
        int whole = (int) Math.floor(exact);
        return whole + (roll < exact - whole ? 1 : 0);
    }
}
