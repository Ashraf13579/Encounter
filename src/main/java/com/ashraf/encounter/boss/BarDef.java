package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/** The boss bar: colour and style. Colours: pink, blue, red, green, yellow, purple, white. */
public record BarDef(String color, String style) {
    public static final List<String> COLORS = List.of("pink", "blue", "red", "green", "yellow", "purple", "white");
    public static final List<String> STYLES = List.of("progress", "notched_6", "notched_10", "notched_12", "notched_20");
    public static final BarDef DEFAULT = new BarDef("red", "progress");

    public static final Codec<BarDef> CODEC = RecordCodecBuilder.<BarDef>create(i -> i.group(
            Codec.STRING.optionalFieldOf("color", "red").forGetter(BarDef::color),
            Codec.STRING.optionalFieldOf("style", "progress").forGetter(BarDef::style)
    ).apply(i, BarDef::new)).validate(b -> !COLORS.contains(b.color())
            ? DataResult.error(() -> "bar colour must be one of " + COLORS + ", not " + b.color())
            : !STYLES.contains(b.style())
            ? DataResult.error(() -> "bar style must be one of " + STYLES + ", not " + b.style())
            : DataResult.success(b));
}
