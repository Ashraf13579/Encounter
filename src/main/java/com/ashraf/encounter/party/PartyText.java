package com.ashraf.encounter.party;

/** Pure texts for the party screen: the party's age and perk descriptions. No Minecraft classes. */
public final class PartyText {
    private PartyText() {}

    /** "together for ..." text: "less than a minute", "1 minute", "5 minutes", "3 hours", "2 days". */
    public static String age(long ms) {
        long minutes = Math.max(0, ms) / 60_000;
        if (minutes < 1) return "less than a minute";
        if (minutes < 60) return plural(minutes, "minute");
        long hours = minutes / 60;
        if (hours < 24) return plural(hours, "hour");
        return plural(hours / 24, "day");
    }

    private static String plural(long n, String unit) {
        return n + " " + unit + (n == 1 ? "" : "s");
    }

    /** 1 to I, 2 to II ... 10 to X; above 10 the number. */
    public static String roman(int n) {
        String[] r = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return n >= 1 && n <= 10 ? r[n - 1] : Integer.toString(n);
    }

    /** "minecraft:night_vision" to "Night Vision". */
    public static String effectName(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** A short player-facing description of a perk, short enough for the screen's perk column ({@code name} from the JSON wins when set). */
    public static String describe(PartyProgression.PerkDef p) {
        if (!p.name().isEmpty()) return p.name();
        return switch (p.type()) {
            case "aura" -> effectName(p.effect()) + " " + roman(p.amplifier() + 1) + " aura (" + fmt(p.radius()) + " blocks)";
            case "boss_loot_bonus" -> pct(p.amount()) + " chance of extra boss loot";
            case "party_xp_bonus" -> "+" + pct(p.amount()) + " party XP";
            case "max_size_bonus" -> "+" + (int) Math.round(p.amount()) + " party slot" + (Math.round(p.amount()) == 1 ? "" : "s");
            case "xp_bonus" -> "+" + pct(p.amount()) + " experience near party";
            default -> p.type();
        };
    }

    private static String pct(double fraction) {
        return fmt(fraction * 100) + "%";
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? Long.toString(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }
}
