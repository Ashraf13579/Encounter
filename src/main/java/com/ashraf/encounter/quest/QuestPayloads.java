package com.ashraf.encounter.quest;

import com.ashraf.encounter.Encounter;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Quest board and log messages (D123). The client sends only {@link Action} (an intent); the server answers with {@link View} (every
 * line the screen shows) and {@link Notice}. Every string and list has a hard limit, checked when reading.
 */
public final class QuestPayloads {
    private QuestPayloads() {}

    public static final int ID_TEXT = 128, TITLE_TEXT = QuestDef.MAX_TITLE, NOTE_TEXT = 64, LONG_TEXT = QuestDef.MAX_TEXT,
            OBJ_TEXT = 160, REWARD_TEXT = 256, NOTICE_TEXT = 256, MAX_LINES = 160;

    public static String clamp(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static int count(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new DecoderException("quest payload list of " + n + " (max " + max + ")");
        return n;
    }

    /** What the player did. {@code pos} is the board for ACCEPT, DELIVER and OPEN_BOARD; ignored otherwise. */
    public record Action(int kind, String quest, BlockPos pos) implements CustomPacketPayload {
        public static final int OPEN_LOG = 0, ACCEPT = 1, DELIVER = 2, ABANDON = 3, OPEN_BOARD = 4, CLOSE = 5, TRACK = 6;
        public static final Type<Action> TYPE = new Type<>(Encounter.id("quest_action"));
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, a) -> { buf.writeVarInt(a.kind); buf.writeUtf(clamp(a.quest, ID_TEXT), ID_TEXT); buf.writeBlockPos(a.pos); },
                buf -> new Action(buf.readVarInt(), buf.readUtf(ID_TEXT), buf.readBlockPos()));

        @Override public Type<Action> type() { return TYPE; }
    }

    /**
     * The log ({@code board} false) or a board's list ({@code board} true, at {@code pos}, showing {@code boardId}). {@code open}: the
     * screen should open (the player used a board or asked for the log); false for updates, which never open a closed screen.
     */
    public record View(boolean open, boolean board, BlockPos pos, String boardId, List<QuestLines.Line> lines) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Encounter.id("quest_view"));
        public static final StreamCodec<FriendlyByteBuf, View> CODEC = StreamCodec.of(View::write, View::read);

        private static void write(FriendlyByteBuf buf, View v) {
            buf.writeBoolean(v.open);
            buf.writeBoolean(v.board);
            buf.writeBlockPos(v.pos);
            buf.writeUtf(clamp(v.boardId, ID_TEXT), ID_TEXT);
            List<QuestLines.Line> lines = v.lines.size() > MAX_LINES ? v.lines.subList(0, MAX_LINES) : v.lines;
            buf.writeVarInt(lines.size());
            for (QuestLines.Line l : lines) writeLine(buf, l);
        }

        private static View read(FriendlyByteBuf buf) {
            boolean open = buf.readBoolean();
            boolean board = buf.readBoolean();
            BlockPos pos = buf.readBlockPos();
            String boardId = buf.readUtf(ID_TEXT);
            int n = count(buf, MAX_LINES);
            List<QuestLines.Line> lines = new ArrayList<>(n);
            for (int i = 0; i < n; i++) lines.add(readLine(buf));
            return new View(open, board, pos, boardId, lines);
        }

        @Override public Type<View> type() { return TYPE; }
    }

    private static void writeLine(FriendlyByteBuf buf, QuestLines.Line l) {
        buf.writeUtf(clamp(l.id(), ID_TEXT), ID_TEXT);
        buf.writeUtf(clamp(l.title(), TITLE_TEXT), TITLE_TEXT);
        buf.writeBoolean(l.party());
        buf.writeVarInt(l.state());
        buf.writeUtf(clamp(l.note(), NOTE_TEXT), NOTE_TEXT);
        buf.writeUtf(clamp(l.description(), LONG_TEXT), LONG_TEXT);
        buf.writeUtf(clamp(l.stageText(), LONG_TEXT), LONG_TEXT);
        int n = Math.min(QuestDef.MAX_OBJECTIVES, Math.min(l.objectives().size(), l.done().size()));
        buf.writeVarInt(n);
        for (int k = 0; k < n; k++) {
            buf.writeUtf(clamp(l.objectives().get(k), OBJ_TEXT), OBJ_TEXT);
            buf.writeBoolean(l.done().get(k));
        }
        buf.writeUtf(clamp(l.rewards(), REWARD_TEXT), REWARD_TEXT);
        buf.writeBoolean(l.canDeliver());
        buf.writeBoolean(l.canAbandon());
        buf.writeBoolean(l.tracked());
    }

    private static QuestLines.Line readLine(FriendlyByteBuf buf) {
        String id = buf.readUtf(ID_TEXT), title = buf.readUtf(TITLE_TEXT);
        boolean party = buf.readBoolean();
        int state = buf.readVarInt();
        String note = buf.readUtf(NOTE_TEXT), desc = buf.readUtf(LONG_TEXT), stage = buf.readUtf(LONG_TEXT);
        int m = count(buf, QuestDef.MAX_OBJECTIVES);
        List<String> obj = new ArrayList<>(m);
        List<Boolean> done = new ArrayList<>(m);
        for (int k = 0; k < m; k++) {
            obj.add(buf.readUtf(OBJ_TEXT));
            done.add(buf.readBoolean());
        }
        return new QuestLines.Line(id, title, party, state, note, desc, stage, obj, done, buf.readUtf(REWARD_TEXT), buf.readBoolean(),
                buf.readBoolean(), buf.readBoolean());
    }

    /** The tracker's lines (D130, D131): at most {@link PlayerQuests#MAX_TRACKED} quests, sent when they change and at login. */
    public record Hud(List<QuestLines.Line> lines) implements CustomPacketPayload {
        public static final Type<Hud> TYPE = new Type<>(Encounter.id("quest_hud"));
        public static final StreamCodec<FriendlyByteBuf, Hud> CODEC = StreamCodec.of(
                (buf, h) -> {
                    List<QuestLines.Line> l = h.lines.size() > PlayerQuests.MAX_TRACKED ? h.lines.subList(0, PlayerQuests.MAX_TRACKED) : h.lines;
                    buf.writeVarInt(l.size());
                    for (QuestLines.Line x : l) writeLine(buf, x);
                },
                buf -> {
                    int n = count(buf, PlayerQuests.MAX_TRACKED);
                    List<QuestLines.Line> l = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) l.add(readLine(buf));
                    return new Hud(l);
                });

        @Override public Type<Hud> type() { return TYPE; }
    }

    public record Notice(boolean ok, String text) implements CustomPacketPayload {
        public static final Type<Notice> TYPE = new Type<>(Encounter.id("quest_notice"));
        public static final StreamCodec<FriendlyByteBuf, Notice> CODEC = StreamCodec.of(
                (buf, n) -> { buf.writeBoolean(n.ok); buf.writeUtf(clamp(n.text, NOTICE_TEXT), NOTICE_TEXT); },
                buf -> new Notice(buf.readBoolean(), buf.readUtf(NOTICE_TEXT)));

        @Override public Type<Notice> type() { return TYPE; }
    }
}
