package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.arena.Arenas;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * DEV ONLY: the two-player Hollow King fight of {@link DevMpPair} (0.5). The host places the throne hall ({@link Arenas}); both players
 * walk in and the King scales for two; then (his own abilities calmed) Dev2 climbs his back to the crown with its own keys, one forward
 * hop per {@code [rig] up}, and strikes the crown; Dev hits his torso from the ground meanwhile; the crown refuses a hit from the
 * ground; Dev2 lets go. Results: {@code [MP] RESULT} lines in the host's log.
 */
final class DevMpKing {
    private DevMpKing() {}

    private static final ResourceLocation KING = Encounter.id("hollow_king");
    private static final int CROWN_SLOT = 1;   // the guest's client has no registry (no server in its JVM): the crown is the second part in hollow_king.json
    private static final int TORSO_SLOT = 2;
    /** Hits on the King seen by the host's server: attacker name and amount (after the part multiplier). */
    private static final List<String> HITS = new CopyOnWriteArrayList<>();
    private static volatile BossSpawners.Spawner spawner;
    private static volatile int kingId = -1;

    static void register() {
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            if (e.getEntity() instanceof BossEntity && e.getSource().getEntity() instanceof ServerPlayer p) {
                HITS.add(p.getName().getString() + " " + e.getAmount());
                Encounter.LOG.info("[MP] {} hits the King for {}", p.getName().getString(), e.getAmount());
            }
        });
    }

    static int fight(Minecraft mc, MinecraftServer server, int t) {
        int g = DevMpPair.groundY;
        DevMpPair.at(t, () -> DevMpPair.both(server, (a, b) -> {
            ServerLevel level = a.serverLevel();
            Arenas.Placed placed = Arenas.place(level, Encounter.id("throne_hall"), new BlockPos(-15, g - 1, 30), Rotation.NONE);
            spawner = placed.bosses().isEmpty() ? null : placed.bosses().get(0);
            Entity k = spawner == null || spawner.liveBoss == null ? null : level.getEntity(spawner.liveBoss);
            kingId = k == null ? -1 : k.getId();
            a.teleportTo(level, -1.5, g, 52.5, 180f, 0f);   // inside the door: both in his sight
            b.teleportTo(level, 2.5, g, 52.5, 180f, 0f);
            b.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));   // 7 a hit, 17.5 on the crown
            b.getInventory().selected = 0;
            b.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
            Encounter.LOG.info("[MP] throne hall at {}, King {}", placed.box(), kingId);
        }));
        DevMpPair.at(t + 40, () -> king(server, (boss, a, b) -> {
            DevMpPair.result("the King engages two real players and scales for both", boss.fight().engaged() && boss.fight().scaledPlayers() == 2
                    && boss.getMaxHealth() > 1200, "players " + boss.fight().scaledPlayers() + ", max health " + boss.getMaxHealth());
            // from here the lab decides: his own abilities calmed (one already warning still lands, so he is placed after it)
            boss.setDefinition(KING, DevBossTechLab.calm(BossRegistry.get(KING).orElseThrow()));
            boss.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        }));
        DevMpPair.at(t + 80, () -> king(server, (boss, a, b) -> {   // standing still in the nave, facing Dev
            boss.teleportTo(0.5, g, 44.5);
            boss.setDeltaMovement(Vec3.ZERO);
            boss.setYRot(0);
            boss.setYBodyRot(0);
            boss.setYHeadRot(0);
            a.teleportTo(a.serverLevel(), 0.5, g, 47.3, 180f, 0f);
        }));
        DevMpPair.at(t + 85, () -> king(server, (boss, a, b) -> {   // Dev2 under the lowest back grip
            Vec3 grip = boss.climb().gripWorld(0);
            if (grip == null) return;
            Vec3 out = new Vec3(grip.x - boss.getX(), 0, grip.z - boss.getZ()).normalize();
            Vec3 at = new Vec3(grip.x, g, grip.z).add(out.scale(0.7));
            b.teleportTo(b.serverLevel(), at.x, at.y, at.z, (float) Math.toDegrees(Math.atan2(out.x, -out.z)), -20f);
            Encounter.LOG.info("[MP] King at {}, Dev at {}, Dev2 under the back grip at {}", boss.position(), a.position(), b.position());
        }));
        DevMpPair.at(t + 95, () -> DevMpPair.both(server, (a, b) -> b.sendSystemMessage(Component.literal("[rig] climb"))));
        int h = t + 115;
        for (int i = 0; i < 6; i++) {   // one hop per message while Dev2 is not yet on the crown (the host's server decides)
            DevMpPair.at(h + 16 * i, () -> king(server, (boss, a, b) -> {
                if (!grip(boss, b).equals("crown") && b.getVehicle() == boss) b.sendSystemMessage(Component.literal("[rig] up"));
            }));
        }
        int c = h + 16 * 6;
        DevMpPair.at(c, () -> king(server, (boss, a, b) -> {
            Encounter.LOG.info("[MP] King at {}, Dev at {}, Dev2 at {} riding {}", boss.position(), a.position(), b.position(), b.getVehicle() == boss);
            DevMpPair.result("Dev2 climbs the King's back to the crown with its own keys", grip(boss, b).equals("crown"), "grip " + grip(boss, b));
            HITS.clear();
            b.sendSystemMessage(Component.literal("[rig] hit crown"));
        }));
        DevMpPair.at(c + 3, () -> aim(mc, TORSO_SLOT));
        DevMpPair.at(c + 4, () -> DevMpPair.attackCrosshair(mc));
        DevMpPair.at(c + 8, () -> DevMpPair.shot(mc, "host_king_crown"));
        DevMpPair.at(c + 20, () -> king(server, (boss, a, b) -> {
            DevMpPair.result("Dev2's hit on the crown lands at 2.5 times", HITS.stream().anyMatch(s -> s.startsWith("Dev2 ") && Float.parseFloat(s.substring(5)) >= 2.4F * 7 - 0.01F),
                    "hits " + HITS);
            DevMpPair.result("Dev's hit from the ground lands while Dev2 is on the crown, and the King targets Dev",
                    HITS.stream().anyMatch(s -> s.startsWith("Dev ")) && boss.getTarget() == a && b.getVehicle() == boss,
                    "hits " + HITS + ", target " + (boss.getTarget() == null ? "none" : boss.getTarget().getName().getString()));
            BossPart crown = (BossPart) boss.getParts()[CROWN_SLOT];
            boss.invulnerableTime = 0;
            float before = boss.getHealth();
            boolean took = crown.hurt(a.damageSources().playerAttack(a), 7F);
            DevMpPair.result("the crown refuses a hit from a player on the ground", !took && boss.getHealth() == before, "took " + took);
            b.sendSystemMessage(Component.literal("[rig] let go"));
        }));
        DevMpPair.at(c + 45, () -> king(server, (boss, a, b) -> {
            DevMpPair.result("Dev2 lets go of the King", b.getVehicle() == null, "vehicle " + b.getVehicle());
            if (spawner != null) BossSpawners.get(server).remove(spawner);
            boss.discard();
        }));
        return c + 55;
    }

    // ---- guest side ----

    /** One forward hop up the body (D44): forward held for four ticks. */
    static void guestHop(Minecraft mc) {
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        DevMpPair.at(DevMpPair.clock + 1, () -> mc.options.keyUp.setDown(true));
        DevMpPair.at(DevMpPair.clock + 5, () -> mc.options.keyUp.setDown(false));
    }

    /** From the crown grip: look at the crown and attack it, as a player would. */
    static void guestHitCrown(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        DevMpPair.at(DevMpPair.clock + 2, () -> {
            aim(mc, CROWN_SLOT);
            mc.gameRenderer.pick(1.0F);
            Entity picked = mc.crosshairPickEntity;
            Encounter.LOG.info("[MP] guest crosshair on {}", picked instanceof BossPart bp ? "part " + bp.slot : String.valueOf(picked));
            if (picked != null) {
                mc.gameMode.attack(mc.player, picked);
                mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
            DevMpPair.shot(mc, "guest_king_crown");
        });
        DevMpPair.at(DevMpPair.clock + 8, () -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
    }

    private static void aim(Minecraft mc, int slot) {
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof BossEntity b && b.getParts()[slot] instanceof BossPart part && part.isActive()) {
                DevMpPair.look(mc, part.getBoundingBox().getCenter());
                mc.gameRenderer.pick(1.0F);
                return;
            }
        }
    }

    private static String grip(BossEntity boss, ServerPlayer p) {
        int i = boss.climb().gripOf(p);
        return i < 0 ? "none" : boss.definition().climb().points().get(i).id();
    }

    private interface KingCheck { void run(BossEntity king, ServerPlayer host, ServerPlayer guest); }

    private static void king(MinecraftServer server, KingCheck check) {
        DevMpPair.both(server, (a, b) -> {
            if (a.serverLevel().getEntity(kingId) instanceof BossEntity boss) check.run(boss, a, b);
            else DevMpPair.result("the King is there", false, "id " + kingId);
        });
    }
}
