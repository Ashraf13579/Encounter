package com.ashraf.encounter.client;

import com.ashraf.encounter.boss.BossEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Boss drawn from GeckoLib files. For {@code "model": {"type": "geckolib", "id": "encounter:sample_geo"}} the files are
 * {@code assets/encounter/geo/entity/sample_geo.geo.json}, {@code textures/entity/sample_geo.png} and
 * {@code animations/entity/sample_geo.animation.json}. 0.4 (D46): {@code textures/entity/<id>_glowmask.png}, when present, is drawn
 * full-bright on top (GeckoLib's glow layer), so eyes and weak points light up at night; a boss whose death clip plays does not also
 * tip over sideways or stay red-tinted the way vanilla mobs die.
 */
public class GeoBossRenderer extends GeoEntityRenderer<BossEntity> {
    public GeoBossRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new BossGeoModel());
        this.shadowRadius = 0.6F;
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            public void render(PoseStack pose, BossEntity boss, BakedGeoModel model, RenderType type, MultiBufferSource buffers, VertexConsumer buffer,
                               float partialTick, int light, int overlay) {
                if (ClientBossTech.hasGlowmask(getTextureResource(boss))) super.render(pose, boss, model, type, buffers, buffer, partialTick, light, overlay);
            }
        });
    }

    /** The death clip is playing (the server's action is a held clip this model has): no vanilla tip-over. */
    private static boolean deathClip(BossEntity b) {
        var a = b.action();
        return b.deathTime > 0 && !a.none() && a.hold() && BossEntity.clientClipTicks.applyAsDouble(b, a.clip()) >= 0;
    }

    @Override
    protected float getDeathMaxRotation(BossEntity boss) {
        return deathClip(boss) ? 0F : super.getDeathMaxRotation(boss);
    }

    @Override
    public int getPackedOverlay(BossEntity boss, float u, float partialTick) {
        if (deathClip(boss)) return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(false));
        return super.getPackedOverlay(boss, u, partialTick);
    }

    private static final class BossGeoModel extends GeoModel<BossEntity> {
        private static ResourceLocation of(BossEntity b, String folder, String ext) {
            ResourceLocation id = ResourceLocation.tryParse(b.modelId());
            if (id == null) id = ResourceLocation.fromNamespaceAndPath("encounter", "missing");
            return id.withPath(folder + "/entity/" + id.getPath() + ext);
        }

        @Override public ResourceLocation getModelResource(BossEntity b) { return of(b, "geo", ".geo.json"); }
        @Override public ResourceLocation getTextureResource(BossEntity b) { return of(b, "textures", ".png"); }
        @Override public ResourceLocation getAnimationResource(BossEntity b) { return of(b, "animations", ".animation.json"); }

        /** Bones ever hidden per model: the baked model is shared by every boss using it, so each render sets them all again. */
        private final java.util.Map<ResourceLocation, java.util.Set<String>> hideable = new java.util.HashMap<>();

        /** D77: bones of broken parts ({@code hide_bone}) are hidden for this boss and shown for another boss with the same model. */
        @Override
        public void setCustomAnimations(BossEntity b, long instanceId, software.bernie.geckolib.animation.AnimationState<BossEntity> state) {
            super.setCustomAnimations(b, instanceId, state);
            String hidden = b.hiddenBones();
            var known = hideable.computeIfAbsent(getModelResource(b), k -> new java.util.HashSet<>());
            if (!hidden.isEmpty()) known.addAll(java.util.Arrays.asList(hidden.split(",")));
            if (known.isEmpty()) return;
            java.util.List<String> now = hidden.isEmpty() ? java.util.List.of() : java.util.Arrays.asList(hidden.split(","));
            for (String name : known) {
                var bone = getAnimationProcessor().getBone(name);   // null when this model has no such bone
                if (bone != null) bone.setHidden(now.contains(name));
            }
        }
    }
}
