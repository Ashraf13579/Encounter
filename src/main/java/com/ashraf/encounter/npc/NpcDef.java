package com.ashraf.encounter.npc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * An NPC preset (0.8, D132): {@code data/<ns>/encounter/npc/<path>.json}. {@code model}: player, slim or villager; {@code skin}: a
 * texture ({@code ns:textures/....png}; empty = the model's default); {@code ghost}: drawn see-through and pale; {@code dialogue}: the
 * dialogue it opens. Pure data.
 */
public record NpcDef(String name, String model, String skin, boolean ghost, String dialogue) {
    public static final List<String> MODELS = List.of("player", "slim", "villager");
    public static final int MAX_NAME = 64, MAX_ID = 128;

    public static final Codec<NpcDef> CODEC = RecordCodecBuilder.<NpcDef>create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(NpcDef::name),
            Codec.STRING.optionalFieldOf("model", "player").forGetter(NpcDef::model),
            Codec.STRING.optionalFieldOf("skin", "").forGetter(NpcDef::skin),
            Codec.BOOL.optionalFieldOf("ghost", false).forGetter(NpcDef::ghost),
            Codec.STRING.optionalFieldOf("dialogue", "").forGetter(NpcDef::dialogue)
    ).apply(i, NpcDef::new)).validate(NpcDef::check);

    private static DataResult<NpcDef> check(NpcDef d) {
        if (d.name.isBlank() || d.name.length() > MAX_NAME) return DataResult.error(() -> "name must be 1 to " + MAX_NAME + " characters");
        if (!MODELS.contains(d.model)) return DataResult.error(() -> "unknown model '" + d.model + "' (one of " + MODELS + ")");
        if (d.skin.length() > MAX_ID || d.dialogue.length() > MAX_ID) return DataResult.error(() -> "skin and dialogue are at most " + MAX_ID + " characters");
        if (!d.skin.isEmpty() && !d.skin.endsWith(".png")) return DataResult.error(() -> "skin is a texture path ending in .png, like encounter:textures/entity/npc/herald.png");
        return DataResult.success(d);
    }
}
