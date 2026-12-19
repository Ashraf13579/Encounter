package com.ashraf.encounter.dialogue;

import com.ashraf.encounter.Encounter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Dialogue messages (D136): the server shows a node; the client answers with a choice. Every length is clamped both ways. */
public final class DialoguePayloads {
    private DialoguePayloads() {}

    public static final int ID_TEXT = 128, NAME_TEXT = 64, PAGE_TEXT = DialogueDef.MAX_TEXT, CHOICE_TEXT = DialogueDef.MAX_CHOICE_TEXT, NOTICE_TEXT = 256;
    /** A choice index meaning "close". */
    public static final int CLOSE = -1;

    public static String clamp(String s, int max) { return s == null ? "" : s.length() > max ? s.substring(0, max) : s; }

    private static int count(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new IllegalArgumentException("list of " + n + " (max " + max + ")");
        return n;
    }

    /**
     * One node to show, or ({@code close}) the end of the talk. {@code choices} are the visible ones, each with its index in the
     * node (what the client sends back). {@code notice}: why the last choice did not go through (D135), or "".
     */
    public record View(boolean close, int npc, String name, String speaker, String node, List<String> pages, List<Integer> choiceIds,
                       List<String> choices, String notice) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Encounter.id("dialogue_view"));
        public static final StreamCodec<FriendlyByteBuf, View> CODEC = StreamCodec.of(View::write, View::read);

        public static View closed(String notice) {
            return new View(true, 0, "", "", "", List.of(), List.of(), List.of(), notice == null ? "" : notice);
        }

        private static void write(FriendlyByteBuf buf, View v) {
            buf.writeBoolean(v.close);
            buf.writeVarInt(v.npc);
            buf.writeUtf(clamp(v.name, NAME_TEXT), NAME_TEXT);
            buf.writeUtf(clamp(v.speaker, NAME_TEXT), NAME_TEXT);
            buf.writeUtf(clamp(v.node, ID_TEXT), ID_TEXT);
            int p = Math.min(v.pages.size(), DialogueDef.MAX_PAGES);
            buf.writeVarInt(p);
            for (int i = 0; i < p; i++) buf.writeUtf(clamp(v.pages.get(i), PAGE_TEXT), PAGE_TEXT);
            int c = Math.min(DialogueDef.MAX_CHOICES, Math.min(v.choices.size(), v.choiceIds.size()));
            buf.writeVarInt(c);
            for (int i = 0; i < c; i++) {
                buf.writeVarInt(v.choiceIds.get(i));
                buf.writeUtf(clamp(v.choices.get(i), CHOICE_TEXT), CHOICE_TEXT);
            }
            buf.writeUtf(clamp(v.notice, NOTICE_TEXT), NOTICE_TEXT);
        }

        private static View read(FriendlyByteBuf buf) {
            boolean close = buf.readBoolean();
            int npc = buf.readVarInt();
            String name = buf.readUtf(NAME_TEXT), speaker = buf.readUtf(NAME_TEXT), node = buf.readUtf(ID_TEXT);
            int p = count(buf, DialogueDef.MAX_PAGES);
            List<String> pages = new ArrayList<>(p);
            for (int i = 0; i < p; i++) pages.add(buf.readUtf(PAGE_TEXT));
            int c = count(buf, DialogueDef.MAX_CHOICES);
            List<Integer> ids = new ArrayList<>(c);
            List<String> texts = new ArrayList<>(c);
            for (int i = 0; i < c; i++) {
                ids.add(buf.readVarInt());
                texts.add(buf.readUtf(CHOICE_TEXT));
            }
            return new View(close, npc, name, speaker, node, pages, ids, texts, buf.readUtf(NOTICE_TEXT));
        }

        @Override public Type<View> type() { return TYPE; }
    }

    /** The player picked choice {@code choice} (its index in the node) of {@code node}, talking to entity {@code npc}; or {@link #CLOSE}. */
    public record Choose(int npc, String node, int choice) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(Encounter.id("dialogue_choose"));
        public static final StreamCodec<FriendlyByteBuf, Choose> CODEC = StreamCodec.of(
                (buf, c) -> {
                    buf.writeVarInt(c.npc);
                    buf.writeUtf(clamp(c.node, ID_TEXT), ID_TEXT);
                    buf.writeVarInt(c.choice);
                },
                buf -> new Choose(buf.readVarInt(), buf.readUtf(ID_TEXT), buf.readVarInt()));

        @Override public Type<Choose> type() { return TYPE; }
    }
}
