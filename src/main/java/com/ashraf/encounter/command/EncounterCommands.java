package com.ashraf.encounter.command;

import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import com.ashraf.encounter.core.EncounterEntities;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /encounter list | errors | spawn <boss> | kill | reset | place <boss> | arena <structure> [corner] [rotation] | spawners | respawn <spawner> | unplace <spawner>}.
 * Operators only. {@code spawn} makes a one-off boss; {@code place} makes one that comes back by its respawn rules.
 */
public final class EncounterCommands {
    private EncounterCommands() {}

    private static final SuggestionProvider<CommandSourceStack> BOSS_IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(BossRegistry.ids().stream().map(ResourceLocation::toString), b);

    private static final SuggestionProvider<CommandSourceStack> SPAWNER_IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(BossSpawners.get(ctx.getSource().getServer()).all().stream().map(BossSpawners.Spawner::shortId), b);

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(root()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> root() {
        return Commands.literal("encounter")
                .then(op("list").executes(c -> {
                    var ids = BossRegistry.ids();
                    c.getSource().sendSuccess(() -> Component.literal(ids.isEmpty() ? "No bosses loaded." : "Bosses: " + String.join(", ", ids.stream().map(ResourceLocation::toString).sorted().toList())), false);
                    return ids.size();
                }))
                .then(op("errors").executes(c -> {
                    var errs = BossRegistry.errors();
                    var ferrs = com.ashraf.encounter.faction.FactionRegistry.errors();
                    var perrs = com.ashraf.encounter.party.ProgressionRegistry.errors();
                    var merrs = com.ashraf.encounter.music.BossMusicRegistry.errors();   // C97: music too (was only /encounter music errors, D57)
                    var qerrs = com.ashraf.encounter.quest.QuestRegistry.errors();   // 0.8 (D110)
                    var nerrs = com.ashraf.encounter.npc.Npcs.problems();   // 0.8: dialogue and NPC files (D133)
                    var verrs = com.ashraf.encounter.pvp.Pvp.problems();   // 0.9: PvP arena and mode files (D150)
                    if (errs.isEmpty() && ferrs.isEmpty() && perrs.isEmpty() && merrs.isEmpty() && qerrs.isEmpty() && nerrs.isEmpty() && verrs.isEmpty())
                        c.getSource().sendSuccess(() -> Component.literal("No boss, boss music, faction, party progression, quest, dialogue, NPC or PvP file has a problem."), false);
                    errs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("boss " + id + ": " + why)));
                    merrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("boss music " + id + ": " + why)));
                    ferrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("faction " + id + ": " + why)));
                    perrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("party progression " + id + ": " + why)));
                    qerrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("quest " + id + ": " + why)));
                    nerrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal(id + ": " + why)));
                    verrs.forEach(why -> c.getSource().sendFailure(Component.literal(why)));
                    return errs.size() + merrs.size() + ferrs.size() + perrs.size() + qerrs.size() + nerrs.size() + verrs.size();
                }))
                .then(op("spawn").then(Commands.argument("boss", StringArgumentType.string()).suggests(BOSS_IDS).executes(c -> {
                    ResourceLocation id = bossId(c);
                    if (id == null) return 0;
                    CommandSourceStack src = c.getSource();
                    ServerLevel level = src.getLevel();
                    BossEntity boss = EncounterEntities.BOSS.get().create(level);
                    boss.moveTo(src.getPosition().x, src.getPosition().y, src.getPosition().z, src.getRotation().y, 0);
                    boss.setDefinition(id);
                    boss.setHome(BlockPos.containing(src.getPosition()));
                    boss.finalizeSpawn(level, level.getCurrentDifficultyAt(boss.blockPosition()), MobSpawnType.COMMAND, null);
                    level.addFreshEntity(boss);
                    src.sendSuccess(() -> Component.literal("Spawned " + id), true);
                    return 1;
                })))
                .then(op("place").then(Commands.argument("boss", StringArgumentType.string()).suggests(BOSS_IDS).executes(c -> {
                    ResourceLocation id = bossId(c);
                    if (id == null) return 0;
                    CommandSourceStack src = c.getSource();
                    var sp = BossSpawners.get(src.getServer()).place(src.getLevel(), BlockPos.containing(src.getPosition()), id);
                    src.sendSuccess(() -> Component.literal("Placed " + id + " as spawner " + sp.shortId() + ". It returns by its respawn rules after it dies."), true);
                    return 1;
                })))
                .then(op("arena").then(Commands.argument("structure", net.minecraft.commands.arguments.ResourceLocationArgument.id()).suggests(ARENAS)
                        .executes(c -> arena(c, BlockPos.containing(c.getSource().getPosition()), net.minecraft.world.level.block.Rotation.NONE))
                        .then(Commands.argument("corner", net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                                .executes(c -> arena(c, net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(c, "corner"), net.minecraft.world.level.block.Rotation.NONE))
                                .then(Commands.argument("rotation", net.minecraft.commands.arguments.TemplateRotationArgument.templateRotation())
                                        .executes(c -> arena(c, net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(c, "corner"),
                                                net.minecraft.commands.arguments.TemplateRotationArgument.getRotation(c, "rotation")))))))
                .then(op("spawners").executes(c -> {
                    var all = BossSpawners.get(c.getSource().getServer()).all();
                    if (all.isEmpty()) c.getSource().sendSuccess(() -> Component.literal("No placed bosses."), false);
                    for (var sp : all) {
                        c.getSource().sendSuccess(() -> Component.literal(sp.shortId() + "  " + sp.boss + "  at " + sp.pos.toShortString()
                                + "  " + sp.dimension.location() + "  " + (sp.liveBoss != null ? "alive" : "waiting to respawn")), false);
                    }
                    return all.size();
                }))
                .then(op("respawn").then(Commands.argument("spawner", StringArgumentType.word()).suggests(SPAWNER_IDS).executes(c -> {
                    var spawners = BossSpawners.get(c.getSource().getServer());
                    var sp = spawners.byShortId(StringArgumentType.getString(c, "spawner"));
                    if (sp == null) {
                        c.getSource().sendFailure(Component.literal("No such spawner. Try /encounter spawners."));
                        return 0;
                    }
                    boolean ok = spawners.spawnNow(c.getSource().getServer(), sp);
                    c.getSource().sendSuccess(() -> Component.literal(ok ? "Respawned." : "Not respawned: the boss is alive or its chunk is not loaded."), true);
                    return ok ? 1 : 0;
                })))
                .then(op("unplace").then(Commands.argument("spawner", StringArgumentType.word()).suggests(SPAWNER_IDS).executes(c -> {
                    var spawners = BossSpawners.get(c.getSource().getServer());
                    var sp = spawners.byShortId(StringArgumentType.getString(c, "spawner"));
                    if (sp == null) {
                        c.getSource().sendFailure(Component.literal("No such spawner."));
                        return 0;
                    }
                    spawners.remove(sp);
                    c.getSource().sendSuccess(() -> Component.literal("Removed spawner " + sp.shortId() + ". Its boss, if alive, stays until killed."), true);
                    return 1;
                })))
                .then(op("reset").executes(c -> {
                    int n = 0;
                    for (var e : c.getSource().getLevel().getAllEntities()) {
                        if (e instanceof BossEntity b && b.definition() != null) {
                            b.fight().resetFight(b.definition(), c.getSource().getLevel());
                            n++;
                        }
                    }
                    int reset = n;
                    c.getSource().sendSuccess(() -> Component.literal("Reset " + reset + " boss(es)."), true);
                    return n;
                }))
                .then(op("kill").executes(c -> {
                    int n = 0;
                    var spawners = BossSpawners.get(c.getSource().getServer());
                    for (var e : c.getSource().getLevel().getAllEntities()) {
                        if (e instanceof BossEntity b) {
                            if (b.spawnerId() != null) spawners.onBossGone(c.getSource().getServer(), b.spawnerId());
                            b.discard();
                            n++;
                        }
                    }
                    int killed = n;
                    c.getSource().sendSuccess(() -> Component.literal("Removed " + killed + " boss(es), without loot."), true);
                    return n;
                }));
    }

    /** An operator-only subcommand. The root stays open so player features (party, faction) can live under /encounter too. */
    private static LiteralArgumentBuilder<CommandSourceStack> op(String name) {
        return Commands.literal(name).requires(s -> s.hasPermission(2));
    }

    /** Arenas shipped with Encounter (any structure works; these are suggested). */
    private static final SuggestionProvider<CommandSourceStack> ARENAS = (ctx, b) -> SharedSuggestionProvider.suggest(java.util.List.of("encounter:throne_hall"), b);

    /** {@code /encounter arena <structure> [corner] [rotation]}: places the arena with its smallest corner at {@code corner} (D79). */
    private static int arena(CommandContext<CommandSourceStack> c, BlockPos corner, net.minecraft.world.level.block.Rotation rotation) {
        ResourceLocation id = net.minecraft.commands.arguments.ResourceLocationArgument.getId(c, "structure");
        var placed = com.ashraf.encounter.arena.Arenas.place(c.getSource().getLevel(), id, corner, rotation);
        if (placed == null) {
            c.getSource().sendFailure(Component.literal("No structure " + id + "."));
            return 0;
        }
        var box = placed.box();
        c.getSource().sendSuccess(() -> Component.literal("Placed " + id + " from " + box.minX() + " " + box.minY() + " " + box.minZ() + " to "
                + box.maxX() + " " + box.maxY() + " " + box.maxZ() + "."), true);
        for (var sp : placed.bosses())
            c.getSource().sendSuccess(() -> Component.literal("Boss " + sp.boss + " placed at " + sp.pos.toShortString() + " (spawner " + sp.shortId() + ")."), true);
        for (String bad : placed.unknownBosses()) c.getSource().sendFailure(Component.literal("Marker names unknown boss " + bad + "; no boss placed there."));
        for (var n : placed.npcs())
            c.getSource().sendSuccess(() -> Component.literal(n.displayName() + " stands at " + n.blockPosition().toShortString() + "."), true);
        for (String bad : placed.unknownNpcs()) c.getSource().sendFailure(Component.literal("Marker names unknown NPC preset " + bad + "; nobody placed there."));
        return 1 + placed.bosses().size();
    }

    private static ResourceLocation bossId(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(c, "boss"));
        if (id == null || BossRegistry.get(id).isEmpty()) {
            c.getSource().sendFailure(Component.literal("Unknown boss. Try /encounter list."));
            return null;
        }
        return id;
    }
}
