package com.kaleidoscopedoll.client.resources;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.client.bedrock.BedrockModel;
import com.kaleidoscopedoll.client.custom.CustomDollLoader;
import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class CustomDollReloadListener implements SimpleResourceReloadListener<CustomDollLoader.Reload> {
    public static BedrockModel DFAULT_DOLL_MODEL;
    public static final Identifier DEFAULT_TEXTURE_ID = Identifier.fromNamespaceAndPath(KaleidoscopeDoll.MOD_ID, "textures/block/default_custom_doll.png");

    @Override
    public Identifier getFabricId() {
        return Identifier.fromNamespaceAndPath(KaleidoscopeDoll.MOD_ID, "custom_doll");
    }

    @Override
    public CompletableFuture<CustomDollLoader.Reload> load(ResourceManager manager, Executor executor) {
        return CustomDollLoader.prepareReload(manager, executor);
    }

    @Override
    public CompletableFuture<Void> apply(CustomDollLoader.Reload reload, ResourceManager manager, Executor executor) {
        return CompletableFuture.runAsync(() -> {
            if (DFAULT_DOLL_MODEL == null) readDefaultModel(manager);
            reload.run();
        }, executor);
    }

    private static void readDefaultModel(ResourceManager manager) {
        manager.getResource(Identifier.fromNamespaceAndPath(KaleidoscopeDoll.MOD_ID, "models/bedrock/default_custom_doll.json")).ifPresent(res -> {
            try (InputStream stream = res.open()) {
                DFAULT_DOLL_MODEL = new BedrockModel(stream);
            } catch (Exception e) {
                KaleidoscopeDoll.LOGGER.error("Failed to load default custom doll model", e);
            }
        });
    }
}
