package com.ashraf.encounter.boss.climb;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * One handhold on the boss (D31, D44). {@code bone} (optional) is a bone of the rig the grip moves with; {@code offset} [x, y, z] is in
 * world blocks in the boss's frame (+z its front, -x its right), from that bone's pivot (or from the boss's feet without a bone), like
 * a part offset. Put grips on the surface of the model: the climber hangs below the grip, on the outside.
 */
public record GripDef(String id, String bone, List<Double> offset) {
    public static final Codec<GripDef> CODEC = RecordCodecBuilder.<GripDef>create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(GripDef::id),
            Codec.STRING.optionalFieldOf("bone", "").forGetter(GripDef::bone),
            Codec.DOUBLE.listOf().optionalFieldOf("offset", List.of(0.0, 0.0, 0.0)).forGetter(GripDef::offset)
    ).apply(i, GripDef::new)).validate(g -> g.offset().size() == 3 ? DataResult.success(g)
            : DataResult.error(() -> "climb point " + g.id() + ": offset needs [x, y, z]"));

    public double[] offsetArray() {
        return new double[] {offset.get(0), offset.get(1), offset.get(2)};
    }
}
