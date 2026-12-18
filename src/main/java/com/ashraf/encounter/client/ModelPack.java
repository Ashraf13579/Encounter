package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/**
 * The model folder: {@code <game folder>/encounter_models}. It is a resource pack that is always on, so models, textures and
 * animations dropped in (or written by a future in-game editor) work with no pack to build:
 * {@code encounter_models/assets/<namespace>/geo/entity/<id>.geo.json}, {@code textures/entity/<id>.png},
 * {@code animations/entity/<id>.animation.json}. Files override the same files from mods. After a change run
 * {@code /encounter_models reload} (the same as F3+T) and the new look shows on living bosses, no restart.
 */
@EventBusSubscriber(modid = Encounter.MOD_ID, value = Dist.CLIENT)
public final class ModelPack {
    public static final String FOLDER = "encounter_models";

    private ModelPack() {}

    public static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve(FOLDER);
    }

    @SubscribeEvent
    public static void packs(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        Path dir = folder();
        try {
            Files.createDirectories(dir.resolve("assets"));
            Path meta = dir.resolve("pack.mcmeta");
            if (!Files.exists(meta)) {
                Files.writeString(meta, "{\"pack\":{\"pack_format\":34,\"description\":\"Encounter model folder\"}}", StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            Encounter.LOG.warn("Could not prepare the model folder {}: {}", dir, e.toString());
            return;
        }
        PackLocationInfo info = new PackLocationInfo("encounter_models", Component.literal("Encounter models"), PackSource.BUILT_IN, Optional.empty());
        Pack pack = Pack.readMetaAndCreate(info, new PathPackResources.PathResourcesSupplier(dir), PackType.CLIENT_RESOURCES,
                new PackSelectionConfig(true, Pack.Position.TOP, false));
        if (pack != null) event.addRepositorySource(consumer -> consumer.accept(pack));
    }

    /** Re-reads every resource pack, including the model folder. Returns when done. */
    public static java.util.concurrent.CompletableFuture<Void> reload() {
        return Minecraft.getInstance().reloadResourcePacks();
    }

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("encounter_models")
                .then(Commands.literal("reload").executes(c -> {
                    long t0 = System.currentTimeMillis();
                    c.getSource().sendSystemMessage(Component.literal("Reloading models and textures..."));
                    reload().thenRun(() -> Minecraft.getInstance().execute(() -> c.getSource().sendSystemMessage(
                            Component.literal("Reloaded in " + (System.currentTimeMillis() - t0) + " ms."))));
                    return 1;
                }))
                .then(Commands.literal("folder").executes(c -> {
                    c.getSource().sendSystemMessage(Component.literal(folder().toAbsolutePath().toString()));
                    return 1;
                }));
        event.getDispatcher().register(root);
    }
}
