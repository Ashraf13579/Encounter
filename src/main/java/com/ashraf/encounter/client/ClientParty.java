package com.ashraf.encounter.client;

import com.ashraf.encounter.party.PartyActions;
import com.ashraf.encounter.party.PartyNet;
import com.ashraf.encounter.party.PartyPayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client side of the party screen (0.3, D13): the key (default O, D22), the last snapshot and notice from the server, and sending
 * intents. The client never decides anything: it shows what the server sent and asks the server to act.
 */
public final class ClientParty {
    private ClientParty() {}

    static final KeyMapping KEY = new KeyMapping("key.encounter.party", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O,
            "key.categories.encounter");

    private static volatile PartyPayloads.Snapshot snapshot = PartyPayloads.Snapshot.none("", "");
    private static volatile int version;
    private static volatile PartyPayloads.Notice notice;
    private static volatile long noticeAt;

    static void setup() {
        PartyNet.clientSink = ClientParty::receive;
        NeoForge.EVENT_BUS.addListener(ClientParty::onTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            snapshot = PartyPayloads.Snapshot.none("", "");
            notice = null;
            version++;
        });
    }

    static void registerKeys(RegisterKeyMappingsEvent e) {
        e.register(KEY);
    }

    public static PartyPayloads.Snapshot snapshot() { return snapshot; }
    public static int version() { return version; }

    /** The last notice if it is younger than 6 seconds, else null. */
    static PartyPayloads.Notice notice() {
        PartyPayloads.Notice n = notice;
        return n != null && System.currentTimeMillis() - noticeAt < 6000 ? n : null;
    }

    private static void receive(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p instanceof PartyPayloads.Snapshot s) {
            snapshot = s;
            version++;
        } else if (p instanceof PartyPayloads.Notice n) {
            notice = n;
            noticeAt = System.currentTimeMillis();
        } else if (p instanceof PartyPayloads.Open) {
            if (mc.player != null && !(mc.screen instanceof PartyScreen)) mc.setScreen(new PartyScreen());
        }
    }

    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            if (mc.player != null && mc.screen == null) mc.setScreen(new PartyScreen());
        }
    }

    /** Sends one intent to the server. */
    static void send(PartyActions.Kind kind, String text) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new PartyPayloads.Action(kind, text == null ? "" : text));
    }
}
