package com.kaleidoscopedoll.data.custom;

import com.google.gson.JsonParseException;
import net.minecraft.util.GsonHelper;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class TransferableDollPack {
    private TransferableDollPack() {
    }

    public static void validate(ZipFile zip) throws IOException {
        validate(zip.entries(), zip::getInputStream);
    }

    public static void validate(byte[] bytes) throws IOException {
        var staging = Files.createTempFile("kaleidoscope-doll-", ".zip");
        try {
            Files.write(staging, bytes);
            try (var zip = new ZipFile(staging.toFile())) {
                validate(zip);
            }
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    public static <E extends ZipEntry> void validate(Enumeration<? extends E> entries, EntryInput<E> input) throws IOException {
        long remaining = DollPack.MAX_EXPANDED_BYTES;
        long remainingPixels = DollPack.MAX_TEXTURE_PIXELS;
        byte[] buffer = new byte[8192];
        Set<String> seen = new HashSet<>();
        boolean hasModels = false;
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            String name = entry.getName();
            if (!seen.add(name) || !name.startsWith(CustomDollConfigPacks.ASSET_ROOT)
                    || !DollPack.isClientFile(name.substring(CustomDollConfigPacks.ASSET_ROOT.length()))) {
                throw new IOException("Invalid ZIP entry: " + name);
            }
            if (seen.size() > DollPack.MAX_ENTRIES) {
                throw new IOException("Too many ZIP entries");
            }
            long size = entry.getSize();
            if (size < 0 || size > remaining) {
                throw new IOException("Doll ZIP exceeds its uncompressed size limit");
            }
            remaining -= size;
            if (!name.endsWith(".png") && size > DollPack.MAX_JSON_BYTES) {
                throw new IOException("Oversized doll JSON: " + name);
            }
            if (entry.getMethod() != ZipEntry.STORED && entry.getMethod() != ZipEntry.DEFLATED) {
                throw new IOException("Unsupported compression for doll ZIP entry: " + name);
            }
            remainingPixels -= checkEntry(input.open(entry), entry, buffer);
            if (remainingPixels < 0) {
                throw new IOException("Doll ZIP exceeds its texture pixel limit");
            }
            if (name.startsWith(CustomDollConfigPacks.ASSET_ROOT + "models/")) {
                String modelId = CustomDollConfigPacks.modelId(name.substring(name.lastIndexOf('/') + 1));
                try (var reader = new InputStreamReader(input.open(entry), StandardCharsets.UTF_8)) {
                    DollPack.validateModel(GsonHelper.parse(reader), modelId);
                } catch (JsonParseException e) {
                    throw new IOException("Invalid doll model: " + name, e);
                }
                hasModels = true;
            }
        }

        if (!hasModels) {
            throw new IOException("No Bedrock doll models found");
        }
    }

    static long checkEntry(InputStream stream, ZipEntry entry, byte[] buffer) throws IOException {
        try (stream) {
            long pixels = 0;
            long expanded = 0;
            if (entry.getName().endsWith(".png")) {
                expanded = stream.readNBytes(buffer, 0, 24);
                var header = ByteBuffer.wrap(buffer, 0, 24);
                if (expanded != 24 || header.getLong() != 0x89504e470d0a1a0aL
                        || header.getInt() != 13 || header.getInt() != 0x49484452) {
                    throw new IOException("Invalid PNG header: " + entry.getName());
                }
                int width = header.getInt();
                int height = header.getInt();
                if (width < 1 || height < 1 || width > 4096 || height > 4096) {
                    throw new IOException("Unsupported doll texture size: " + entry.getName());
                }
                pixels = (long) width * height;
            }
            int count;
            while ((count = stream.read(buffer)) != -1) {
                expanded += count;
                if (expanded > entry.getSize()) {
                    throw new IOException("Doll ZIP entry exceeds its declared size: " + entry.getName());
                }
            }
            if (expanded != entry.getSize()) {
                throw new IOException("Incorrect doll ZIP entry size: " + entry.getName());
            }
            return pixels;
        }
    }

    @FunctionalInterface
    public interface EntryInput<E extends ZipEntry> {
        InputStream open(E entry) throws IOException;
    }
}
