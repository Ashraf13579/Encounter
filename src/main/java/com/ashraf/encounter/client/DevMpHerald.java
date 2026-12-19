package com.ashraf.encounter.client;

import com.ashraf.encounter.dialogue.DialogueServer;
import com.ashraf.encounter.npc.Npcs;
import com.ashraf.encounter.npc.QuestGiverEntity;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.quest.PartyQuestData;
import com.ashraf.encounter.quest.QuestBook;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import org.lwjgl.glfw.GLFW;

/**
 * DEV ONLY: the two-player herald step of {@link DevMpPair} (0.8, D138), after {@link DevMpQuest} finished the party's court. Dev talks
 * to the Hollow Herald on its own client and takes An Audience with the King for the party through the dialogue screen; then Dev2
 * talks to him on its own client and must hear where the party is (the audience under way), so the party's state is shared.
 * Results: {@code [MP] RESULT} lines (host and guest).
 */
final class DevMpHerald {
    private DevMpHerald() {}

    private static final String AUDIENCE = "encounter:hollow_king/audience";
    private static volatile int herald = -1;

    static int run(Minecraft mc, MinecraftServer server, int t) {
        DevMpPair.at(t, () -> DevMpPair.both(server, (a, b) -> {
            // within use reach (3 blocks) of both: Dev2 steps beside Dev, the herald 2.5 blocks in front of them, facing them
            b.teleportTo(a.serverLevel(), a.getX() + 1.2, a.getY(), a.getZ(), 180f, 10f);
            a.teleportTo(a.serverLevel(), a.getX(), a.getY(), a.getZ(), 180f, 10f);
            QuestGiverEntity n = Npcs.QUEST_GIVER.get().create(a.serverLevel());
            n.moveTo(a.getX() + 0.6, DevMpPair.groundY, a.getZ() - 2.5, 0f, 0f);
            n.setYHeadRot(0f);
            n.apply("encounter:hollow_herald", Npcs.PRESETS.get("encounter:hollow_herald").orElseThrow());
            a.serverLevel().addFreshEntity(n);
            herald = n.getId();
        }));
        DevMpPair.at(t + 10, () -> talk(mc));
        DevMpPair.at(t + 22, () -> {
            String node = mc.screen instanceof DialogueScreen d ? d.current().node() : "no screen";
            DevMpPair.result("Dev talks to the herald: the party's court is done, he offers the audience", node.equals("audience_offer"), node);
            if (mc.screen instanceof DialogueScreen d && d.nextButton() != null) press(d, d.nextButton());
        });
        DevMpPair.at(t + 26, () -> choose(mc, "We are ready"));
        DevMpPair.at(t + 36, () -> DevMpPair.both(server, (a, b) -> {
            DevMpPair.result("Dev takes the audience for the party in dialogue", book(server, a).isActive(AUDIENCE), "");
            b.sendSystemMessage(Component.literal("[rig] herald " + herald));
        }));
        DevMpPair.at(t + 38, () -> DevMpPair.shot(mc, "host_herald"));
        DevMpPair.at(t + 40, () -> { if (mc.screen != null) mc.screen.onClose(); });
        DevMpPair.at(t + 62, () -> DevMpPair.both(server, (a, b) -> {
            var talk = DialogueServer.talk(b);
            DevMpPair.result("the server has Dev2 talking to the herald, at the audience under way", talk != null && talk.node().equals("audience_wait"),
                    talk == null ? "no talk" : talk.node());
        }));
        DevMpPair.at(t + 75, () -> DevMpPair.both(server, (a, b) -> {
            Entity n = a.serverLevel().getEntity(herald);
            if (n != null) n.discard();
        }));
        return t + 80;
    }

    /** Guest side: Dev2 uses the herald on its own client; its screen must show where the party is. */
    static void guestTalk(Minecraft mc, int id) {
        herald = id;
        talk(mc);
        DevMpPair.at(DevMpPair.clock + 12, () -> {
            String node = mc.screen instanceof DialogueScreen d ? d.current().node() : "no screen";
            DevMpPair.result("guest's own client: the herald knows the party took the audience", node.equals("audience_wait"), node);
            DevMpPair.shot(mc, "guest_herald");
        });
        DevMpPair.at(DevMpPair.clock + 30, () -> { if (mc.screen != null) mc.screen.onClose(); });
    }

    private static void talk(Minecraft mc) {
        Entity n = mc.level == null ? null : mc.level.getEntity(herald);
        if (n != null && mc.gameMode != null) mc.gameMode.interact(mc.player, n, InteractionHand.MAIN_HAND);
    }

    private static void press(DialogueScreen d, Button b) {
        double x = b.getX() + b.getWidth() / 2.0, y = b.getY() + b.getHeight() / 2.0;
        d.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        d.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void choose(Minecraft mc, String text) {
        if (!(mc.screen instanceof DialogueScreen d)) return;
        for (Button b : d.choices()) {
            String m = b.getMessage().getString();
            if (m.substring(m.indexOf(' ') + 1).startsWith(text)) press(d, b);
        }
    }

    private static QuestBook book(MinecraftServer server, ServerPlayer p) {
        PartyBook.Party party = Parties.book(server).partyOf(p.getUUID());
        return party == null ? QuestBook.EMPTY : PartyQuestData.get(server).book(party.id);
    }
}
