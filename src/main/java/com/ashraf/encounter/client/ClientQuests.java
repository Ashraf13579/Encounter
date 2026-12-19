package com.ashraf.encounter.client;

import com.ashraf.encounter.quest.QuestNet;
import com.ashraf.encounter.quest.QuestPayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the quest board and the quest log (0.8, D120, D121): the log key (default J; O is the party key, and vanilla 1.21
 * binds neither), the last view and notice from the server, and sending intents. The client decides nothing.
 */
public final class ClientQuests {
    private ClientQuests() {}

    static final KeyMapping KEY = new KeyMapping("key.encounter.quests", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J,
            "key.categories.encounter");

    private static volatile QuestPayloads.View view;
    private static volatile java.util.List<com.ashraf.encounter.quest.QuestLines.Line> hud = java.util.List.of();
    private static volatile int version;
    private static volatile QuestPayloads.Notice notice;
    private static volatile long noticeAt;

    static void setup() {
        QuestNet.clientSink = ClientQuests::receive;
        NeoForge.EVENT_BUS.addListener(ClientQuests::onTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            view = null;
            hud = java.util.List.of();
            notice = null;
            version++;
        });
    }

    static void registerKeys(RegisterKeyMappingsEvent e) { e.register(KEY); }

    public static QuestPayloads.View view() { return view; }
    public static java.util.List<com.ashraf.encounter.quest.QuestLines.Line> hud() { return hud; }
    public static int version() { return version; }

    static QuestPayloads.Notice notice() {
        QuestPayloads.Notice n = notice;
        return n != null && System.currentTimeMillis() - noticeAt < 6000 ? n : null;
    }

    private static void receive(CustomPacketPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p instanceof QuestPayloads.View v) {
            view = v;
            version++;
            if (v.open()) notice = null;   // a fresh screen starts without the last screen's result line
            // only an explicit open opens a screen; updates for a screen just closed (CLOSE still on its way) are ignored
            if (v.open() && mc.player != null && !(mc.screen instanceof QuestScreen qs && qs.isBoard() == v.board())
                    && (mc.screen == null || mc.screen instanceof QuestScreen)) mc.setScreen(new QuestScreen(v.board()));
        } else if (p instanceof QuestPayloads.Hud h) {
            hud = h.lines();
        } else if (p instanceof QuestPayloads.Notice n) {
            notice = n;
            noticeAt = System.currentTimeMillis();
        }
    }

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) send(QuestPayloads.Action.OPEN_LOG, "", BlockPos.ZERO);
        }
    }

    static void send(int kind, String quest, BlockPos pos) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new QuestPayloads.Action(kind, quest == null ? "" : quest, pos == null ? BlockPos.ZERO : pos));
    }
}
