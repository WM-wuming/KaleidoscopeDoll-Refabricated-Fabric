package com.kaleidoscopedoll.client.custom;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Keep the frame image alive across texture manager reloads. */
final class DynamicTexture implements TextureHandle, AutoCloseable {
    private final NativeImage image;
    private final TextureResources resources;

    DynamicTexture(Supplier<String> name, NativeImage image) {
        this.image = image;
        this.resources = TextureResources.from2dImage(name, image);
    }

    NativeImage getPixels() {
        return image;
    }

    void upload() {
        image.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), resources.texture());
    }

    @Override
    public GpuTextureView textureView() {
        return resources.textureView();
    }

    @Override
    public GpuSampler sampler() {
        return resources.sampler();
    }

    @Override
    public void close() {
        resources.close();
        image.close();
    }

    // ExternalTextureProvider borrows its handle. Each loaded asset set owns its own handles,
    // even when a replacement pack has already registered the same identifiers.
    static final class Registry implements AutoCloseable {
        private final Map<Identifier, DynamicTexture> owned = new HashMap<>();

        void register(Identifier id, DynamicTexture texture) {
            Minecraft.getInstance().getTextureManager().registerProvider(id,
                    new ExternalTextureProvider(texture, texture.resources::dumpContents));
            var previous = owned.put(id, texture);
            if (previous != null) previous.close();
        }

        @Override
        public void close() {
            owned.values().forEach(DynamicTexture::close);
            owned.clear();
        }
    }
}
