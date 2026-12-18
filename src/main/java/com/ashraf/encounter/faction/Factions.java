package com.ashraf.encounter.faction;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.events.AlignmentChangedEvent;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Alignment (D10): points per player per faction, changed by kills according to each faction's rules. Kept through death and saved
 * with the player. Commands: {@code /encounter faction list | show [player] | set <player> <faction> <points> | add ...}.
 */
public final class Factions {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Encounter.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<FactionPoints>> POINTS = ATTACHMENTS.register("faction_points",
            () -> AttachmentType.builder(() -> FactionPoints.EMPTY).serialize(FactionPoints.CODEC).copyOnDeath().build());

    private Factions() {}

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        FactionRegistry.register();
        NeoForge.EVENT_BUS.addListener(Factions::onDeath);
        NeoForge.EVENT_BUS.addListener(Factions::onBossDefeated);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("encounter").then(tree())));
    }

    // ---- reading and changing points ----

    public static int points(ServerPlayer player, ResourceLocation faction) {
        FactionDef def = FactionRegistry.get(faction).orElse(null);
        return def == null ? 0 : player.getData(POINTS).get(faction.toString(), def.start());
    }

    /** Adds {@code delta} (clamped to the faction's range), tells the player, posts {@link AlignmentChangedEvent}. Returns the new points. */
    public static int add(ServerPlayer player, ResourceLocation faction, int delta) {
        FactionDef def = FactionRegistry.get(faction).orElse(null);
        if (def == null) return 0;
        long sum = (long) points(player, faction) + delta;   // long: a huge delta must not wrap around (review C25)
        return set(player, faction, (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, sum)));
    }

    public static int set(ServerPlayer player, ResourceLocation faction, int value) {
        FactionDef def = FactionRegistry.get(faction).orElse(null);
        if (def == null) return 0;
        int old = points(player, faction);
        int now = def.clamp(value);
        if (now == old) return now;
        player.setData(POINTS, player.getData(POINTS).with(faction.toString(), now));
        String oldTier = def.tierOf(old), newTier = def.tierOf(now);
        ChatFormatting colour = ChatFormatting.getByName(def.color());
        int delta = now - old;
        player.displayClientMessage(Component.literal((delta > 0 ? "+" : "") + delta + " " + def.name() + " (" + now + ", " + newTier + ")")
                .withStyle(colour == null ? ChatFormatting.WHITE : colour), true);
        if (!oldTier.equals(newTier)) {
            player.sendSystemMessage(Component.literal("You are now " + newTier + " of " + def.name() + ".")
                    .withStyle(colour == null ? ChatFormatting.WHITE : colour).withStyle(ChatFormatting.BOLD));
        }
        NeoForge.EVENT_BUS.post(new AlignmentChangedEvent(player, faction, old, now, oldTier, newTier));
        return now;
    }

    // ---- kills ----

    private static void onDeath(LivingDeathEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer killer) || e.getEntity() instanceof BossEntity) return;   // bosses: see onBossDefeated
        LivingEntity victim = e.getEntity();
        if (victim == killer) return;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
        Set<String> tags = victim.getType().builtInRegistryHolder().tags().map(t -> t.location().toString()).collect(Collectors.toSet());
        for (var entry : FactionRegistry.all().entrySet()) {
            int victimPoints = victim instanceof ServerPlayer vp ? points(vp, entry.getKey()) : 0;
            int delta = entry.getValue().pointsFor(new FactionDef.KillFacts(id, tags, "", victim instanceof Player, victimPoints));
            if (delta != 0) add(killer, entry.getKey(), delta);
        }
    }

    /** A boss kill rewards everyone who took part (D9), not only the last hit. */
    private static void onBossDefeated(BossFightEvent.Defeated e) {
        BossEntity boss = e.getBoss();
        if (boss.getServer() == null) return;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(boss.getType()).toString();
        Set<String> tags = boss.getType().builtInRegistryHolder().tags().map(t -> t.location().toString()).collect(Collectors.toSet());
        for (UUID u : e.getParticipants()) {
            ServerPlayer p = boss.getServer().getPlayerList().getPlayer(u);
            if (p == null) continue;
            for (var entry : FactionRegistry.all().entrySet()) {
                int delta = entry.getValue().pointsFor(new FactionDef.KillFacts(id, tags, boss.definitionId(), false, 0));
                if (delta != 0) add(p, entry.getKey(), delta);
            }
        }
    }

    // ---- commands ----

    private static final SuggestionProvider<CommandSourceStack> FACTION_IDS = (ctx, b) ->
            SharedSuggestionProvider.suggest(FactionRegistry.all().keySet().stream().map(ResourceLocation::toString), b);

    private static LiteralArgumentBuilder<CommandSourceStack> tree() {
        return Commands.literal("faction")
                .then(Commands.literal("list").executes(c -> {
                    if (FactionRegistry.all().isEmpty()) c.getSource().sendSuccess(() -> Component.literal("No factions loaded."), false);
                    FactionRegistry.all().forEach((id, def) -> c.getSource().sendSuccess(() -> Component.literal(id + "  " + def.name() + "  tiers: "
                            + def.tiers().stream().map(t -> t.name() + " (" + t.from() + ")").collect(Collectors.joining(", "))), false));
                    return FactionRegistry.all().size();
                }))
                .then(Commands.literal("show")
                        .executes(c -> show(c, c.getSource().getPlayerOrException()))
                        .then(Commands.argument("player", EntityArgument.player()).requires(s -> s.hasPermission(2))
                                .executes(c -> show(c, EntityArgument.getPlayer(c, "player")))))
                .then(Commands.literal("set").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("faction", StringArgumentType.string()).suggests(FACTION_IDS)
                                        .then(Commands.argument("points", IntegerArgumentType.integer())
                                                .executes(c -> change(c, false))))))
                .then(Commands.literal("add").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("faction", StringArgumentType.string()).suggests(FACTION_IDS)
                                        .then(Commands.argument("points", IntegerArgumentType.integer())
                                                .executes(c -> change(c, true))))));
    }

    private static int show(CommandContext<CommandSourceStack> c, ServerPlayer who) {
        if (FactionRegistry.all().isEmpty()) {
            c.getSource().sendSuccess(() -> Component.literal("No factions loaded."), false);
            return 0;
        }
        FactionRegistry.all().forEach((id, def) -> {
            int pts = points(who, id);
            c.getSource().sendSuccess(() -> Component.literal(who.getName().getString() + ": " + def.name() + " " + pts + " (" + def.tierOf(pts) + ")"), false);
        });
        return FactionRegistry.all().size();
    }

    private static int change(CommandContext<CommandSourceStack> c, boolean add) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = EntityArgument.getPlayer(c, "player");
        ResourceLocation id = ResourceLocation.tryParse(StringArgumentType.getString(c, "faction"));
        if (id == null || FactionRegistry.get(id).isEmpty()) {
            c.getSource().sendFailure(Component.literal("Unknown faction. Try /encounter faction list."));
            return 0;
        }
        int v = IntegerArgumentType.getInteger(c, "points");
        int now = add ? add(p, id, v) : set(p, id, v);
        c.getSource().sendSuccess(() -> Component.literal(p.getName().getString() + " now has " + now + " in " + id), true);
        return 1;
    }
}
