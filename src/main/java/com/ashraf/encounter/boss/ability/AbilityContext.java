package com.ashraf.encounter.boss.ability;

import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** What an ability knows when it runs. {@code anchor} is locked when the telegraph starts, so players can dodge it. */
public record AbilityContext(BossEntity boss, ServerLevel level, AbilityDef def, Vec3 anchor, Vec3 direction) {}
