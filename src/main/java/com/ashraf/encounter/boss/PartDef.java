package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * A hitbox on the boss (a leg, a head, a core). Damage to it is multiplied by {@code multiplier}: above 1 is a weak point,
 * below 1 is armour. {@code hp} above 0 makes the part breakable: when that much damage has hit it, it breaks, uses
 * {@code broken_multiplier}, runs {@code on_break_command} (as the boss) and slows the boss by {@code break_slow} (0 to 1).
 * {@code exposed_in} lists phase ids where the part is open; in other phases it uses {@code closed_multiplier}. Empty = always open.
 * {@code size} is [width, height] and {@code offset} is [x, y, z] from the boss's feet to the CENTRE of the box, turning with the boss.
 */
public record PartDef(String id, List<Double> size, List<Double> offset, double multiplier, double hp,
                      double brokenMultiplier, List<String> exposedIn, double closedMultiplier,
                      String onBreakCommand, String onBreakMessage, double breakSlow) {

    public static final Codec<PartDef> CODEC = RecordCodecBuilder.<PartDef>create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(PartDef::id),
            Codec.doubleRange(0.1, 32).listOf().fieldOf("size").forGetter(PartDef::size),
            Codec.DOUBLE.listOf().optionalFieldOf("offset", List.of(0.0, 0.0, 0.0)).forGetter(PartDef::offset),
            Codec.doubleRange(0, 100).optionalFieldOf("multiplier", 1.0).forGetter(PartDef::multiplier),
            Codec.doubleRange(0, 1_000_000).optionalFieldOf("hp", 0.0).forGetter(PartDef::hp),
            Codec.doubleRange(0, 100).optionalFieldOf("broken_multiplier", 1.0).forGetter(PartDef::brokenMultiplier),
            Codec.STRING.listOf().optionalFieldOf("exposed_in", List.of()).forGetter(PartDef::exposedIn),
            Codec.doubleRange(0, 100).optionalFieldOf("closed_multiplier", 0.25).forGetter(PartDef::closedMultiplier),
            Codec.STRING.optionalFieldOf("on_break_command", "").forGetter(PartDef::onBreakCommand),
            Codec.STRING.optionalFieldOf("on_break_message", "").forGetter(PartDef::onBreakMessage),
            Codec.doubleRange(0, 1).optionalFieldOf("break_slow", 0.0).forGetter(PartDef::breakSlow)
    ).apply(i, PartDef::new)).validate(p -> p.size().size() != 2 ? DataResult.error(() -> "part " + p.id() + ": size needs [width, height]")
            : p.offset().size() != 3 ? DataResult.error(() -> "part " + p.id() + ": offset needs [x, y, z]")
            : DataResult.success(p));

    public float width() { return size.get(0).floatValue(); }
    public float height() { return size.get(1).floatValue(); }
}
