package com.kaleidoscopedoll.data.custom;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.util.GsonHelper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Set;

public final class DollPackState {
    private static final String DISABLED = "disabled";
    private static final Path FILE = CustomDollConfigPacks.ROOT.resolveSibling("custom-doll-pack-state.json");

    private DollPackState() {
    }

    public static Set<String> readDisabled() throws IOException {
        try (var reader = Files.newBufferedReader(FILE)) {
            JsonObject json = GsonHelper.parse(reader);
            if (json == null) throw new IOException("Missing doll pack state object in " + FILE);
            var disabled = GsonHelper.getAsJsonArray(json, DISABLED);
            Set<String> result = new HashSet<>();
            for (var id : disabled) {
                if (!id.isJsonPrimitive() || !id.getAsJsonPrimitive().isString() || id.getAsString().isEmpty()) {
                    throw new IOException("Invalid doll pack ID in " + FILE);
                }
                result.add(id.getAsString());
            }
            return result;
        } catch (NoSuchFileException e) {
            return Set.of();
        } catch (JsonParseException e) {
            throw new IOException("Invalid doll pack state in " + FILE, e);
        }
    }

    static void saveDisabled(Set<String> disabled) throws IOException {
        var ids = new JsonArray();
        disabled.stream().sorted().forEach(ids::add);
        var json = new JsonObject();
        json.add(DISABLED, ids);
        var temporary = Files.createTempFile(FILE.getParent(), "doll-pack-state-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(json, writer);
            }
            try {
                Files.move(temporary, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
