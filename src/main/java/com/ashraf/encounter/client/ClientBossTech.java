package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossNet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.loading.object.BakedAnimations;

/**
 * Client side of the 0.4 boss tech: which GeckoLib clips a boss model has (so a missing clip is skipped), the server's pose messages,
 * the climbing input (use in the air next to a grip sends a grab intent), the grip glints and the stamina bar.
 */
public final class ClientBossTech {
    private ClientBossTech() {}

    /** The last stamina message: 0 to 1, and 0 none / 1 holding / 2 shaking / 3 resting. */
    private static volatile float stamina = 1F;
    private static volatile int hudState;

    public static float stamina() { return stamina; }
    public static int hudState() { return hudState; }

    static void setup() {
        BossEntity.clientClipTicks = ClientBossTech::clipTicks;
        BossNet.clientSink = ClientBossTech::receive;
        NeoForge.EVENT_BUS.addListener(ClientBossTech::onUse);
        NeoForge.EVENT_BUS.addListener(ClientBossTech::onTick);
    }

    static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.EXPERIENCE_BAR, Encounter.id("climb_stamina"), ClientBossTech::drawStamina);
    }

    static void reloadListeners(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) rm -> GLOWMASKS.clear());
    }

    /** Ticks of a clip in the boss's GeckoLib animation file, or -1 if it has none. */
    private static double clipTicks(BossEntity b, String name) {
        if (name == null || name.isEmpty()) return -1;
        ResourceLocation id = ResourceLocation.tryParse(b.modelId());
        if (id == null) return -1;
        BakedAnimations anims = GeckoLibCache.getBakedAnimations().get(id.withPath("animations/entity/" + id.getPath() + ".animation.json"));
        var a = anims == null ? null : anims.getAnimation(name);
        return a == null ? -1 : Math.max(0, a.length());
    }

    private static final Map<ResourceLocation, Boolean> GLOWMASKS = new HashMap<>();

    /** Whether {@code <texture>_glowmask.png} exists (cached until the next resource reload). Without one, nothing glows and nothing is logged. */
    static boolean hasGlowmask(ResourceLocation texture) {
        return GLOWMASKS.computeIfAbsent(texture, t -> {
            String path = t.getPath();
            String glow = path.endsWith(".png") ? path.substring(0, path.length() - 4) + "_glowmask.png" : path + "_glowmask";
            return Minecraft.getInstance().getResourceManager().getResource(t.withPath(glow)).isPresent();
        });
    }

    private static void receive(net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (p instanceof BossNet.Pose pose) {
            if (mc.level == null) return;
            Entity e = mc.level.getEntity(pose.entityId());
            if (e instanceof BossEntity b) b.acceptPose(pose.parts(), pose.grips(), pose.owners(), pose.hang());
        } else if (p instanceof BossNet.ClimbHud h) {
            stamina = h.stamina();
            hudState = h.state();
        }
    }

    /** Use pressed in the air near a grip: ask the server to grab it (D44). The use is cancelled so it does not also place or use an item. */
    private static void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        if (!e.isUseItem() || p == null || p.onGround() || p.isPassenger() || p.isSpectator()) return;
        if (nearestGrip(p.position().add(0, 1.5, 0), 3.0) == null) return;
        PacketDistributor.sendToServer(BossNet.Grab.INSTANCE);
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    /** The nearest grip of any boss within {@code reach} of {@code at}, or null. */
    static Vec3 nearestGrip(Vec3 at, double reach) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        Vec3 best = null;
        double bestD = reach * reach;
        for (BossEntity b : mc.level.getEntitiesOfClass(BossEntity.class, new AABB(at, at).inflate(24))) {
            for (int i = 0; i < b.climb().gripCount(); i++) {
                Vec3 g = b.climb().gripWorld(i);
                if (g != null && g.distanceToSqr(at) <= bestD) {
                    bestD = g.distanceToSqr(at);
                    best = g;
                }
            }
        }
        return best;
    }

    /** The grips glint (end rod sparks) when the player is near, so they read as handholds. */
    private static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.level.getGameTime() % 6 != 0) return;
        for (BossEntity b : mc.level.getEntitiesOfClass(BossEntity.class, mc.player.getBoundingBox().inflate(32))) {
            if (!b.isAlive()) continue;
            for (int i = 0; i < b.climb().gripCount(); i++) {
                if (b.climb().taken(i)) continue;
                Vec3 g = b.climb().gripWorld(i);
                if (g != null) mc.level.addParticle(ParticleTypes.END_ROD, g.x, g.y, g.z, 0, 0.01, 0);
            }
        }
    }

    private static void drawStamina(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (hudState == 0 || mc.player == null || mc.options.hideGui) return;
        int w = 82, h = 5;
        // under the crosshair: clear of the hearts, the action bar ("Press Shift to Dismount", "Thrown off!") and titles
        int x = g.guiWidth() / 2 - w / 2, y = g.guiHeight() / 2 + 14;
        float f = Math.max(0, Math.min(1, stamina));
        boolean flash = hudState == 2 && (mc.level != null && mc.level.getGameTime() / 3 % 2 == 0);
        int color = flash ? 0xFFFF8C1A : f > 0.5F ? 0xFF6FD36F : f > 0.25F ? 0xFFE6C84A : 0xFFE0483A;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xC0000000);
        g.fill(x, y, x + Math.round(w * f), y + h, color);
        String label = hudState == 3 ? "Grip (resting)" : hudState == 2 ? "Hold on! (jump to brace)" : "Grip";
        g.drawString(mc.font, Component.literal(label), g.guiWidth() / 2 - mc.font.width(label) / 2, y + h + 3, 0xFFFFFFFF, true);
    }
}
