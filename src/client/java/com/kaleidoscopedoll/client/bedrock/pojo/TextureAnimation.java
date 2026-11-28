package com.kaleidoscopedoll.client.bedrock.pojo;

import java.util.List;

public record TextureAnimation(int width, int height, List<Track> tracks) {
    public record Track(int x, int y, int width, int height, List<Frame> frames) {
    }

    public record Frame(int x, int y, int time) {
    }
}
