package com.ashraf.encounter.quest;

import com.ashraf.encounter.party.PartyBook;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Quest and flag commands (D119): {@code /encounter quest list | log | abandon <quest>} for everyone;
 * {@code give | progress | complete | reset | deliver <player> <quest>}, {@code board <pos> <board id>} and
 * {@code /encounter flag set | clear | list <player> [flag]} for operators.
 */
final class QuestCommands {
    private QuestCommands() {}

    private static final SuggestionProvider<CommandSourceStack> QUEST_IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(QuestRegistry.all().keySet().stream().map(ResourceLocation::toString), b);

    static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("encounter").then(quest()).then(flag())));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> quest() {
        return Commands.literal("quest")
                .then(Commands.literal("list").executes(QuestCommands::list))
                .then(Commands.literal("log").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!QuestNet.openLog(p)) list(c);
                    return 1;
                }))
                .then(Commands.literal("abandon").then(Commands.argument("quest", StringArgumentType.string()).suggests(QUEST_IDS)
                        .executes(c -> answer(c, Quests.abandon(c.getSource().getPlayerOrException(), id(c)), "Abandoned."))))
                .then(opPlayerQuest("give", (c, p, id) -> answer(c, Quests.accept(p, id, false), "Gave " + id + " to " + p.getName().getString() + ".")))
                .then(opPlayerQuest("complete", (c, p, id) -> answer(c, Quests.forceComplete(p, id), "Completed " + id + " for " + p.getName().getString() + ".")))
                .then(opPlayerQuest("deliver", (c, p, id) -> {
                    String line = QuestTriggers.deliver(p, id);
                    c.getSource().sendSuccess(() -> Component.literal(line), false);
                    return 1;
                }))
                .then(opPlayerQuest("progress", QuestCommands::progress))
                .then(Commands.literal("reset").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.literal("all").executes(c -> reset(c, EntityArgument.getPlayer(c, "player"), null)))
                                .then(Commands.argument("quest", StringArgumentType.string()).suggests(QUEST_IDS)
                                        .executes(c -> reset(c, EntityArgument.getPlayer(c, "player"), id(c))))))
                .then(Commands.literal("board").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("board", StringArgumentType.string()).executes(QuestCommands::board))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> flag() {
        return Commands.literal("flag").requires(s -> s.hasPermission(2))
                .then(Commands.literal("list").then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "player");
                    var flags = Quests.data(p).flags().stream().sorted().toList();
                    c.getSource().sendSuccess(() -> Component.literal(p.getName().getString() + ": " + (flags.isEmpty() ? "no flags" : String.join(", ", flags))), false);
                    return flags.size();
                })))
                .then(Commands.literal("set").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("flag", StringArgumentType.string()).executes(c -> setFlag(c, true)))))
                .then(Commands.literal("clear").then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("flag", StringArgumentType.string()).executes(c -> setFlag(c, false)))));
    }

    private interface PlayerQuestCommand {
        int run(CommandContext<CommandSourceStack> c, ServerPlayer p, ResourceLocation id) throws com.mojang.brigadier.exceptions.CommandSyntaxException;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> opPlayerQuest(String name, PlayerQuestCommand cmd) {
        return Commands.literal(name).requires(s -> s.hasPermission(2))
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", StringArgumentType.string()).suggests(QUEST_IDS)
                                .executes(c -> cmd.run(c, EntityArgument.getPlayer(c, "player"), id(c)))));
    }

    private static ResourceLocation id(CommandContext<CommandSourceStack> c) {
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(c, "quest"));
        return id == null ? ResourceLocation.withDefaultNamespace("missing") : id;
    }

    private static int answer(CommandContext<CommandSourceStack> c, String error, String ok) {
        if (error != null) {
            c.getSource().sendFailure(Component.literal(error));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal(ok), true);
        return 1;
    }

    /** Everyone: your active quests (own and party) and what is done; operators without a player: every loaded quest. */
    private static int list(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        if (!(src.getEntity() instanceof ServerPlayer p)) {
            if (QuestRegistry.all().isEmpty()) src.sendSuccess(() -> Component.literal("No quests loaded."), false);
            QuestRegistry.all().forEach((id, def) -> src.sendSuccess(() -> Component.literal(id + "  " + def.title() + (def.party() ? "  (party)" : "")), false));
            return QuestRegistry.all().size();
        }
        List<QuestLines.Line> lines = QuestLines.log(p);
        if (lines.isEmpty()) src.sendSuccess(() -> Component.literal("No active quests. Find a quest board."), false);
        for (QuestLines.Line l : lines) {
            src.sendSuccess(() -> Component.literal(l.title() + (l.party() ? " (party)" : "") + ": " + l.stageText()).withStyle(ChatFormatting.GOLD), false);
            for (String o : l.objectives()) src.sendSuccess(() -> Component.literal("  " + o), false);
        }
        return lines.size();
    }

    private static int progress(CommandContext<CommandSourceStack> c, ServerPlayer p, ResourceLocation id) {
        QuestDef def = QuestRegistry.get(id).orElse(null);
        if (def == null) return answer(c, "no quest " + id, "");
        QuestBook book = Quests.bookFor(p, def);
        if (book == null) return answer(c, "a party quest and " + p.getName().getString() + " has no party", "");
        QuestProgress prog = book.active().get(id.toString());
        QuestBook.Done done = book.done().get(id.toString());
        String state = prog == null ? "not active" : "stage " + (prog.stage() + 1) + " of " + def.stages().size() + ", counts " + prog.counts();
        String d = done == null ? "never completed" : "completed " + done.times() + "x";
        c.getSource().sendSuccess(() -> Component.literal(def.title() + " (" + p.getName().getString() + (def.party() ? ", party" : "") + "): " + state + "; " + d), false);
        return 1;
    }

    private static int reset(CommandContext<CommandSourceStack> c, ServerPlayer p, ResourceLocation only) {
        PlayerQuests d = Quests.data(p);
        PartyBook.Party party = Quests.party(p);
        PartyQuestData store = PartyQuestData.get(p.getServer());
        if (only == null) {
            Quests.setData(p, d.withBook(QuestBook.EMPTY));
            if (party != null) store.put(party.id, QuestBook.EMPTY);
        } else {
            Quests.setData(p, d.withBook(d.book().reset(only.toString())));
            if (party != null) store.put(party.id, store.book(party.id).reset(only.toString()));
        }
        QuestNet.refresh(p.getServer(), p, party == null ? null : party.id);
        return answer(c, null, "Reset " + (only == null ? "every quest" : only.toString()) + " for " + p.getName().getString()
                + (party != null ? " and their party" : "") + ".");
    }

    private static int board(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        String id = StringArgumentType.getString(c, "board");
        if (ResourceLocation.tryParse(id) == null) return answer(c, "a board id looks like mymap:tavern", "");
        if (!(c.getSource().getLevel().getBlockEntity(pos) instanceof QuestBoardBlockEntity be)) return answer(c, "no quest board there", "");
        be.setBoard(id);
        return answer(c, null, "That board now shows quests for " + id + ".");
    }

    private static int setFlag(CommandContext<CommandSourceStack> c, boolean on) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        String f = PlayerQuests.cleanFlag(StringArgumentType.getString(c, "flag"));
        if (f == null) return answer(c, "a flag is up to " + PlayerQuests.MAX_FLAG + " characters of a-z 0-9 _ - . / :", "");
        PlayerQuests d = Quests.data(p);
        PlayerQuests now = on ? d.withFlag(f) : d.withoutFlag(f);
        if (on && now == d && !d.flags().contains(f)) return answer(c, "too many flags (" + PlayerQuests.MAX_FLAGS + ")", "");
        Quests.setData(p, now);
        if (on) QuestTriggers.recheck(p);
        return answer(c, null, (on ? "Set " : "Cleared ") + f + " for " + p.getName().getString() + ".");
    }
}
