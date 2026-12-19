package com.ashraf.encounter.boss;

import com.ashraf.encounter.boss.ability.AbilityContext;
import com.ashraf.encounter.boss.ability.AbilityType;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.ashraf.encounter.core.events.BossFightEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The server-side fight state of one boss: the phase machine, the ability loop, dash, leap, shield and the reset when a fight
 * is lost. The entity owns one of these and calls {@link #tick} every server tick.
 */
public final class BossFight {
    private final BossEntity boss;

    private int abilityDelay;
    private AbilityDef active;
    private AbilityContext context;
    private int telegraphLeft;
    private AbilityType last;
    /** Follow-ups still to come in the current combo (D76): the {@code then} list of the ability that started it, and the next index. */
    private List<AbilityDef> chain = List.of();
    private boolean followUp;   // the active ability is a combo's follow-up
    private int chainDelay;     // the pause after the combo: the head's
    private int chainNext;
    /** An ability with {@code land} chosen in the air waits here while the flyer lands, then starts on the ground (C158). */
    private AbilityDef afterLanding;
    /** Who it was chosen against: the target goal may drop the boss's target for a tick while it lands (C166). */
    private LivingEntity afterLandingTarget;

    private double dashDamage, dashSpeed;
    private Vec3 dashDir = Vec3.ZERO;
    private int dashTicks;

    private boolean slamPending;
    private double slamDamage, slamRadius;
    private int airTicks;

    private int shieldTicks;
    private double shieldReduction;
    /** Phase-enter invulnerability (D42). */
    private int invulnerableTicks;

    private boolean engaged;
    private int idleTicks;
    private int scaledPlayers;
    /** How many times each ability object has run in this fight (identity, not equality: two identical-looking abilities are separate). */
    private final Map<AbilityDef, Integer> uses = new IdentityHashMap<>();

    BossFight(BossEntity boss) {
        this.boss = boss;
    }

    public boolean engaged() { return engaged; }
    /** True while a dash holds the boss's speed (an ability that roots the boss must not cancel it). */
    public boolean dashing() { return dashTicks > 0; }
    /** In the air after a leap; its slam lands (and hurts) on the tick this turns false. */
    public boolean leaping() { return slamPending; }
    public int shieldTicks() { return shieldTicks; }
    public double shieldReduction() { return shieldReduction; }
    public int invulnerableTicks() { return invulnerableTicks; }
    /** True while a combo (D76) still has follow-ups to start. */
    public boolean inCombo() { return chainNext < chain.size(); }
    /** The ability whose telegraph is running now, or null. */
    public AbilityDef activeAbility() { return active; }

    /** Marks the fight as started; normally set when the boss gets a target with a player in range. */
    public void engage() {
        boolean starting = !engaged;
        engaged = true;
        idleTicks = 0;
        BossDefinition d = boss.definition();
        if (!starting || d == null || !(boss.level() instanceof ServerLevel sl)) return;
        int players = playersNearHome(d, sl);
        scaledPlayers = players;
        boss.applyScaling(players);
        if (boss.phaseIndex() == 0) runOnEnter(d.phases().get(0));
        NeoForge.EVENT_BUS.post(new BossFightEvent.Start(boss, players));
    }

    /** Players counted for scaling when this fight started (0 before the first engagement). */
    public int scaledPlayers() { return scaledPlayers; }

    private int playersNearHome(BossDefinition d, ServerLevel level) {
        Vec3 home = Vec3.atBottomCenterOf(boss.home());
        double r = d.reset().radius();
        int n = 0;
        for (ServerPlayer p : level.players()) if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.position().distanceToSqr(home) <= r * r) n++;   // creative watchers do not scale the boss (review C25)
        return n;
    }

    /** True when {@code max_uses} says this ability has run enough times in this fight. */
    public boolean exhausted(AbilityDef a) {
        return a.maxUses() > 0 && uses.getOrDefault(a, 0) >= a.maxUses();
    }

    public int usesOf(AbilityDef a) {
        return uses.getOrDefault(a, 0);
    }

    private void runOnEnter(PhaseDef phase) {
        if (phase.onEnter().isEmpty() || !(boss.level() instanceof ServerLevel sl) || sl.getServer() == null) return;
        var source = boss.createCommandSourceStack().withPermission(2).withSuppressedOutput();
        for (String cmd : phase.onEnter()) {
            if (!cmd.isBlank()) sl.getServer().getCommands().performPrefixedCommand(source, cmd);
        }
    }

    /** A lunge along {@code dir}: the speed is held for about 10 ticks (friction would stop it after 3 or 4 blocks), so it covers about speed x 10 blocks. */
    public void startDash(double damage, Vec3 dir, double speed) {
        dashDamage = damage;
        dashDir = dir;
        dashSpeed = speed;
        dashTicks = 10;
    }

    public void startSlam(double damage, double radius) {
        slamPending = true;
        slamDamage = damage;
        slamRadius = radius;
        airTicks = 0;
    }

    public void startShield(int ticks, double reduction) {
        shieldTicks = ticks;
        shieldReduction = reduction;
    }

    void tick(BossDefinition d, ServerLevel level) {
        if (invulnerableTicks > 0) invulnerableTicks--;
        if (shieldTicks > 0) {
            shieldTicks--;
            if (shieldTicks % 10 == 0) level.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT, boss.getX(), boss.getY() + boss.getBbHeight() / 2, boss.getZ(), 6, 0.6, 0.8, 0.6, 0.3);
        }
        int phase = PhaseSelector.phaseFor(d.thresholds(), boss.getHealth() / boss.getMaxHealth(), boss.phaseIndex());
        if (phase != boss.phaseIndex()) enterPhase(d, phase);

        if (dashTicks > 0) tickDash(level);
        if (slamPending) tickSlam(level);
        tickReset(d, level);
        tickAbilities(d.phases().get(boss.phaseIndex()), level);
    }

    private void enterPhase(BossDefinition d, int phase) {
        int from = boss.phaseIndex();
        boss.setPhase(phase);
        cutAbility();
        PhaseDef p = d.phases().get(phase);
        // D42: the phase's enter clip (or the boss's phase_enter) plays, the boss cannot be hurt for enter_invulnerable ticks and starts
        // no ability until both are over
        String clip = !p.enterAnimation().isEmpty() ? p.enterAnimation() : phase > 0 ? d.animations().phaseEnter() : "";
        boss.animator().play(clip, 0, false);
        invulnerableTicks = p.enterInvulnerable();
        abilityDelay = Math.max(20, p.enterInvulnerable());
        NeoForge.EVENT_BUS.post(new BossFightEvent.PhaseChange(boss, from, phase, p.id()));
        runOnEnter(p);
        boss.applyBar(p.barColor().isEmpty() ? d.bar().color() : p.barColor());
        if (phase > 0 && !p.message().isBlank() && boss.level() instanceof ServerLevel sl) {
            for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, boss.getBoundingBox().inflate(64))) {
                sp.displayClientMessage(Component.literal(p.message()), true);
            }
        }
    }

    /** An ability is stopped before it lands (phase change, reset): its windup stops and a landed flyer may take off again. */
    private void cutAbility() {
        if (active != null) {
            if (!active.windupClip().isEmpty()) boss.animator().stop();
            boss.flight().abilityDone(0);
        }
        if (afterLanding != null) boss.flight().abilityDone(0);
        afterLanding = null;
        afterLandingTarget = null;
        clearAbility();
        chain = List.of();   // a cut ability ends its combo too
        chainNext = 0;
    }

    private void clearAbility() {
        active = null;
        context = null;
        telegraphLeft = 0;
    }

    private void tickAbilities(PhaseDef phase, ServerLevel level) {
        if (active != null) {
            AbilityType type = AbilityType.byName(active.type());
            if (telegraphLeft > 0) {
                type.telegraph(context, telegraphLeft);
                telegraphLeft--;
            } else {
                type.execute(context);
                boss.animator().release(active);
                if (active.land() && type != AbilityType.DIVE) boss.flight().abilityDone(boss.definition() == null ? 40 : boss.definition().movement().landTicks());
                uses.merge(active, 1, Integer::sum);
                // D76: a follow-up's own cooldown is ignored; the head's pause (its cooldown or the phase's) comes after the last follow-up
                abilityDelay = followUp ? chainDelay : Math.max(active.cooldown(), phase.abilityDelay());
                last = type;
                if (!followUp && !active.then().isEmpty()) {   // a combo; its follow-ups start one after another
                    chain = active.then();
                    chainNext = 0;
                    chainDelay = abilityDelay;
                }
                clearAbility();
            }
            return;
        }
        if (boss.flight().busy()) return;   // D96: nothing starts while a flyer takes off, lands or dives
        if (afterLanding != null) {
            if (boss.flight().flying()) return;   // the landing has not begun yet (the flight starts it on its next tick)
            LivingEntity t = boss.getTarget();
            if ((t == null || !t.isAlive()) && afterLandingTarget != null && afterLandingTarget.isAlive() && afterLandingTarget.level() == level) {
                t = afterLandingTarget;
                boss.setTarget(t);
            }
            AbilityDef a = afterLanding;
            afterLanding = null;
            afterLandingTarget = null;
            if (t != null && t.isAlive()) begin(a, t, level);
            else boss.flight().abilityDone(0);
            return;
        }
        if (chainNext < chain.size()) {
            if (dashTicks > 0 || slamPending) return;   // the next step locks its spot where the lunge or leap ends, not where it began (review C86)
            AbilityDef nextUp = chain.get(chainNext++);
            LivingEntity t = boss.getTarget();
            if (t != null && t.isAlive()) {
                begin(nextUp, t, level);
                followUp = true;
                return;
            }
            chain = List.of();   // the target is gone: the combo ends here
        }
        LivingEntity target = boss.getTarget();
        if (target == null || phase.abilities().isEmpty()) return;
        if (abilityDelay > 0) {
            abilityDelay--;
            return;
        }
        AbilityDef chosen = pick(phase.abilities());
        if (chosen == null) return;
        begin(chosen, target, level);
        followUp = false;
    }

    /** Starts one ability now: the warning first, then the effect. Used by the loop, and by tests and tools to try an ability on its own. */
    public void force(AbilityDef def, LivingEntity target, ServerLevel level) {
        boss.setTarget(target);
        cutAbility();
        begin(def, target, level);
        followUp = false;
    }

    private void begin(AbilityDef chosen, LivingEntity target, ServerLevel level) {
        boolean dive = AbilityType.byName(chosen.type()) == AbilityType.DIVE;
        if (chosen.land() && !dive && boss.flight().flying()) {
            // land first, then warn and strike on the ground: before, the warning ran during the landing, its windup clip replaced the
            // land clip, the hover hold fought the descent, and the ability went off before (or as) it touched down (C158)
            boss.flight().landForAbility();
            afterLanding = chosen;
            afterLandingTarget = target;
            if (!engaged) engage();
            return;
        }
        Vec3 anchor = chosen.atTarget() ? target.position() : boss.position();
        Vec3 dir = target.position().subtract(boss.position()).multiply(1, 0, 1).normalize();
        active = chosen;
        context = new AbilityContext(boss, level, chosen, anchor, dir);
        telegraphLeft = chosen.telegraph();
        boss.animator().windup(chosen);   // D40: the windup lasts the telegraph
        if (chosen.land() && !dive) boss.flight().landForAbility();   // a crashing dive comes down by itself (D97)
        if (boss.flight().flying()) boss.flight().hold(chosen.telegraph());   // hover in place while it warns
        if (!engaged) engage();
    }

    /** True when {@code when} (D96) lets this ability start now: {@code air} only while flying, {@code ground} only while standing. */
    public boolean fitsFlight(AbilityDef a) {
        boolean air = boss.flight().flying();
        return switch (a.when()) {
            case AbilityDef.AIR -> air;
            case AbilityDef.GROUND -> !air;
            default -> true;
        };
    }

    /** Weighted pick that never repeats the same ability type twice in a row when there is a choice. */
    private AbilityDef pick(List<AbilityDef> list) {
        List<AbilityDef> usable = list.stream().filter(a -> !exhausted(a) && fitsFlight(a)).toList();
        if (usable.isEmpty()) return null;
        int total = 0;
        for (AbilityDef a : usable) if (usable.size() == 1 || AbilityType.byName(a.type()) != last) total += a.weight();
        if (total <= 0) return usable.get(0);
        int roll = boss.getRandom().nextInt(total);
        for (AbilityDef a : usable) {
            if (usable.size() > 1 && AbilityType.byName(a.type()) == last) continue;
            roll -= a.weight();
            if (roll < 0) return a;
        }
        return usable.get(0);
    }

    private void tickDash(ServerLevel level) {
        dashTicks--;
        Vec3 m = boss.getDeltaMovement();
        boss.setDeltaMovement(dashDir.x * dashSpeed, m.y, dashDir.z * dashSpeed);
        boss.hurtMarked = true;
        AABB box = boss.getBoundingBox().inflate(0.6);
        for (Player p : level.getEntitiesOfClass(Player.class, box, x -> !x.isSpectator())) {
            p.hurt(level.damageSources().mobAttack(boss), (float) boss.abilityDamage(dashDamage));
            dashTicks = 0;
        }
    }

    private void tickSlam(ServerLevel level) {
        airTicks++;
        if (airTicks > 4 && boss.onGround()) {
            slamPending = false;
            AbilityDef slam = AbilityDef.basic("aoe_circle", 1, slamRadius, slamDamage);
            AbilityType.AOE_CIRCLE.execute(new AbilityContext(boss, level, slam, boss.position(), Vec3.ZERO));
        } else if (airTicks > 100) {
            slamPending = false;
        }
    }

    /**
     * Runs a boss file's command list as the boss (@s), positioned at its home (~ is the arena it guards, wherever it fell), permission 2,
     * no chat output: on_reset, on_death (D100). {@code execute at @s run ...} reaches where the boss itself is.
     */
    static void runCommands(BossEntity boss, java.util.List<String> commands) {
        if (commands.isEmpty() || !(boss.level() instanceof ServerLevel sl)) return;
        var source = boss.createCommandSourceStack().withPosition(Vec3.atBottomCenterOf(boss.home())).withPermission(2).withSuppressedOutput();
        for (String cmd : commands) if (!cmd.isBlank()) sl.getServer().getCommands().performPrefixedCommand(source, cmd);
    }

    // ---- losing a fight ----

    /** Who a boss may pick as its first target: vanilla's combat rules (no creative or invisible-at-range players, peaceful, allies). */
    private static final net.minecraft.world.entity.ai.targeting.TargetingConditions ENGAGE = net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat();

    private void tickReset(BossDefinition d, ServerLevel level) {
        ResetDef r = d.reset();
        Vec3 home = Vec3.atBottomCenterOf(boss.home());
        double rad = r.radius();
        boolean anyone = false;
        ServerPlayer seen = null;
        for (ServerPlayer p : level.players()) {
            if (p.isAlive() && !p.isSpectator() && p.position().distanceToSqr(home) <= rad * rad) {
                anyone = true;
                // D103: before a fight, the nearest player he can see inside his arena is his target at once (vanilla's target goal
                // looks at random intervals, which left a player standing in the hall for up to several seconds)
                if (!engaged && boss.getTarget() == null && ENGAGE.test(boss, p) && boss.getSensing().hasLineOfSight(p)
                        && (seen == null || boss.distanceToSqr(p) < boss.distanceToSqr(seen))) seen = p;
            }
        }
        if (seen != null) boss.setTarget(seen);
        if (boss.getTarget() != null && anyone && !engaged) engage();
        if (!engaged) return;
        idleTicks = anyone ? 0 : idleTicks + 1;
        boolean dragged = boss.position().distanceToSqr(home) > (rad * 1.5) * (rad * 1.5);
        if (idleTicks >= r.graceTicks() || dragged) resetFight(d, level);
    }

    /** The fight is lost: back to a clean start. Public so commands and tests can trigger it. */
    public void resetFight(BossDefinition d, ServerLevel level) {
        ResetDef r = d.reset();
        boss.clearScaling();
        scaledPlayers = 0;
        if (r.heal()) boss.setHealth(boss.getMaxHealth());
        boss.setPhase(0);
        boss.applyBar(d.bar().color());
        cutAbility();
        boss.animator().stop();
        boss.climb().releaseAll();
        boss.flight().reset();
        invulnerableTicks = 0;
        dashTicks = 0;
        slamPending = false;
        shieldTicks = 0;
        engaged = false;
        idleTicks = 0;
        abilityDelay = 60;
        last = null;
        uses.clear();
        boss.setTarget(null);
        boss.resetParts();
        boss.clearParticipants();
        Vec3 home = Vec3.atBottomCenterOf(boss.home());
        boss.teleportTo(home.x, home.y, home.z);
        boss.setDeltaMovement(Vec3.ZERO);
        runCommands(boss, d.onReset());   // D77: after the boss is home (braziers out, boosts removed)
        AABB area = new AABB(home, home).inflate(r.radius() * 1.5, 32, r.radius() * 1.5);
        for (Mob m : level.getEntitiesOfClass(Mob.class, area, e -> Allies.isMinionOf(boss, e))) m.discard();
        NeoForge.EVENT_BUS.post(new BossFightEvent.Wiped(boss));
    }
}
