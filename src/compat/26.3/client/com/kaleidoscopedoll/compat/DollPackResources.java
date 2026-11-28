package com.kaleidoscopedoll.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.AbstractPackMetadataResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;

import java.util.Optional;

public abstract class DollPackResources extends AbstractPackMetadataResources implements PackResources {
    protected DollPackResources(String id) {
        super(location(id));
    }

    private static PackLocationInfo location(String id) {
        return new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty());
    }
}
