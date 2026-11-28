package com.kaleidoscopedoll.client.bedrock.pojo;

import com.google.gson.annotations.SerializedName;

import org.jetbrains.annotations.Nullable;

public class BedrockModelPOJO {
    @SerializedName("format_version")
    private String formatVersion;

    @SerializedName("minecraft:geometry")
    @Nullable
    private GeometryModel[] geometryModels;

    @SerializedName("kaleidoscope_doll:texture_animation")
    @Nullable
    private TextureAnimation textureAnimation;

    public @Nullable TextureAnimation getTextureAnimation() {
        return textureAnimation;
    }

    public String getFormatVersion() {
        return formatVersion;
    }

    @Nullable
    public GeometryModel getFirstGeometryModel() {
        if (geometryModels == null || geometryModels.length == 0) {
            return null;
        }
        return geometryModels[0];
    }
}
