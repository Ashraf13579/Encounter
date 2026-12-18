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

    // ---- 0.3: name, age, XP, decline, size bonus ----

    @Test void theLeaderRenamesWithinTheRules() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0);
        book.accept(b, 0);
        assertEquals(Status.NOT_LEADER, book.rename(b, "Night Watch").status());
        assertTrue(book.rename(a, "  Night Watch  ").ok());
        assertEquals("Night Watch", book.partyOf(b).name(), "trimmed");
        assertEquals(Status.INVALID_NAME, book.rename(a, "   ").status());
        assertEquals(Status.INVALID_NAME, book.rename(a, "x".repeat(PartyBook.MAX_NAME + 1)).status());
        assertEquals(Status.INVALID_NAME, book.rename(a, "\u00a7cRed").status(), "no formatting codes");
        assertEquals(Status.INVALID_NAME, book.rename(a, "tab\there").status(), "no control characters");
        assertTrue(book.rename(a, "x".repeat(PartyBook.MAX_NAME)).ok(), "exactly the maximum is fine");
        assertEquals(Status.NOT_IN_PARTY, book.rename(c, "Solo").status());
    }

    @Test void declineDropsTheInviteAndTellsWhoSentIt() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 1000);
        assertEquals(a, book.pendingInviter(b, 2000));
        assertNull(book.pendingInviter(b, 1000 + PartyBook.INVITE_MS + 1), "an expired invite has no inviter");
        assertTrue(book.decline(b).ok());
        assertNull(book.pendingInvite(b, 2000));
        assertEquals(Status.NO_INVITE, book.accept(b, 2000).status(), "a declined invite cannot be accepted");
        assertEquals(Status.NO_INVITE, book.decline(b).status());
    }

    @Test void createRemembersWhenAndXpAddsUpWithoutOverflow() {
        PartyBook book = new PartyBook(6);
        UUID id = book.create(a, 12345).party().id;
        assertEquals(12345, book.partyOf(a).createdAt());
        assertEquals(0, book.partyOf(a).xp());
        assertEquals(50, book.addXp(id, 50));
        assertEquals(Long.MAX_VALUE, book.addXp(id, Long.MAX_VALUE), "saturates instead of wrapping");
        assertEquals(-1, book.addXp(UUID.randomUUID(), 5), "unknown party");
        assertEquals(book.partyOf(a), book.byId(id));
    }

    @Test void theSizeBonusPerkAddsSlotsButNeverPastTheCeiling() {
        PartyBook book = new PartyBook(2);
        book.invite(a, b, 0);
        book.accept(b, 0);
        assertEquals(Status.FULL, book.invite(a, c, 0).status());
        book.setSizeBonus(p -> 1);
        assertTrue(book.invite(a, c, 0).ok());
        assertTrue(book.accept(c, 0).ok(), "three members with one bonus slot");
        assertEquals(Status.FULL, book.invite(a, d, 0).status());
        book.setSizeBonus(p -> 1000);
        assertEquals(PartyBook.MAX_PARTY, book.maxSizeOf(book.partyOf(a)));
        book.setSizeBonus(null);
        assertEquals(2, book.maxSizeOf(book.partyOf(a)), "no bonus: the server limit (members over it stay, nobody joins)");
    }

    @Test void restoreKeepsNameAgeAndXpAndDropsABadName() {
        PartyBook book = new PartyBook(6);
        UUID p1 = UUID.randomUUID(), p2 = UUID.randomUUID();
        book.restore(p1, a, List.of(a, b), true, "Night Watch", 777, 4200);
        book.restore(p2, c, List.of(c), false, "\u00a7kbad", 1, -5);
        assertEquals("Night Watch", book.partyOf(b).name());
        assertEquals(777, book.partyOf(a).createdAt());
        assertEquals(4200, book.partyOf(a).xp());
        assertEquals("", book.partyOf(c).name(), "an invalid saved name becomes no name");
        assertEquals(0, book.partyOf(c).xp(), "negative saved XP becomes 0");
    }

    @Test void namesRefuseInvisibleFormatCharacters() {
        assertEquals("Night Watch", PartyBook.cleanName("  Night Watch "));
        assertNull(PartyBook.cleanName("ab\u202Ecd"), "right-to-left override");
        assertNull(PartyBook.cleanName("a\u200Bb"), "zero-width space");
        assertNull(PartyBook.cleanName("\u00a7cRed"), "formatting code");
    }

    @Test void invitedToListsOpenInvitesOfOneParty() {
        PartyBook book = new PartyBook(6);
        book.invite(a, b, 0);
        book.invite(a, c, 0);
        UUID party = book.partyOf(a).id;
        assertEquals(2, book.invitedTo(party).size());
        assertTrue(book.invitedTo(party).containsAll(List.of(b, c)));
        book.disband(a);
        assertTrue(book.invitedTo(party).isEmpty());
    }
}
