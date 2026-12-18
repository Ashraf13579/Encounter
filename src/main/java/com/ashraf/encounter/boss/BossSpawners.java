package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.core.EncounterEntities;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Placed bosses ("spawners") and their respawn timers, saved with the world. {@code /encounter place} makes one; when its boss
 * dies the clock starts, and the boss definition's {@code respawn} says when it comes back. Real-time cooldowns keep counting
 * while the server is off. It never loads a chunk to respawn: a boss waits until its spot is loaded.
 */
public final class BossSpawners extends SavedData {
    private static final String KEY = "encounter_spawners";

    /** One placed boss. {@code liveBoss} is null while it is dead and waiting. */
    public static final class Spawner {
        public final UUID id;
        public final ResourceKey<Level> dimension;
        public final BlockPos pos;
        public final ResourceLocation boss;
        public UUID liveBoss;
        public long killedAt;       // epoch milliseconds, or game ticks when the definition counts game time
        public boolean killedReal;

        Spawner(UUID id, ResourceKey<Level> dimension, BlockPos pos, ResourceLocation boss) {
            this.id = id;
            this.dimension = dimension;
            this.pos = pos;
            this.boss = boss;
        }

        public String shortId() { return id.toString().substring(0, 8); }
    }

    private final Map<UUID, Spawner> spawners = new LinkedHashMap<>();

    public static BossSpawners get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(BossSpawners::new, BossSpawners::load, null), KEY);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (e.getServer().getTickCount() % 40 == 0) get(e.getServer()).tick(e.getServer());
        });
    }

    public List<Spawner> all() { return new ArrayList<>(spawners.values()); }

    public Spawner byShortId(String s) {
        for (Spawner sp : spawners.values()) if (sp.shortId().equals(s)) return sp;
        return null;
    }

    /** Places a spawner and spawns its boss now. */
    public Spawner place(ServerLevel level, BlockPos pos, ResourceLocation boss) {
        Spawner sp = new Spawner(UUID.randomUUID(), level.dimension(), pos, boss);
        spawners.put(sp.id, sp);
        spawnNow(level.getServer(), sp);
        setDirty();
        return sp;
    }

    public boolean remove(Spawner sp) {
        boolean had = spawners.remove(sp.id) != null;
        setDirty();
        return had;
    }

    /** Spawns the boss for this spawner now, if it is not already alive and its chunk is loaded. */
    public boolean spawnNow(MinecraftServer server, Spawner sp) {
        ServerLevel level = server.getLevel(sp.dimension);
        if (level == null || sp.liveBoss != null || !level.isLoaded(sp.pos)) return false;
        BossEntity b = EncounterEntities.BOSS.get().create(level);
        if (b == null || !b.setDefinition(sp.boss)) return false;
        b.moveTo(sp.pos.getX() + 0.5, sp.pos.getY(), sp.pos.getZ() + 0.5, 0, 0);
        b.setHome(sp.pos);
        b.setSpawnerId(sp.id);
        b.finalizeSpawn(level, level.getCurrentDifficultyAt(sp.pos), MobSpawnType.COMMAND, null);
        level.addFreshEntity(b);
        sp.liveBoss = b.getUUID();
        setDirty();
        return true;
    }

    /** Called when a placed boss dies or is removed by command: the respawn clock starts now. */
    public void onBossGone(MinecraftServer server, UUID spawnerId) {
        Spawner sp = spawners.get(spawnerId);
        if (sp == null) return;
        BossDefinition d = BossRegistry.get(sp.boss).orElse(null);
        sp.liveBoss = null;
        sp.killedReal = d == null || d.respawn().realTime();
        ServerLevel level = server.getLevel(sp.dimension);
        sp.killedAt = sp.killedReal ? System.currentTimeMillis() : (level == null ? 0 : level.getGameTime());
        setDirty();
    }

    /** Clears the wait so the boss returns at the next check. */
    public void expire(Spawner sp) {
        sp.killedAt = 0;
        sp.killedReal = true;
        setDirty();
    }

    void tick(MinecraftServer server) {
        for (Spawner sp : all()) {
            if (sp.liveBoss != null) continue;
            BossDefinition d = BossRegistry.get(sp.boss).orElse(null);
            ServerLevel level = server.getLevel(sp.dimension);
            if (d == null || level == null || !d.respawn().automatic() || !level.isLoaded(sp.pos)) continue;
            RespawnDef r = d.respawn();
            long elapsed = r.realTime() ? (System.currentTimeMillis() - sp.killedAt) / 1000 : (level.getGameTime() - sp.killedAt) / 20;
            if (r.realTime() != sp.killedReal) elapsed = Long.MAX_VALUE / 2;   // the definition changed its clock: do not wait forever
            int near = 0;
            Vec3 c = Vec3.atCenterOf(sp.pos);
            for (var p : level.players()) if (p.isAlive() && !p.isSpectator() && p.position().distanceToSqr(c) <= r.radius() * r.radius()) near++;
            if (RespawnRule.ready(r, elapsed, near, level.getDayTime())) {
                spawnNow(server, sp);
                Encounter.LOG.info("Respawned {} at {}", sp.boss, sp.pos);
            }
        }
    }

    // ---- saving ----

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Spawner sp : spawners.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", sp.id);
            t.putString("Dim", sp.dimension.location().toString());
            t.putLong("Pos", sp.pos.asLong());
            t.putString("Boss", sp.boss.toString());
            if (sp.liveBoss != null) t.putUUID("Live", sp.liveBoss);
            t.putLong("KilledAt", sp.killedAt);
            t.putBoolean("KilledReal", sp.killedReal);
            list.add(t);
        }
        tag.put("Spawners", list);
        return tag;
    }

    static BossSpawners load(CompoundTag tag, HolderLookup.Provider registries) {
        BossSpawners s = new BossSpawners();
        for (Tag raw : tag.getList("Spawners", Tag.TAG_COMPOUND)) {
            CompoundTag t = (CompoundTag) raw;
            ResourceLocation dim = ResourceLocation.tryParse(t.getString("Dim"));
            ResourceLocation boss = ResourceLocation.tryParse(t.getString("Boss"));
            if (dim == null || boss == null) continue;
            Spawner sp = new Spawner(t.getUUID("Id"), ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(t.getLong("Pos")), boss);
            if (t.hasUUID("Live")) sp.liveBoss = t.getUUID("Live");
            sp.killedAt = t.getLong("KilledAt");
            sp.killedReal = t.getBoolean("KilledReal");
            s.spawners.put(sp.id, sp);
        }
        return s;
    }
}
