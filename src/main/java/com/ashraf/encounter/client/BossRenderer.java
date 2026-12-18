package com.ashraf.encounter.client;

import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.ModelDef;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/** One renderer for the one boss entity: hands each boss to the vanilla or the GeckoLib renderer by its model type. */
public class BossRenderer extends EntityRenderer<BossEntity> {
    private final VanillaBossRenderer vanilla;
    private final GeoBossRenderer geo;

    public BossRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.vanilla = new VanillaBossRenderer(ctx);
        this.geo = new GeoBossRenderer(ctx);
    }

    private EntityRenderer<BossEntity> pick(BossEntity boss) {
        return ModelDef.GECKOLIB.equals(boss.modelType()) ? geo : vanilla;
    }

    @Override
    public void render(BossEntity boss, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pick(boss).render(boss, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(BossEntity boss) {
        return pick(boss).getTextureLocation(boss);
    }

    @Override
    public boolean shouldRender(BossEntity boss, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z) {
        return pick(boss).shouldRender(boss, frustum, x, y, z);
    }
}
