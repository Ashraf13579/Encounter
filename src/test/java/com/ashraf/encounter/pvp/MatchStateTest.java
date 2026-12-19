package com.ashraf.encounter.pvp;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MatchStateTest {
    static final UUID A = UUID.randomUUID(), B = UUID.randomUUID(), C = UUID.randomUUID(), D = UUID.randomUUID(), E = UUID.randomUUID();

    static MatchState.Rules rules(int lives, boolean score, int toWin, int overtime) {
        return new MatchState.Rules(lives, score, toWin, 100, 2000, overtime, 60, false);
    }

    static void run(MatchState s, int ticks) {
        for (int i = 0; i < ticks; i++) s.tick();
    }

    @Test
    void theCountdownBlocksDamageThenTheFightStarts() {
        MatchState s = new MatchState(rules(1, false, 0, 0), List.of(List.of(A), List.of(B)));
        assertEquals(MatchState.Phase.COUNTDOWN, s.phase());
        assertFalse(s.canHurt(A, B));
        assertNull(s.eliminate(B, A), "nobody is knocked out before the fight");
        run(s, 100);
        assertEquals(MatchState.Phase.FIGHT, s.phase());
        assertTrue(s.canHurt(A, B));
        assertEquals(100, s.ticksLeft() / 20, "2000 fight ticks = 100 s");
    }

    @Test
    void aDuelEndsWithTheLastOneStanding() {
        MatchState s = new MatchState(rules(1, false, 0, 0), List.of(List.of(A), List.of(B)));
        run(s, 100);
        MatchState.Elimination e = s.eliminate(B, A);
        assertTrue(e.out());
        assertTrue(e.firstBlood());
        assertEquals(MatchState.Phase.ENDED, s.phase());
        assertEquals(0, s.winner());
        assertEquals(1, s.kills(A));
    }

    @Test
    void team_mates_cannot_hurt_each_other_without_friendly_fire() {
        MatchState s = new MatchState(rules(1, false, 0, 0), List.of(List.of(A, C), List.of(B)));
        run(s, 100);
        assertFalse(s.canHurt(A, C));
        assertTrue(s.canHurt(A, B));
        MatchState ff = new MatchState(new MatchState.Rules(1, false, 0, 0, 100, 0, 0, true), List.of(List.of(A, C), List.of(B)));
        ff.tick();
        assertTrue(ff.canHurt(A, C));
    }

    @Test
    void livesRespawnAfterTheWaitAndTheLastLifeIsOut() {
        MatchState s = new MatchState(rules(2, false, 0, 0), List.of(List.of(A), List.of(B)));
        run(s, 100);
        MatchState.Elimination e = s.eliminate(B, A);
        assertFalse(e.out());
        assertEquals(1, e.livesLeft());
        assertTrue(s.isWaiting(B));
        assertFalse(s.canHurt(A, B), "nobody hits a waiting player");
        assertNull(s.eliminate(B, A), "nor knocks them out again");
        List<UUID> back = List.of();
        for (int i = 0; i < 60 && back.isEmpty(); i++) back = s.tick();
        assertEquals(List.of(B), back);
        assertTrue(s.active(B));
        assertTrue(s.eliminate(B, A).out());
        assertEquals(0, s.winner());
    }

    @Test
    void theLastPlayerOfATeamMakesALastStandOnce() {
        MatchState s = new MatchState(rules(1, false, 0, 0), List.of(List.of(A, C, E), List.of(B, D)));
        run(s, 100);
        assertNull(s.eliminate(A, B).lastStand(), "two still standing");
        assertEquals(E, s.eliminate(C, D).lastStand());
        assertEquals(B, s.eliminate(D, E).lastStand(), "each team gets its own");
        assertNull(s.eliminate(E, B).lastStand(), "E's team had its last stand already");
    }

    @Test
    void aScoreMatchIsWonAtTheScoreAndCountsFallsForTheOtherTeam() {
        MatchState s = new MatchState(rules(0, true, 3, 0), List.of(List.of(A), List.of(B)));
        run(s, 100);
        assertFalse(s.eliminate(B, A).out(), "unlimited lives");
        assertEquals(-1, s.livesOf(B));
        run(s, 60);
        s.eliminate(A, null);   // a fall: a point for B's team
        assertEquals(1, s.score(0));
        assertEquals(1, s.score(1));
        run(s, 60);
        s.eliminate(B, A);
        run(s, 60);
        assertEquals(MatchState.Phase.FIGHT, s.phase());
        s.eliminate(B, A);
        assertEquals(MatchState.Phase.ENDED, s.phase());
        assertEquals(0, s.winner());
    }

    @Test
    void atTheTimeLimitMoreStandingWinsAndATieGoesToOvertime() {
        MatchState s = new MatchState(rules(1, false, 0, 0), List.of(List.of(A, C), List.of(B, D)));
        run(s, 100);
        s.eliminate(B, A);
        run(s, 2000);
        assertEquals(0, s.winner(), "two standing beat one");

        MatchState t = new MatchState(rules(1, false, 0, 400), List.of(List.of(A), List.of(B)));
        run(t, 2100);
        assertEquals(MatchState.Phase.OVERTIME, t.phase());
        run(t, 200);
        assertEquals(0.5, t.overtimeProgress(), 1e-9);
        t.addDamage(B, 5);
        run(t, 200);
        assertEquals(1, t.winner(), "still level after overtime: more damage dealt wins");

        MatchState u = new MatchState(rules(1, false, 0, 0), List.of(List.of(A), List.of(B)));
        run(u, 2100);
        assertEquals(MatchState.DRAW, u.winner());
    }

    @Test
    void forfeitingEndsADuelAtOnce() {
        MatchState s = new MatchState(rules(3, false, 0, 0), List.of(List.of(A), List.of(B)));
        assertTrue(s.forfeit(A).out(), "even in the countdown and with lives left");
        assertEquals(1, s.winner());
        assertNull(s.forfeit(A));
    }

    @Test
    void aTeamOfNobodyOrAPlayerOnBothSidesIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new MatchState(rules(1, false, 0, 0), List.of(List.of(A), List.of())));
        assertThrows(IllegalArgumentException.class, () -> new MatchState(rules(1, false, 0, 0), List.of(List.of(A), List.of(A))));
    }
}
