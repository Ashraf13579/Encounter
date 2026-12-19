package com.ashraf.encounter.arena;

import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import java.util.ArrayList;
import java.util.List;
import com.ashraf.encounter.npc.NpcDef;
import com.ashraf.encounter.npc.Npcs;
import com.ashraf.encounter.npc.QuestGiverEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Arenas (0.5, D63, D79): a structure file ({@code data/<ns>/structure/<name>.nbt}, the vanilla format) placed with its boss.
 * Every data marker {@code encounter:boss <id>} in it becomes a placed boss ({@link BossSpawners}): the marker block is removed and the
 * boss stands there, home at that spot, and comes back by its {@code respawn} rules. A marker {@code encounter:npc <preset>} becomes that
 * quest giver (0.8; one already there is kept). The shipped arena is {@code encounter:throne_hall},
 * made by {@code tools/structures/throne_hall.py}.
 */
public final class Arenas {
    private Arenas() {}

    /**
     * What a placement did: the hall's box in the world, the bosses placed, markers that named an unknown boss, the quest givers placed
     * (or already standing there from an earlier placement), and markers that named an unknown NPC preset.
     */
    public record Placed(BoundingBox box, List<BossSpawners.Spawner> bosses, List<String> unknownBosses, List<QuestGiverEntity> npcs,
                         List<String> unknownNpcs) {}

    /**
     * Places {@code template} so that the corner of its box with the smallest x, y and z is {@code corner}, turned by {@code rotation}.
     * Returns null when no such structure exists.
     */
    public static Placed place(ServerLevel level, ResourceLocation template, BlockPos corner, Rotation rotation) {
        StructureTemplate t = level.getStructureManager().get(template).orElse(null);
        if (t == null || t.getSize().getX() == 0) return null;
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true);
        BoundingBox raw = t.getBoundingBox(settings, BlockPos.ZERO);
        BlockPos at = corner.offset(-raw.minX(), -raw.minY(), -raw.minZ());
        t.placeInWorld(level, at, at, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        List<BossSpawners.Spawner> bosses = new ArrayList<>();
        List<String> unknown = new ArrayList<>(), unknownNpcs = new ArrayList<>();
        List<QuestGiverEntity> npcs = new ArrayList<>();
        for (StructureTemplate.StructureBlockInfo info : t.filterBlocks(at, settings, Blocks.STRUCTURE_BLOCK)) {
            if (info.nbt() == null || !"DATA".equals(info.nbt().getString("mode"))) continue;
            String npc = ArenaMarker.npcOf(info.nbt().getString("metadata"));
            if (npc != null) {
                level.setBlock(info.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                QuestGiverEntity n = npc(level, info.pos(), npc, rotation);
                if (n == null) unknownNpcs.add(npc);
                else npcs.add(n);
                continue;
            }
            String boss = ArenaMarker.bossOf(info.nbt().getString("metadata"));
            if (boss == null) continue;
            level.setBlock(info.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            ResourceLocation id = ResourceLocation.tryParse(boss);
            if (id == null || BossRegistry.get(id).isEmpty()) {
                unknown.add(boss);
                continue;
            }
            bosses.add(BossSpawners.get(level.getServer()).place(level, info.pos(), id));
        }
        return new Placed(t.getBoundingBox(settings, at), bosses, unknown, npcs, unknownNpcs);
    }

    /**
     * The quest giver of preset {@code preset} at {@code pos}, facing the way the hall's south side faces after {@code rotation}. One
     * already standing within 2 blocks (from placing the hall before) is kept, so placing again does not make a second. Null when the
     * preset is not loaded.
     */
    private static QuestGiverEntity npc(ServerLevel level, BlockPos pos, String preset, Rotation rotation) {
        NpcDef d = Npcs.PRESETS.get(preset).orElse(null);
        if (d == null) return null;
        String id = ResourceLocation.parse(preset).toString();
        List<QuestGiverEntity> there = level.getEntitiesOfClass(QuestGiverEntity.class, new AABB(pos).inflate(2), e -> e.preset().equals(id));
        if (!there.isEmpty()) return there.get(0);
        QuestGiverEntity n = Npcs.QUEST_GIVER.get().create(level);
        if (n == null) return null;
        float yaw = rotation.rotate(Direction.SOUTH).toYRot();
        n.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0f);
        n.setYHeadRot(yaw);
        n.setYBodyRot(yaw);
        n.apply(id, d);
        level.addFreshEntity(n);
        return n;
    }
}
