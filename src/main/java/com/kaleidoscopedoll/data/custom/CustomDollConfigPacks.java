package com.kaleidoscopedoll.data.custom;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

public final class CustomDollConfigPacks {
    public static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve(KaleidoscopeDoll.MOD_ID).resolve("custom");
    public static final String RESOURCE_ROOT = "custom_dolls/";
    public static final String ASSET_ROOT = "assets/" + KaleidoscopeDoll.MOD_ID + "/" + RESOURCE_ROOT;

    private CustomDollConfigPacks() {
    }

    static String modelId(String fileName) {
        return fileName.matches("geometry\\.[a-z0-9_.-]+\\.json")
                ? fileName.substring(0, fileName.length() - ".json".length()) : null;
    }
}
