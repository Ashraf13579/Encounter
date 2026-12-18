package com.ashraf.encounter.music;

import com.ashraf.encounter.Encounter;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: one boss music cue (D52). Clamped on arrival ({@link MusicCue#clamped()}). */
public record MusicPayload(int kind, String sound, int fadeIn, int fadeOut, float volume) implements CustomPacketPayload {
    public static final Type<MusicPayload> TYPE = new Type<>(Encounter.id("boss_music"));
    public static final StreamCodec<ByteBuf, MusicPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MusicPayload::kind,
            ByteBufCodecs.stringUtf8(MusicCue.MAX_SOUND), MusicPayload::sound,
            ByteBufCodecs.VAR_INT, MusicPayload::fadeIn,
            ByteBufCodecs.VAR_INT, MusicPayload::fadeOut,
            ByteBufCodecs.FLOAT, MusicPayload::volume,
            MusicPayload::new);

    public static MusicPayload of(MusicCue c) {
        return new MusicPayload(c.kind().ordinal(), c.sound(), c.fadeIn(), c.fadeOut(), c.volume());
    }

    public MusicCue cue() {
        return new MusicCue(MusicCue.Kind.of(kind), sound, fadeIn, fadeOut, volume).clamped();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
