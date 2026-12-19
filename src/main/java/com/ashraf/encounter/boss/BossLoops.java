package com.ashraf.encounter.boss;

/**
 * A boss's base loops (moved out of {@link BossEntity} to keep it under the size rule, C164): which idle, walk and hit clips play
 * now (the phase's own, D77, or the boss's) and the synced base string every client reads, {@code idle|walk|walkSpeed|run|runSpeed|flyAbove}
 * (D77, D80, D94). The string follows the phase and the flight: in the air (a flyer flying) the first two are its hover and fly loops,
 * there is no run, and {@code flyAbove} is the speed above which fly plays; on the ground {@code flyAbove} is empty. Server side.
 */
final class BossLoops {
    private final BossEntity boss;

    BossLoops(BossEntity boss) { this.boss = boss; }

    private PhaseAnimations phase() {
        BossDefinition d = boss.definition();
        return d == null || d.phases().isEmpty() ? PhaseAnimations.NONE : d.phases().get(Math.min(boss.phaseIndex(), d.phases().size() - 1)).animations();
    }

    String idle() { return PhaseAnimations.or(phase().idle(), boss.definition().animations().idle()); }
    String walk() { return PhaseAnimations.or(phase().walk(), boss.definition().animations().walk()); }
    String hit() { return PhaseAnimations.or(phase().hit(), boss.definition().animations().hit()); }

    /** Server: writes the synced base string for the current phase and flight (a definition, a phase change, a take-off or landing). */
    void refresh() {
        BossDefinition d = boss.definition();
        if (d == null || boss.level().isClientSide) return;
        AnimationsDef a = d.animations();
        BossFlight flight = boss.flight();
        if (flight != null && flight.flying()) boss.setAnimBase(a.hover() + "|" + a.fly() + "|0||0|" + BossAnimator.AIR_MOVING);
        else boss.setAnimBase(idle() + "|" + walk() + "|" + a.walkSpeed() + "|" + a.run() + "|" + a.runSpeed() + "|");
    }
}
