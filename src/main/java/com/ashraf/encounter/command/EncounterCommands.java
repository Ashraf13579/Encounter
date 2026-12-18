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
 * {@code /encounter list | errors | spawn <boss> | kill | reset | place <boss> | spawners | respawn <spawner> | unplace <spawner>}.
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
                    if (errs.isEmpty() && ferrs.isEmpty() && perrs.isEmpty())
                        c.getSource().sendSuccess(() -> Component.literal("No boss, faction or party progression file failed to load in the last reload."), false);
                    errs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("boss " + id + ": " + why)));
                    ferrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("faction " + id + ": " + why)));
                    perrs.forEach((id, why) -> c.getSource().sendFailure(Component.literal("party progression " + id + ": " + why)));
                    return errs.size() + ferrs.size() + perrs.size();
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

    private static ResourceLocation bossId(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(c, "boss"));
        if (id == null || BossRegistry.get(id).isEmpty()) {
            c.getSource().sendFailure(Component.literal("Unknown boss. Try /encounter list."));
            return null;
        }
        return id;
    }
}
