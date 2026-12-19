package com.ashraf.encounter.npc;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Comparator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /encounter npc spawn <preset> | list | set <property> <value> | refresh} (operators, D132). {@code set} and {@code refresh}
 * act on the nearest quest giver within 8 blocks.
 */
final class NpcCommands {
    private NpcCommands() {}

    private static final SuggestionProvider<CommandSourceStack> PRESET_IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Npcs.PRESETS.all().keySet().stream().map(ResourceLocation::toString), b);
    private static final SuggestionProvider<CommandSourceStack> DIALOGUE_IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(Npcs.DIALOGUES.all().keySet().stream().map(ResourceLocation::toString), b);

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("encounter").then(npc())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> npc() {
        return Commands.literal("npc").requires(s -> s.hasPermission(2))
                .then(Commands.literal("spawn").then(Commands.argument("preset", StringArgumentType.string()).suggests(PRESET_IDS).executes(NpcCommands::spawn)))
                .then(Commands.literal("list").executes(c -> {
                    var ids = Npcs.PRESETS.all().keySet().stream().map(ResourceLocation::toString).sorted().toList();
                    c.getSource().sendSuccess(() -> Component.literal(ids.isEmpty() ? "No NPC presets loaded." : "NPC presets: " + String.join(", ", ids)), false);
                    return ids.size();
                }))
                .then(Commands.literal("set")
                        .then(Commands.literal("name").then(Commands.argument("value", StringArgumentType.greedyString()).executes(c -> set(c, "name"))))
                        .then(Commands.literal("model").then(Commands.argument("value", StringArgumentType.word())
                                .suggests((x, b) -> SharedSuggestionProvider.suggest(NpcDef.MODELS, b)).executes(c -> set(c, "model"))))
                        .then(Commands.literal("skin").then(Commands.argument("value", StringArgumentType.greedyString()).executes(c -> set(c, "skin"))))
                        .then(Commands.literal("dialogue").then(Commands.argument("value", StringArgumentType.greedyString()).suggests(DIALOGUE_IDS).executes(c -> set(c, "dialogue"))))
                        .then(Commands.literal("ghost").then(Commands.argument("on", BoolArgumentType.bool()).executes(c -> {
                            QuestGiverEntity n = nearest(c);
                            if (n == null) return 0;
                            n.setGhost(BoolArgumentType.getBool(c, "on"));
                            return ok(c, "Ghost " + (n.ghost() ? "on" : "off") + " for " + n.displayName() + ".");
                        }))))
                .then(Commands.literal("refresh").executes(c -> {
                    QuestGiverEntity n = nearest(c);
                    if (n == null) return 0;
                    NpcDef d = Npcs.PRESETS.get(n.preset()).orElse(null);
                    if (d == null) return fail(c, n.displayName() + " has no preset that is loaded (" + (n.preset().isEmpty() ? "none" : n.preset()) + ").");
                    n.apply(n.preset(), d);
                    return ok(c, "Re-read " + n.preset() + " onto " + n.displayName() + ".");
                }));
    }

    private static int spawn(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "preset");
        NpcDef d = Npcs.PRESETS.get(id).orElse(null);
        if (d == null) return fail(c, "No NPC preset " + id + ". Try /encounter npc list.");
        CommandSourceStack src = c.getSource();
        ServerLevel level = src.getLevel();
        QuestGiverEntity n = Npcs.QUEST_GIVER.get().create(level);
        if (n == null) return 0;
        Vec3 pos = src.getPosition();
        n.moveTo(pos.x, pos.y, pos.z, src.getRotation().y, 0);
        n.setYHeadRot(src.getRotation().y);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(n.blockPosition()), MobSpawnType.COMMAND, null);
        n.apply(ResourceLocation.parse(id).toString(), d);
        level.addFreshEntity(n);
        return ok(c, "Placed " + d.name() + ".");
    }

    private static int set(CommandContext<CommandSourceStack> c, String what) {
        QuestGiverEntity n = nearest(c);
        if (n == null) return 0;
        String v = StringArgumentType.getString(c, "value").strip();
        switch (what) {
            case "name" -> {
                if (v.isEmpty() || v.length() > NpcDef.MAX_NAME) return fail(c, "A name is 1 to " + NpcDef.MAX_NAME + " characters.");
                n.setCustomName(Component.literal(v));
            }
            case "model" -> {
                if (!NpcDef.MODELS.contains(v)) return fail(c, "The model is one of " + NpcDef.MODELS + ".");
                n.setModel(v);
            }
            case "skin" -> {
                if (!v.isEmpty() && (!v.endsWith(".png") || ResourceLocation.tryParse(v) == null)) return fail(c, "A skin is a texture like encounter:textures/entity/npc/herald.png.");
                n.setSkin(v);
            }
            default -> {
                if (Npcs.DIALOGUES.get(v).isEmpty()) return fail(c, "No dialogue " + v + ".");
                n.setDialogue(ResourceLocation.parse(v).toString());
            }
        }
        return ok(c, "Set " + what + " of " + n.displayName() + ".");
    }

    private static QuestGiverEntity nearest(CommandContext<CommandSourceStack> c) {
        Vec3 at = c.getSource().getPosition();
        QuestGiverEntity n = c.getSource().getLevel().getEntitiesOfClass(QuestGiverEntity.class, new AABB(at, at).inflate(8)).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(at))).orElse(null);
        if (n == null) fail(c, "No quest giver within 8 blocks.");
        return n;
    }

    private static int ok(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), true);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendFailure(Component.literal(s));
        return 0;
    }
}
