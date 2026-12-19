package com.ashraf.encounter.boss.ability;

import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossEntity;
import net.minecraft.server.level.ServerLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * What an ability knows when it runs. {@code anchor} is locked when the telegraph starts, so players can dodge it. {@code spots}
 * (0.7): more locked places for abilities that strike several (lightning), filled by the ability at its first warning tick.
 */
public record AbilityContext(BossEntity boss, ServerLevel level, AbilityDef def, Vec3 anchor, Vec3 direction, List<Vec3> spots) {
    public AbilityContext(BossEntity boss, ServerLevel level, AbilityDef def, Vec3 anchor, Vec3 direction) {
        this(boss, level, def, anchor, direction, new ArrayList<>());
    }
}
