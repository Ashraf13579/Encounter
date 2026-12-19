package com.ashraf.encounter.client;

import com.ashraf.encounter.dialogue.DialoguePayloads;
import com.ashraf.encounter.dialogue.DialogueServer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client side of dialogue (0.8, D136): shows what the server sends, sends back the choice. Decides nothing. */
public final class ClientDialogue {
    private ClientDialogue() {}

    private static volatile DialoguePayloads.View view;

    static void setup() {
        DialogueServer.clientSink = ClientDialogue::receive;
    }

    static DialoguePayloads.View view() { return view; }

    private static void receive(CustomPacketPayload p) {
        if (!(p instanceof DialoguePayloads.View v)) return;
        Minecraft mc = Minecraft.getInstance();
        if (v.close()) {
            view = null;
            if (mc.screen instanceof DialogueScreen ds) ds.closeQuietly();
            if (!v.notice().isEmpty() && mc.player != null) mc.gui.setOverlayMessage(Component.literal(v.notice()), false);
            return;
        }
        view = v;
        if (mc.player == null) return;
        if (mc.screen instanceof DialogueScreen ds) ds.show(v);
        else if (mc.screen == null) mc.setScreen(new DialogueScreen(v));
    }

    static void choose(int npc, String node, int choice) {
        PacketDistributor.sendToServer(new DialoguePayloads.Choose(npc, node, choice));
    }
}
