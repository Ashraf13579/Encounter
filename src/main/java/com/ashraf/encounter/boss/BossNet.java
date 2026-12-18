package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.climb.ClimbDef;
import com.ashraf.encounter.boss.climb.Climbing;
import io.netty.handler.codec.DecoderException;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Boss tech networking (0.4). Server to client: {@link Pose} (where the parts and grips of a boss are this tick, and who holds each
 * grip) and {@link ClimbHud} (the climber's stamina). Client to server: {@link Grab} only, an intent ("I pressed use in the air");
 * the server checks everything. Every array has a hard limit checked when reading.
 */
public final class BossNet {
    private BossNet() {}

    /** Set by the client package; a no-op on a dedicated server. */
    public static volatile Consumer<CustomPacketPayload> clientSink = p -> {};

    public static final int MAX_PART_FLOATS = BossDefinition.MAX_PARTS * 3;
    public static final int MAX_GRIP_FLOATS = ClimbDef.MAX_GRIPS * 3;

    public static void register(IEventBus modBus) {
        modBus.addListener(BossNet::payloads);
    }

    private static void payloads(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(Pose.TYPE, Pose.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
        r.playToClient(ClimbHud.TYPE, ClimbHud.CODEC, (p, ctx) -> ctx.enqueueWork(() -> clientSink.accept(p)));
        r.playToServer(Grab.TYPE, Grab.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) Climbing.tryGrab(sp);
        }));
    }

    private static float[] readFloats(FriendlyByteBuf buf, int max) {
        int n = buf.readVarInt();
        if (n < 0 || n > max) throw new DecoderException("boss pose array of " + n + " (max " + max + ")");
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = buf.readFloat();
        return out;
    }

    private static void writeFloats(FriendlyByteBuf buf, float[] a, int max) {
        int n = a == null ? 0 : Math.min(a.length, max);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) buf.writeFloat(a[i]);
    }

    /** Part centres and grips in the boss's frame (x, y, z per slot), and the entity id holding each grip (-1 = free). */
    public record Pose(int entityId, float[] parts, float[] grips, int[] owners, float hang) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(Encounter.id("boss_pose"));
        public static final StreamCodec<FriendlyByteBuf, Pose> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    writeFloats(buf, p.parts, MAX_PART_FLOATS);
                    writeFloats(buf, p.grips, MAX_GRIP_FLOATS);
                    int n = p.owners == null ? 0 : Math.min(p.owners.length, ClimbDef.MAX_GRIPS);
                    buf.writeVarInt(n);
                    for (int i = 0; i < n; i++) buf.writeVarInt(p.owners[i] + 1);
                    buf.writeFloat(p.hang);
                },
                buf -> {
                    int id = buf.readVarInt();
                    float[] parts = readFloats(buf, MAX_PART_FLOATS);
                    float[] grips = readFloats(buf, MAX_GRIP_FLOATS);
                    int n = buf.readVarInt();
                    if (n < 0 || n > ClimbDef.MAX_GRIPS) throw new DecoderException("boss pose owners " + n);
                    int[] owners = new int[n];
                    for (int i = 0; i < n; i++) owners[i] = buf.readVarInt() - 1;
                    float hang = buf.readFloat();
                    if (!Float.isFinite(hang)) hang = 1.5F;
                    return new Pose(id, parts, grips, owners, Math.max(0, Math.min(3, hang)));
                });

        @Override public Type<Pose> type() { return TYPE; }
    }

    /** The climber's stamina (0 to 1) and what is going on: 0 nothing (hide the bar), 1 holding on, 2 the boss shakes, 3 resting. */
    public record ClimbHud(float stamina, int state) implements CustomPacketPayload {
        public static final Type<ClimbHud> TYPE = new Type<>(Encounter.id("climb_hud"));
        public static final StreamCodec<FriendlyByteBuf, ClimbHud> CODEC = StreamCodec.of(
                (buf, h) -> { buf.writeFloat(h.stamina); buf.writeByte(h.state); },
                buf -> new ClimbHud(Math.max(0F, Math.min(1F, buf.readFloat())), Math.max(0, Math.min(3, buf.readByte()))));

        @Override public Type<ClimbHud> type() { return TYPE; }
    }

    /** "I pressed use while in the air next to a boss": the server picks the grip, or refuses. */
    public record Grab() implements CustomPacketPayload {
        public static final Grab INSTANCE = new Grab();
        public static final Type<Grab> TYPE = new Type<>(Encounter.id("climb_grab"));
        public static final StreamCodec<FriendlyByteBuf, Grab> CODEC = StreamCodec.unit(INSTANCE);

        @Override public Type<Grab> type() { return TYPE; }
    }

    /** Sends this tick's pose to every player who sees the boss. */
    static void sendPose(BossEntity boss, float[] parts, float[] grips, int[] owners, float hang) {
        Pose pose = new Pose(boss.getId(), parts, grips, owners, hang);
        if (!(boss.level() instanceof net.minecraft.server.level.ServerLevel sl)) return;
        for (ServerPlayer sp : sl.getChunkSource().chunkMap.getPlayers(boss.chunkPosition(), false)) {   // only players with the channel
            if (sp.connection.getConnection().isConnected() && sp.connection.hasChannel(Pose.TYPE)) PacketDistributor.sendToPlayer(sp, pose);
        }
    }

    public static void sendHud(ServerPlayer sp, float stamina, int state) {
        if (!sp.connection.getConnection().isConnected()) return;   // GameTest players have no network channel
        if (sp.connection.hasChannel(ClimbHud.TYPE)) PacketDistributor.sendToPlayer(sp, new ClimbHud(stamina, state));
    }
}
