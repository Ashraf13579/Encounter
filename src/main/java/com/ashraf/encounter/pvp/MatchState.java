package com.ashraf.encounter.pvp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The rules of one running match, without the world (D152, D153, D156, D159): two teams, lives, eliminations, score, the clock
 * and who wins. Pure logic, no Minecraft imports, so JUnit tests it. {@link Match} applies what it decides to real players.
 */
public final class MatchState {
    public enum Phase { COUNTDOWN, FIGHT, OVERTIME, ENDED }

    /**
     * @param lives       lives per player, 0 = unlimited (only with {@code score})
     * @param score       true: a team wins at {@code scoreToWin} eliminations; false: the last team standing wins
     * @param friendlyFire team-mates can hurt each other
     */
    public record Rules(int lives, boolean score, int scoreToWin, int countdownTicks, int fightTicks, int overtimeTicks,
                        int respawnTicks, boolean friendlyFire) {}

    /** What one elimination did, for {@link Match} to show and apply. */
    public record Elimination(UUID victim, UUID killer, boolean out, int livesLeft, boolean firstBlood, UUID lastStand) {}

    public static final int TEAMS = 2;
    /** {@link #winner()} before the end. */
    public static final int UNDECIDED = -2;
    public static final int DRAW = -1;

    private final Rules rules;
    private final List<List<UUID>> teams;
    private final Map<UUID, Integer> teamOf = new HashMap<>();
    private final Map<UUID, Integer> lives = new HashMap<>();
    private final Set<UUID> out = new HashSet<>();
    private final Map<UUID, Integer> waiting = new LinkedHashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Double> damage = new HashMap<>();
    private final int[] score = new int[TEAMS];
    private final boolean[] lastStandGiven = new boolean[TEAMS];
    private boolean firstBlood;
    private Phase phase = Phase.COUNTDOWN;
    private int ticks;
    private int winner = UNDECIDED;

    public MatchState(Rules rules, List<List<UUID>> teams) {
        if (teams.size() != TEAMS) throw new IllegalArgumentException("a match has two teams");
        this.rules = rules;
        List<List<UUID>> t = new ArrayList<>();
        for (int i = 0; i < TEAMS; i++) {
            if (teams.get(i).isEmpty()) throw new IllegalArgumentException("team " + i + " is empty");
            t.add(List.copyOf(teams.get(i)));
            for (UUID u : teams.get(i)) {
                if (teamOf.put(u, i) != null) throw new IllegalArgumentException("a player is on both teams");
                lives.put(u, rules.lives());
            }
        }
        this.teams = List.copyOf(t);
        if (rules.countdownTicks() <= 0) phase = Phase.FIGHT;
    }

    public Rules rules() { return rules; }
    public List<List<UUID>> teams() { return teams; }
    public Phase phase() { return phase; }
    public int ticks() { return ticks; }
    public int winner() { return winner; }
    public boolean has(UUID u) { return teamOf.containsKey(u); }
    /** The player's team, or -1. */
    public int teamOf(UUID u) { return teamOf.getOrDefault(u, -1); }
    public boolean isOut(UUID u) { return out.contains(u); }
    public boolean isWaiting(UUID u) { return waiting.containsKey(u); }
    /** In the fight right now: in the match, not out and not waiting to respawn. */
    public boolean active(UUID u) { return has(u) && !out.contains(u) && !waiting.containsKey(u); }
    /** Lives left; -1 when unlimited. */
    public int livesOf(UUID u) { return rules.lives() == 0 ? -1 : lives.getOrDefault(u, 0); }
    public int score(int team) { return score[team]; }
    public int kills(UUID u) { return kills.getOrDefault(u, 0); }
    public double damage(UUID u) { return damage.getOrDefault(u, 0.0); }
    public boolean fighting() { return phase == Phase.FIGHT || phase == Phase.OVERTIME; }

    /** Players of a team not out for good (standing or waiting to respawn). */
    public int standing(int team) {
        int n = 0;
        for (UUID u : teams.get(team)) if (!out.contains(u)) n++;
        return n;
    }

    /** Ticks left in the current timed phase (countdown, fight or overtime); 0 when ended. */
    public int ticksLeft() {
        return switch (phase) {
            case COUNTDOWN -> rules.countdownTicks() - ticks;
            case FIGHT -> rules.countdownTicks() + rules.fightTicks() - ticks;
            case OVERTIME -> rules.countdownTicks() + rules.fightTicks() + rules.overtimeTicks() - ticks;
            case ENDED -> 0;
        };
    }

    /** May {@code attacker} hurt {@code victim}? Only two active players of this match, during the fight, opponents or with friendly fire. */
    public boolean canHurt(UUID attacker, UUID victim) {
        if (!fighting() || !active(attacker) || !active(victim)) return false;
        if (attacker.equals(victim)) return true;
        return rules.friendlyFire() || teamOf(attacker) != teamOf(victim);
    }

    public void addDamage(UUID attacker, double amount) {
        if (has(attacker) && amount > 0) damage.merge(attacker, amount, Double::sum);
    }

    /**
     * An active player is knocked out (D153), by {@code killer} (another match player, or null for the world or a boss). Returns
     * what happened, or null when the player was not active in the fight.
     */
    public Elimination eliminate(UUID victim, UUID killer) {
        return knockOut(victim, killer, false);
    }

    /** Leaving (a command or a logout) puts the player out for good, whatever their lives. Null when already out. */
    public Elimination forfeit(UUID player) {
        if (!has(player) || out.contains(player) || phase == Phase.ENDED) return null;
        return knockOut(player, null, true);
    }

    private Elimination knockOut(UUID victim, UUID killer, boolean forfeit) {
        if (!forfeit && (!fighting() || !active(victim))) return null;
        int team = teamOf(victim);
        if (killer != null && (!has(killer) || killer.equals(victim))) killer = null;
        boolean byOpponent = killer != null && teamOf(killer) != team;
        if (byOpponent) kills.merge(killer, 1, Integer::sum);
        boolean first = false;
        if (byOpponent && !firstBlood) {
            firstBlood = true;
            first = true;
        }
        // a point for the other team, in a score match: an opponent's kill, or a fall, the wall or a boss (not a team-mate's hit)
        if (rules.score() && (byOpponent || killer == null) && !forfeit) score[1 - team]++;
        int left;
        boolean gone;
        if (forfeit) {
            gone = true;
            left = 0;
        } else if (rules.lives() == 0) {
            gone = false;
            left = -1;
        } else {
            left = lives.getOrDefault(victim, 1) - 1;
            lives.put(victim, left);
            gone = left <= 0;
        }
        waiting.remove(victim);
        if (gone) out.add(victim);
        else waiting.put(victim, rules.respawnTicks());
        UUID stand = null;
        if (!rules.score() && teams.get(team).size() > 1 && !lastStandGiven[team]) {
            List<UUID> left1 = new ArrayList<>();
            for (UUID u : teams.get(team)) if (!out.contains(u)) left1.add(u);
            if (left1.size() == 1) {
                stand = left1.get(0);
                lastStandGiven[team] = true;
            }
        }
        decide();
        return new Elimination(victim, killer, gone, left, first, stand);
    }

    /**
     * One tick. Returns the players whose respawn wait ended this tick (to be put back at their spawn). Moves countdown to fight,
     * fight to overtime, and decides the winner at the end of time.
     */
    public List<UUID> tick() {
        if (phase == Phase.ENDED) return List.of();
        ticks++;
        if (phase == Phase.COUNTDOWN && ticks >= rules.countdownTicks()) phase = Phase.FIGHT;
        List<UUID> back = new ArrayList<>();
        if (fighting()) {
            var it = waiting.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                int t = e.getValue() - 1;
                if (t <= 0) {
                    it.remove();
                    back.add(e.getKey());
                } else e.setValue(t);
            }
        }
        if (phase == Phase.FIGHT && ticks >= rules.countdownTicks() + rules.fightTicks()) {
            if (rules.overtimeTicks() > 0 && leader(false) == DRAW) phase = Phase.OVERTIME;
            else end(leader(true));
        } else if (phase == Phase.OVERTIME && ticks >= rules.countdownTicks() + rules.fightTicks() + rules.overtimeTicks()) {
            end(leader(true));
        }
        return back;
    }

    /** The overtime's progress, 0 at its start to 1 at its end (for the closing dome); 0 outside overtime. */
    public double overtimeProgress() {
        if (phase != Phase.OVERTIME || rules.overtimeTicks() <= 0) return 0;
        return Math.min(1, (ticks - rules.countdownTicks() - rules.fightTicks()) / (double) rules.overtimeTicks());
    }

    /** Ends the match now: a winning team, or {@link #DRAW} (an operator's stop). */
    public void end(int team) {
        if (phase == Phase.ENDED) return;
        phase = Phase.ENDED;
        winner = team;
    }

    /** A win the moment it happens: a team with nobody left, or a team at the score. */
    private void decide() {
        boolean a = standing(0) == 0, b = standing(1) == 0;
        if (a && b) end(DRAW);
        else if (a) end(1);
        else if (b) end(0);
        else if (rules.score() && rules.scoreToWin() > 0) {
            if (score[0] >= rules.scoreToWin()) end(0);
            else if (score[1] >= rules.scoreToWin()) end(1);
        }
    }

    /**
     * Who leads at the end of time: the score (score matches), then players standing, then lives left, then (with {@code byDamage})
     * damage dealt. Overtime starts when the first three are level.
     */
    int leader(boolean byDamage) {
        if (rules.score() && score[0] != score[1]) return score[0] > score[1] ? 0 : 1;
        if (standing(0) != standing(1)) return standing(0) > standing(1) ? 0 : 1;
        if (rules.lives() > 0) {
            int la = livesTotal(0), lb = livesTotal(1);
            if (la != lb) return la > lb ? 0 : 1;
        }
        if (!byDamage) return DRAW;
        double da = damageTotal(0), db = damageTotal(1);
        if (Math.abs(da - db) > 1e-6) return da > db ? 0 : 1;
        return DRAW;
    }

    private int livesTotal(int team) {
        int n = 0;
        for (UUID u : teams.get(team)) n += Math.max(0, lives.getOrDefault(u, 0));
        return n;
    }

    public double damageTotal(int team) {
        double n = 0;
        for (UUID u : teams.get(team)) n += damage(u);
        return n;
    }
}
