package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.client.bedrock.pojo.TextureAnimation;
import com.kaleidoscopedoll.client.bedrock.pojo.TextureAnimation.Track;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.io.IOException;

final class AnimatedDollTexture implements AutoCloseable {
    private final NativeImage sprites;
    private final TextureAnimation animation;
    private final int[] frame;
    private final int[] elapsed;

    AnimatedDollTexture(NativeImage sprites, TextureAnimation animation) throws IOException {
        if (!fits(0, 0, animation.width(), animation.height(), sprites.getWidth(), sprites.getHeight())
                || animation.tracks() == null || animation.tracks().isEmpty() || animation.tracks().size() > 64) {
            throw new IOException("Invalid doll animation layout");
        }
        int remainingFrames = 4096;
        for (var track : animation.tracks()) {
            if (track == null || !fits(track.x(), track.y(), track.width(), track.height(), animation.width(), animation.height())
                    || track.frames() == null || track.frames().isEmpty() || track.frames().size() > remainingFrames) {
                throw new IOException("Invalid doll animation track");
            }
            remainingFrames -= track.frames().size();
            for (var frame : track.frames()) {
                if (frame == null || frame.time() < 1
                        || !fits(frame.x(), frame.y(), track.width(), track.height(), sprites.getWidth(), sprites.getHeight())) {
                    throw new IOException("Invalid doll animation frame");
                }
            }
        }
        this.sprites = sprites;
        this.animation = animation;
        frame = new int[animation.tracks().size()];
        elapsed = new int[frame.length];
    }

    NativeImage firstImage() {
        var image = new NativeImage(animation.width(), animation.height(), false);
        sprites.copyRect(image, 0, 0, 0, 0, animation.width(), animation.height(), false, false);
        for (var track : animation.tracks()) copyFrame(image, track, 0);
        return image;
    }

    void tick(DynamicTexture texture) {
        var image = texture.getPixels();
        if (image == null) return;
        boolean updated = false;
        for (int i = 0; i < frame.length; i++) {
            var track = animation.tracks().get(i);
            if (track.frames().size() == 1 || ++elapsed[i] < track.frames().get(frame[i]).time()) continue;
            elapsed[i] = 0;
            frame[i] = (frame[i] + 1) % track.frames().size();
            copyFrame(image, track, frame[i]);
            updated = true;
        }
        if (updated) texture.upload();
    }

    private void copyFrame(NativeImage image, Track track, int index) {
        var frame = track.frames().get(index);
        sprites.copyRect(image, frame.x(), frame.y(), track.x(), track.y(), track.width(), track.height(), false, false);
    }

    private static boolean fits(int x, int y, int width, int height, int maxWidth, int maxHeight) {
        return width > 0 && height > 0 && x >= 0 && y >= 0 && x <= maxWidth - width && y <= maxHeight - height;
    }

    @Override
    public void close() {
        sprites.close();
    }
}
