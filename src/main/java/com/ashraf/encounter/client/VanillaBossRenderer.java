package com.ashraf.encounter.client;

import com.ashraf.encounter.boss.BossEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

/** Boss drawn as a scaled humanoid with a vanilla texture. Needs no model files. The size comes from the entity scale attribute. */
public class VanillaBossRenderer extends MobRenderer<BossEntity, HumanoidModel<BossEntity>> {
    public VanillaBossRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HumanoidModel<>(ctx.bakeLayer(ModelLayers.ZOMBIE)), 0.5F);
        addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
    }

    @Override
    public ResourceLocation getTextureLocation(BossEntity boss) {
        ResourceLocation id = ResourceLocation.tryParse(boss.modelId());
        return id != null ? id : ResourceLocation.withDefaultNamespace("textures/entity/zombie/zombie.png");
    }
}
