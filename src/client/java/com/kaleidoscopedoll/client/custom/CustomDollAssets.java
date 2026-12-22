package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.client.bedrock.BedrockModel;
import com.kaleidoscopedoll.client.bedrock.BedrockModelUtil;
import com.kaleidoscopedoll.utils.Md5Utils;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

final class CustomDollAssets {
    private static final TypeToken<Map<String, String>> LANGUAGE_TYPE = new TypeToken<>() {
    };

    final Map<String, BedrockModel> models = new HashMap<>();
    final Map<String, Map<String, String>> languages = new HashMap<>();
    final Map<String, Identifier> textures = new HashMap<>();
    private final Map<String, PreparedTexture> pending = new HashMap<>();
    private final Map<String, AnimatedTexture> animatedTextures = new HashMap<>();

    void read(Kind kind, String name, InputStream stream) throws IOException {
        switch (kind) {
            case MODEL -> {
                BedrockModel model = new BedrockModel(stream);
                if (!name.equals(model.getIdentifier())) {
                    throw new JsonParseException("Model identifier does not match " + name);
                }
                models.put(model.getIdentifier(), model);
            }
            case LANGUAGE -> {
                var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
                Map<String, String> translations = BedrockModelUtil.GSON.fromJson(reader, LANGUAGE_TYPE);
                if (translations == null) {
                    throw new JsonParseException("Missing translation object");
                }
                translations.values().removeIf(value -> value == null);
                languages.computeIfAbsent(name, key -> new HashMap<>()).putAll(translations);
            }
            case TEXTURE -> {
                Identifier id = Identifier.fromNamespaceAndPath(KaleidoscopeDoll.MOD_ID, "custom/" + Md5Utils.md5Hex(name));
                NativeImage image = NativeImage.read(stream);
                AnimatedDollTexture animation = null;
                var model = models.get(name);
                if (model != null && model.getTextureAnimation() != null) {
                    try {
                        animation = new AnimatedDollTexture(image, model.getTextureAnimation());
                        image = animation.firstImage();
                    } catch (IOException | RuntimeException e) {
                        image.close();
                        throw e;
                    }
                }
                var previous = pending.put(name, new PreparedTexture(id, image, animation));
                if (previous != null) previous.close();
            }
        }
    }

    // Only the client thread can create and register GPU textures.
    void uploadTextures() {
        pending.forEach((name, prepared) -> {
            var image = prepared.image();
            var id = prepared.id();
            DynamicTexture texture = null;
            try {
                texture = new DynamicTexture(() -> "custom_doll_" + name, image);
                Minecraft.getInstance().getTextureManager().register(id, texture);
            } catch (RuntimeException e) {
                if (texture != null) texture.close();
                else image.close();
                if (prepared.animation() != null) prepared.animation().close();
                KaleidoscopeDoll.LOGGER.error("Failed to upload doll texture {}", name, e);
                return;
            }
            textures.put(name, id);
            if (prepared.animation() != null) animatedTextures.put(name, new AnimatedTexture(prepared.animation(), texture));
        });
        pending.clear();
    }

    void discardPending() {
        pending.values().forEach(PreparedTexture::close);
        pending.clear();
    }

    private record PreparedTexture(Identifier id, NativeImage image, AnimatedDollTexture animation) {
        void close() {
            image.close();
            if (animation != null) animation.close();
        }
    }

    void tickTextures() {
        animatedTextures.values().forEach(entry -> entry.animation().tick(entry.texture()));
    }

    void closeAnimations() {
        animatedTextures.values().forEach(entry -> entry.animation().close());
        animatedTextures.clear();
    }

    private record AnimatedTexture(AnimatedDollTexture animation, DynamicTexture texture) {
    }

    enum Kind {
        MODEL("models", ".json"),
        LANGUAGE("lang", ".json"),
        TEXTURE("textures", ".png");

        final String directory;
        final String extension;

        Kind(String directory, String extension) {
            this.directory = directory;
            this.extension = extension;
        }

        String assetName(String path) {
            return path.substring(path.lastIndexOf('/') + 1, path.length() - extension.length());
        }
    }
}
