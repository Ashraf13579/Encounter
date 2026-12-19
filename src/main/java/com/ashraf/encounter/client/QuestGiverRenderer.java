package com.ashraf.encounter.client;

import com.ashraf.encounter.npc.QuestGiverEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a quest giver (0.8, D132) as a player (wide or slim arms, any skin) or a villager; a ghost is see-through and pale. One
 * renderer per model, picked per entity.
 */
final class QuestGiverRenderer extends EntityRenderer<QuestGiverEntity> {
    private static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX = ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
    private static final ResourceLocation VILLAGER = ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
    /** ARGB a ghost is drawn with: about 55 % opaque, a pale blue-white. */
    static final int GHOST_TINT = 0x8CC8E0FF;

    private final Body<?> wide, slim, villager;

    QuestGiverRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        wide = new Body<>(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false) {
            @Override public void renderToBuffer(PoseStack p, VertexConsumer v, int light, int overlay, int color) { super.renderToBuffer(p, v, light, overlay, Body.tint(color)); }
        }, STEVE);
        slim = new Body<>(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true) {
            @Override public void renderToBuffer(PoseStack p, VertexConsumer v, int light, int overlay, int color) { super.renderToBuffer(p, v, light, overlay, Body.tint(color)); }
        }, ALEX);
        villager = new Body<>(ctx, new VillagerModel<>(ctx.bakeLayer(ModelLayers.VILLAGER)) {
            @Override public void renderToBuffer(PoseStack p, VertexConsumer v, int light, int overlay, int color) { super.renderToBuffer(p, v, light, overlay, Body.tint(color)); }
        }, VILLAGER);
    }

    private Body<?> body(QuestGiverEntity e) {
        return switch (e.model()) {
            case "slim" -> slim;
            case "villager" -> villager;
            default -> wide;
        };
    }

    @Override
    public void render(QuestGiverEntity e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        Body.ghost = e.ghost();
        try {
            body(e).render(e, yaw, pt, pose, buf, light);
        } finally {
            Body.ghost = false;
        }
    }

    @Override
    public ResourceLocation getTextureLocation(QuestGiverEntity e) { return body(e).getTextureLocation(e); }

    private static final class Body<M extends EntityModel<QuestGiverEntity>> extends LivingEntityRenderer<QuestGiverEntity, M> {
        /** Set around one render call (render thread only). */
        static boolean ghost;
        private final ResourceLocation fallback;

        Body(EntityRendererProvider.Context ctx, M model, ResourceLocation fallback) {
            super(ctx, model, 0.5f);
            this.fallback = fallback;
        }

        static int tint(int color) { return ghost ? GHOST_TINT : color; }

        @Override
        public ResourceLocation getTextureLocation(QuestGiverEntity e) {
            ResourceLocation skin = e.skin().isEmpty() ? null : ResourceLocation.tryParse(e.skin());
            return skin == null ? fallback : skin;
        }

        @Override
        protected RenderType getRenderType(QuestGiverEntity e, boolean bodyVisible, boolean translucent, boolean glowing) {
            if (ghost) return RenderType.entityTranslucentEmissive(getTextureLocation(e));   // see-through and lit by itself, in a dark hall too
            return super.getRenderType(e, bodyVisible, translucent, glowing);
        }

        @Override
        protected void scale(QuestGiverEntity e, PoseStack pose, float pt) {
            pose.scale(0.9375f, 0.9375f, 0.9375f);   // as vanilla draws players
        }
    }
}
