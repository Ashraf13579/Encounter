package com.ashraf.encounter.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ashraf.encounter.party.PartyBook.Status;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PartyBookTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID(), d = UUID.randomUUID();

    @Test void inviteMakesAPartyAndAcceptJoinsIt() {
        PartyBook book = new PartyBook(6);
        assertTrue(book.invite(a, b, 0).ok());
        assertEquals(a, book.partyOf(a).leader(), "the inviter leads the new party");
        assertTrue(book.accept(b, 1000).ok());
        assertTrue(book.sameParty(a, b));
        assertEquals(List.of(a, b), book.partyOf(a).members());
    }

    @Test void invitesExpireAfterSixtySeconds() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0);
        assertEquals(Status.INVITE_EXPIRED, book.accept(b, PartyBook.INVITE_MS + 1).status());
        assertNull(book.partyOf(b));
        assertEquals(Status.NO_INVITE, book.accept(b, 0).status(), "an expired invite is used up");
    }

    @Test void onlyTheLeaderInvitesKicksAndChangesFriendlyFire() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0);
        book.accept(b, 0);
        assertEquals(Status.NOT_LEADER, book.invite(b, c, 0).status());
        assertEquals(Status.NOT_LEADER, book.kick(b, a).status());
        assertEquals(Status.NOT_LEADER, book.setFriendlyFire(b, true).status());
        assertEquals(Status.NOT_LEADER, book.disband(b).status());
    }

    @Test void fullPartiesRefuse() {
        PartyBook book = new PartyBook(2);
        book.invite(a, b, 0);
        book.accept(b, 0);
        assertEquals(Status.FULL, book.invite(a, c, 0).status());
    }

    @Test void inviteBeforeFullThenFullAtAcceptRefuses() {
        PartyBook book = new PartyBook(2);
        book.invite(a, b, 0);
        book.invite(a, c, 0);
        assertTrue(book.accept(b, 0).ok());
        assertEquals(Status.FULL, book.accept(c, 0).status());
    }

    @Test void leaderLeavingHandsOverAndLastLeavingDisbands() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        book.invite(a, c, 0); book.accept(c, 0);
        assertTrue(book.leave(a).ok());
        assertEquals(b, book.partyOf(b).leader(), "the next member leads");
        book.leave(b);
        book.leave(c);
        assertTrue(book.all().isEmpty(), "the last member leaving disbands the party");
    }

    @Test void kickRemovesAndDisbandRemovesEveryone() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        book.invite(a, c, 0); book.accept(c, 0);
        assertTrue(book.kick(a, b).ok());
        assertNull(book.partyOf(b));
        assertEquals(Status.TARGET_NOT_IN_YOUR_PARTY, book.kick(a, d).status());
        assertEquals(Status.SELF, book.kick(a, a).status());
        assertEquals(List.of(a, c), book.disband(a).leftOrJoined());
        assertNull(book.partyOf(a));
        assertNull(book.partyOf(c));
    }

    @Test void disbandingCancelsOpenInvites() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0);
        book.disband(a);
        assertNull(book.pendingInvite(b, 0));
        assertEquals(Status.NO_INVITE, book.accept(b, 0).status());
    }

    @Test void friendlyFireIsBlockedInsideAPartyUntilTurnedOn() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        assertTrue(book.blocksDamage(a, b));
        assertFalse(book.blocksDamage(a, c), "strangers can still fight");
        assertFalse(book.blocksDamage(a, a), "self damage (falling, own explosions) is not touched");
        book.setFriendlyFire(a, true);
        assertFalse(book.blocksDamage(a, b));
    }

    @Test void cannotJoinTwoPartiesOrInviteSomeoneInAParty() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        book.create(c);
        assertEquals(Status.TARGET_IN_PARTY, book.invite(c, b, 0).status());
        assertEquals(Status.ALREADY_IN_PARTY, book.create(a).status());
        assertEquals(Status.SELF, book.invite(c, c, 0).status());
    }

    @Test void promoteChangesTheLeader() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        assertTrue(book.promote(a, b).ok());
        assertEquals(b, book.partyOf(a).leader());
    }

    @Test void restoreSkipsPlayersAlreadyInAParty() {
        PartyBook book = new PartyBook(6);
        UUID p1 = UUID.randomUUID(), p2 = UUID.randomUUID();
        book.restore(p1, a, List.of(a, b), false);
        book.restore(p2, c, List.of(c, b), true);   // b is already in p1: a corrupt save must not duplicate them
        assertEquals(p1, book.partyOf(b).id);
        assertEquals(List.of(c), book.partyOf(c).members());
        assertTrue(book.partyOf(c).friendlyFire());
    }

    @Test void promoteReportsNobodyJoining() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        assertTrue(book.promote(a, b).leftOrJoined().isEmpty(), "a promotion must not look like a join (review C25)");
    }

    @Test void aLeaderWhoGoesOfflineHandsOverToAnOnlineMember() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0); book.accept(b, 0);
        book.invite(a, c, 0); book.accept(c, 0);
        assertEquals(c, book.handOverFrom(a, id -> id.equals(c)), "b is offline, so c leads");
        assertEquals(c, book.partyOf(a).leader());
        assertNull(book.handOverFrom(b, id -> true), "b is not the leader: nothing changes");
        assertNull(book.handOverFrom(c, id -> false), "nobody else online: the leader stays");
        assertEquals(c, book.partyOf(a).leader());
    }
}
