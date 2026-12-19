package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.arena.Arenas;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import com.ashraf.encounter.boss.ability.AbilityContext;
import com.ashraf.encounter.boss.ability.AbilityType;
import com.ashraf.encounter.core.EncounterEntities;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.5 follow-ups for the Hollow King (C91 to C94, D100 to D103): {@code on_death}, the teleport's landing mark, warnings drawn on top of
 * rubble, and the boss taking the first player he sees in his arena at once.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KingArenaGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation KING = Encounter.id("hollow_king");

    private KingArenaGameTests() {}

    private static BossEntity spawn(GameTestHelper h, ResourceLocation id, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(id, d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** Vanilla's mock server player, but in survival: its own is always creative, and no boss may target a creative player. */
    private static ServerPlayer survivor(GameTestHelper h, Vec3 at) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "survivor"), false);
        ServerPlayer p = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        h.getLevel().getServer().getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);   // the test server places new players in creative
        p.teleportTo(h.getLevel(), at.x, at.y, at.z, 180f, 0f);
        return p;
    }

    /** D103: a player he can see inside his arena is his target at once (vanilla's goal took up to seconds, at random). In his hall. */
    @GameTest(template = ARENA, timeoutTicks = 70)
    public static void theKingTakesThePlayerWhoWalksIntoHisHallAtOnce(GameTestHelper h) {
        BlockPos corner = h.absolutePos(new BlockPos(0, 60, 0));
        Arenas.Placed placed = Arenas.place(h.getLevel(), Encounter.id("throne_hall"), corner, Rotation.NONE);
        h.assertTrue(placed != null && placed.bosses().size() == 1, "the hall and its King");
        BossSpawners.Spawner sp = placed.bosses().get(0);
        BossEntity b = h.getLevel().getEntitiesOfClass(BossEntity.class, AABB.of(placed.box())).get(0);
        // C99: the hall reaches 30 blocks past the test's own plot, into chunks that only tick when a neighbouring test happens to load
        // them; there the King never ticked (tickCount 0) and never engaged, 2 runs in 6. In play the player's own chunks keep it ticking.
        java.util.List<net.minecraft.world.level.ChunkPos> forced = forceLoad(h, placed.box());
        ServerPlayer[] p = new ServerPlayer[1];
        int[] at = {-1}, came = {-1}, ticks = {-1};
        // registered here: onEachTick inside a delayed callback crashes vanilla's test loop (C88)
        h.onEachTick(() -> {
            // the player walks in (23 blocks down the nave) once the forced chunks have the King ticking two ticks in a row
            if (p[0] == null && b.tickCount > ticks[0] && ticks[0] > 0 && h.getTick() >= 4) {
                p[0] = survivor(h, Vec3.atBottomCenterOf(corner.offset(15, 1, 28)));
                came[0] = (int) h.getTick();
            }
            ticks[0] = b.tickCount;
            if (p[0] != null && at[0] < 0 && b.getTarget() == p[0] && b.fight().engaged()) at[0] = (int) h.getTick();
        });
        h.runAfterDelay(50, () -> {
            h.assertTrue(p[0] != null, "the King never ticked (tickCount " + b.tickCount + ")");
            int after = at[0] - came[0];
            String why = at[0] >= 0 ? "" : "; target " + b.getTarget() + ", engaged " + b.fight().engaged() + ", boss ticking " + h.getLevel().isPositionEntityTicking(b.blockPosition()) + " (tickCount " + b.tickCount
                    + "), player ticking " + h.getLevel().isPositionEntityTicking(p[0].blockPosition()) + ", sees " + b.getSensing().hasLineOfSight(p[0])
                    + ", boss " + b.position() + " home " + b.home() + ", player " + p[0].position() + " " + p[0].gameMode.getGameModeForPlayer()
                    + ", players near " + h.getLevel().players().stream().filter(o -> o.distanceTo(b) < 64).map(o -> o.getName().getString() + "@" + (int) o.distanceTo(b)).toList();
            h.getLevel().getServer().getPlayerList().remove(p[0]);
            BossSpawners.get(h.getLevel().getServer()).remove(sp);
            b.discard();
            unforce(h, forced);
            h.assertTrue(at[0] >= 0 && after <= 1, "engaged " + (at[0] < 0 ? "never" + why : after + " ticks after the player came in"));
            h.succeed();
        });
    }

    /**
     * Forces the box's chunks that are not forced yet, and returns those. C208: the hall reaches over neighbouring tests' plots, whose
     * chunks the GameTest framework forces; un-forcing those too stopped a neighbour's mobs ticking (a flyer never landed, 3 runs in 3
     * once 0.8's tests moved the layout). So only the chunks forced here are let go.
     */
    private static java.util.List<net.minecraft.world.level.ChunkPos> forceLoad(GameTestHelper h, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        java.util.List<net.minecraft.world.level.ChunkPos> mine = new java.util.ArrayList<>();
        var already = h.getLevel().getForcedChunks();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                if (already.contains(net.minecraft.world.level.ChunkPos.asLong(cx, cz))) continue;
                h.getLevel().setChunkForced(cx, cz, true);
                mine.add(new net.minecraft.world.level.ChunkPos(cx, cz));
            }
        return mine;
    }

    private static void unforce(GameTestHelper h, java.util.List<net.minecraft.world.level.ChunkPos> mine) {
        for (net.minecraft.world.level.ChunkPos c : mine) h.getLevel().setChunkForced(c.x, c.z, false);
    }

    /** D101: the mark drawn during the warning is where he lands. */
    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void theTeleportLandsOnItsMark(GameTestHelper h) {
        AbilityDef tp = AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"teleport\",\"telegraph\":10}")).getOrThrow(IllegalStateException::new);
        BossEntity b = spawn(h, Encounter.id("teleport_mark_test"), BossDefinition.CODEC.parse(JsonOps.INSTANCE,   // small: the arena is 5 high
                JsonParser.parseString("{\"name\":\"t\",\"health\":50,\"phases\":[{\"id\":\"a\"}]}")).getOrThrow(IllegalStateException::new));
        Pig target = h.spawn(EntityType.PIG, new Vec3(4.5, 2, 7.5));
        target.setNoAi(true);
        target.setYRot(-90f);   // looking along +x: "behind" it is 2.5 blocks toward -x, a real jump of about 4 blocks from the boss
        target.setYHeadRot(-90f);
        Vec3[] mark = new Vec3[1], last = {null}, landed = {null};
        h.runAfterDelay(2, () -> {
            b.fight().force(tp, target, h.getLevel());
            mark[0] = AbilityType.teleportDestination(new AbilityContext(b, h.getLevel(), tp, b.position(), Vec3.ZERO));
            h.assertTrue(mark[0] != null && mark[0].distanceTo(target.position()) > 2 && mark[0].distanceTo(b.position()) > 2,
                    "a mark behind the target, away from the boss: " + mark[0]);
        });
        // where he is on the tick he jumps (more than a block in one tick): after that he may walk on (C96: 0.28 off, 1 run in 4)
        h.onEachTick(() -> {
            Vec3 now = b.position();
            if (landed[0] == null && last[0] != null && now.distanceTo(last[0]) > 1.0) landed[0] = now;
            last[0] = now;
        });
        h.runAfterDelay(20, () -> {
            h.assertTrue(landed[0] != null, "he never jumped");
            h.assertTrue(landed[0].distanceTo(mark[0]) < 0.1, "landed at " + landed[0] + ", the mark was " + mark[0]);
            b.discard();
            h.succeed();
        });
    }

    /** D102: ground warnings are drawn on top of rubble and slabs, not under them. */
    @GameTest(template = ARENA, timeoutTicks = 10)
    public static void groundWarningsSitOnTopOfRubble(GameTestHelper h) {
        h.setBlock(new BlockPos(2, 2, 2), Blocks.STONE);
        h.setBlock(new BlockPos(3, 2, 2), Blocks.STONE_SLAB);
        for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(6, y, 2), Blocks.STONE);   // a pillar: inside it, the ring stays at the floor
        double floor = h.absoluteVec(new Vec3(0, 2, 0)).y;
        Vec3 a = h.absoluteVec(new Vec3(2.5, 2, 2.5)), s = h.absoluteVec(new Vec3(3.5, 2, 2.5)), o = h.absoluteVec(new Vec3(4.5, 2, 6.5)), p = h.absoluteVec(new Vec3(6.5, 2, 2.5));
        double onRubble = AbilityType.groundY(h.getLevel(), a.x, floor, a.z), onSlab = AbilityType.groundY(h.getLevel(), s.x, floor, s.z);
        double open = AbilityType.groundY(h.getLevel(), o.x, floor, o.z), pillar = AbilityType.groundY(h.getLevel(), p.x, floor, p.z);
        h.assertTrue(onRubble == floor + 1 && onSlab == floor + 0.5 && open == floor && pillar == floor,
                "rubble " + (onRubble - floor) + ", slab " + (onSlab - floor) + ", open " + (open - floor) + ", pillar " + (pillar - floor));
        h.succeed();
    }

    /** D100: on_death runs once, at the boss's home, when it dies. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void onDeathCommandsRunAtHomeWhenTheBossDies(GameTestHelper h) {
        BossDefinition d = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"name\":\"d\",\"health\":20,\"phases\":[{\"id\":\"a\"}],\"on_death\":[\"setblock ~ ~2 ~ minecraft:gold_block\"]}")).getOrThrow(IllegalStateException::new);
        BossEntity b = spawn(h, Encounter.id("on_death_test"), d);
        h.runAfterDelay(2, () -> {
            b.teleportTo(b.getX() + 2, b.getY(), b.getZ());   // it dies away from home: ~ is still home
            b.kill();
            h.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(4, 4, 4));
            h.assertBlockNotPresent(Blocks.GOLD_BLOCK, new BlockPos(6, 4, 4));
            h.succeed();
        });
    }
}
