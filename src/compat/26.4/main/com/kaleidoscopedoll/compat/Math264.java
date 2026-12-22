package com.kaleidoscopedoll.compat;

/** Minecraft 26.4 removed {@code Mth.clamp}; keep the shared sources readable with these overloads. */
public final class Math264 {
    private Math264() {
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
