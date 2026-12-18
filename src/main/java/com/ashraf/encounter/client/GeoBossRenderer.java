package com.ashraf.encounter.client;

import com.ashraf.encounter.boss.BossEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Boss drawn from GeckoLib files. For {@code "model": {"type": "geckolib", "id": "encounter:sample_geo"}} the files are
 * {@code assets/encounter/geo/entity/sample_geo.geo.json}, {@code textures/entity/sample_geo.png} and
 * {@code animations/entity/sample_geo.animation.json} (animations {@code idle} and {@code walk}).
 */
public class GeoBossRenderer extends GeoEntityRenderer<BossEntity> {
    public GeoBossRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new BossGeoModel());
        this.shadowRadius = 0.6F;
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
    }
}
