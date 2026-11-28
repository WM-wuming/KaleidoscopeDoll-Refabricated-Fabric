package com.kaleidoscopedoll.data.custom;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.kaleidoscopedoll.KaleidoscopeDoll;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.util.GsonHelper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

public final class DollPack implements AutoCloseable {
    public static final String MANIFEST = "doll_pack.json";
    private static final LinkOption NO_LINKS = LinkOption.NOFOLLOW_LINKS;
    static final int MAX_ENTRIES = 8192;
    static final int MAX_JSON_BYTES = 2 * 1024 * 1024;
    static final long MAX_EXPANDED_BYTES = 64L * 1024 * 1024;
    static final long MAX_TEXTURE_PIXELS = 16L * 1024 * 1024;
    private static final int MAX_MANIFEST_BYTES = 16 * 1024;
    private static final LocalDateTime ZIP_TIMESTAMP = LocalDateTime.of(2000, 1, 1, 0, 0);
    private static final Pattern CLIENT_FILE = Pattern.compile(
            "models/geometry\\.[a-z0-9_.-]+\\.json|textures/geometry\\.[a-z0-9_.-]+\\.png|lang/[a-z0-9_]+\\.json");
    private static final List<String> DIRECTORIES = List.of("models", "textures", "lang", "loot_table");

    private final ZipFile zip;
    private final Metadata metadata;
    private final Map<String, Asset> files = new TreeMap<>();
    private final Map<String, Drop> drops = new LinkedHashMap<>();
    private final Set<String> models = new LinkedHashSet<>();

    private DollPack(ZipFile zip, Map<String, Asset> source) throws IOException {
        this.zip = zip;
        metadata = readMetadata(source.get(MANIFEST));
        for (var entry : source.entrySet()) {
            String name = entry.getKey();
            if (!name.startsWith("models/")) continue;
            String filename = name.substring("models/".length());
            String modelId = CustomDollConfigPacks.modelId(filename);
            try {
                validateModel(readJson(entry.getValue()), modelId);
            } catch (IOException e) {
                KaleidoscopeDoll.LOGGER.warn("Ignoring invalid doll model {}: {}", entry.getValue().location(), e.getMessage());
                continue;
            }
            models.add(modelId);
            files.put(name, entry.getValue());
            String textureName = "textures/" + modelId + ".png";
            Asset texture = source.get(textureName);
            if (texture != null) files.put(textureName, texture);

            Asset table = source.get("loot_table/" + filename);
            if (table != null) {
                try {
                    drops.put(modelId, new Drop(table.location(), readJson(table)));
                } catch (IOException e) {
                    KaleidoscopeDoll.LOGGER.warn("Ignoring invalid doll loot table {}: {}", table.location(), e.getMessage());
                }
            }
        }
        if (!models.isEmpty()) {
            source.forEach((name, file) -> {
                if (name.startsWith("lang/")) files.put(name, file);
            });
        }
    }

    public static boolean isCandidate(Path path) {
        return (Files.isDirectory(path, NO_LINKS)
                && (Files.isDirectory(path.resolve("models"), NO_LINKS) || Files.isRegularFile(path.resolve(MANIFEST), NO_LINKS)))
                || (Files.isRegularFile(path, NO_LINKS) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"));
    }

    public static DollPack open(Path path) throws IOException {
        if (Files.isDirectory(path, NO_LINKS)) return new DollPack(null, directoryFiles(path));
        if (!isCandidate(path)) throw new IOException("Expected a doll pack directory or ZIP");
        var zip = new ZipFile(path.toFile());
        try {
            return new DollPack(zip, zipFiles(path, zip));
        } catch (IOException | RuntimeException | Error e) {
            try {
                zip.close();
            } catch (IOException closing) {
                e.addSuppressed(closing);
            }
            throw e;
        }
    }

    private static Map<String, Asset> directoryFiles(Path path) throws IOException {
        var result = new TreeMap<String, Asset>();
        addFile(result, MANIFEST, path.resolve(MANIFEST));
        for (String directory : DIRECTORIES) {
            Path root = path.resolve(directory);
            if (!Files.isDirectory(root, NO_LINKS)) continue;
            try (var paths = Files.list(root)) {
                var entries = paths.limit(MAX_ENTRIES + 1L).toList();
                if (entries.size() > MAX_ENTRIES) throw new IOException("Too many doll files in " + root);
                for (Path file : entries) {
                    String name = directory + "/" + file.getFileName();
                    if (isPackFile(name)) addFile(result, name, file);
                }
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
        }
        return result;
    }

    private static void addFile(Map<String, Asset> files, String name, Path file) throws IOException {
        if (!Files.isRegularFile(file, NO_LINKS)) return;
        long size = Files.size(file);
        checkSize(name, size);
        if (files.size() == MAX_ENTRIES) throw new IOException("Too many doll pack files");
        files.put(name, new Asset(file.toString(), size, () -> Files.newInputStream(file, NO_LINKS)));
    }

    private static Map<String, Asset> zipFiles(Path path, ZipFile zip) throws IOException {
        if (zip.size() > MAX_ENTRIES) throw new IOException("Too many doll ZIP entries");
        Set<String> seen = new HashSet<>();
        String prefix = null;
        var entries = zip.entries();
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            String name = entry.getName();
            if (!seen.add(name) || !safeZipName(name, entry.isDirectory())) {
                throw new IOException("Invalid or duplicate doll ZIP entry: " + name);
            }
            int slash = name.indexOf('/');
            if (!entry.isDirectory() && (name.equals(MANIFEST) || (slash >= 0 && name.substring(slash + 1).equals(MANIFEST)))) {
                if (prefix != null) throw new IOException("Expected one doll pack per ZIP");
                prefix = name.substring(0, slash + 1);
            }
        }
        if (prefix == null) throw new IOException("Missing root " + MANIFEST);

        long remaining = MAX_EXPANDED_BYTES;
        long pixels = MAX_TEXTURE_PIXELS;
        byte[] buffer = new byte[8192];
        var result = new TreeMap<String, Asset>();
        entries = zip.entries();
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            if (entry.isDirectory() || !entry.getName().startsWith(prefix)) continue;
            String name = entry.getName().substring(prefix.length());
            if (!name.equals(MANIFEST) && !isPackFile(name)) continue;
            long size = entry.getSize();
            checkSize(name, size);
            if (size > remaining) throw new IOException("Doll ZIP exceeds its uncompressed size limit");
            remaining -= size;
            if (entry.getMethod() != ZipEntry.STORED && entry.getMethod() != ZipEntry.DEFLATED) {
                throw new IOException("Unsupported compression for doll ZIP entry: " + entry.getName());
            }
            pixels -= TransferableDollPack.checkEntry(zip.getInputStream(entry), entry, buffer);
            if (pixels < 0) throw new IOException("Doll ZIP exceeds its texture pixel limit");
            result.put(name, new Asset(path + "!/" + entry.getName(), size, () -> zip.getInputStream(entry)));
        }
        return result;
    }

    private static boolean safeZipName(String name, boolean directory) {
        if (name.isEmpty() || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0) return false;
        String path = directory ? name.substring(0, name.length() - 1) : name;
        for (String part : path.split("/", -1)) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        }
        return true;
    }

    static boolean isClientFile(String name) {
        return CLIENT_FILE.matcher(name).matches();
    }

    private static boolean isPackFile(String name) {
        return isClientFile(name) || (name.startsWith("loot_table/")
                && CustomDollConfigPacks.modelId(name.substring("loot_table/".length())) != null);
    }

    private static void checkSize(String name, long size) throws IOException {
        long limit = name.equals(MANIFEST) ? MAX_MANIFEST_BYTES : name.endsWith(".png") ? MAX_EXPANDED_BYTES : MAX_JSON_BYTES;
        if (size < 0 || size > limit) throw new IOException("Invalid doll file size: " + name);
    }

    private static Metadata readMetadata(Asset manifest) throws IOException {
        if (manifest == null) throw new IOException("Missing root " + MANIFEST);
        JsonObject json = readJson(manifest);
        return new Metadata(metadataField(json, "name"), metadataField(json, "description"));
    }

    private static String metadataField(JsonObject json, String key) throws IOException {
        var value = json.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString() || value.getAsString().isBlank()) {
            throw new IOException(MANIFEST + " requires a non-empty string: " + key);
        }
        return value.getAsString().strip();
    }

    static void validateModel(JsonObject definition, String modelId) throws IOException {
        if (definition == null) throw new IOException("Expected a Bedrock model object");
        try {
            var geometries = GsonHelper.getAsJsonArray(definition, "minecraft:geometry");
            if (geometries.size() != 1 || !geometries.get(0).isJsonObject()) {
                throw new IOException("Expected one Bedrock geometry per file");
            }
            var geometry = geometries.get(0).getAsJsonObject();
            var description = GsonHelper.getAsJsonObject(geometry, "description");
            if (!modelId.equals(GsonHelper.getAsString(description, "identifier"))) {
                throw new IOException("Model identifier must match the file name: " + modelId);
            }
            if (GsonHelper.getAsString(definition, "format_version").isBlank()) {
                throw new IOException("Missing Bedrock format version");
            }
            GsonHelper.getAsJsonArray(geometry, "bones");
        } catch (JsonParseException e) {
            throw new IOException("Expected a Bedrock geometry model", e);
        }
    }

    public Metadata metadata() {
        return metadata;
    }

    public Map<String, Asset> clientFiles() {
        return Collections.unmodifiableMap(files);
    }

    public Set<String> models() {
        return Collections.unmodifiableSet(models);
    }

    Drop drop(String model) {
        return drops.get(model);
    }

    public byte[] archive(int limit) throws IOException {
        var result = new ByteArrayOutputStream();
        var bounded = new OutputStream() {
            @Override
            public void write(int value) throws IOException {
                if (result.size() >= limit) throw new IOException("Doll pack exceeds the compressed sync limit");
                result.write(value);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException {
                if (length > limit - result.size()) throw new IOException("Doll pack exceeds the compressed sync limit");
                result.write(bytes, offset, length);
            }
        };
        long remaining = MAX_EXPANDED_BYTES;
        byte[] buffer = new byte[8192];
        try (var output = new ZipOutputStream(bounded)) {
            for (var file : files.entrySet()) {
                Asset asset = file.getValue();
                if (asset.size() > remaining) throw new IOException("Doll pack exceeds the uncompressed size limit");
                remaining -= asset.size();
                var entry = new ZipEntry(CustomDollConfigPacks.ASSET_ROOT + file.getKey());
                entry.setTimeLocal(ZIP_TIMESTAMP);
                output.putNextEntry(entry);
                try (var input = asset.open()) {
                    for (long left = asset.size(); left > 0;) {
                        int count = input.read(buffer, 0, (int) Math.min(left, buffer.length));
                        if (count < 0) throw new IOException("Doll file changed during sync preparation");
                        output.write(buffer, 0, count);
                        left -= count;
                    }
                    if (input.read() != -1) throw new IOException("Doll file changed during sync preparation");
                }
                output.closeEntry();
            }
        }
        return result.toByteArray();
    }

    private static JsonObject readJson(Asset file) throws IOException {
        try (var stream = file.open()) {
            byte[] bytes = stream.readNBytes((int) file.size() + 1);
            if (bytes.length != file.size()) throw new IOException("Doll file changed while reading: " + file.location());
            try (var reader = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
                JsonObject object = GsonHelper.parse(reader);
                if (object == null) throw new IOException("Expected a JSON object in " + file.location());
                return object;
            }
        } catch (JsonParseException e) {
            throw new IOException("Invalid doll JSON: " + file.location(), e);
        }
    }

    @Override
    public void close() throws IOException {
        if (zip != null) zip.close();
    }

    public record Metadata(String name, String description) {
    }

    public record Asset(String location, long size, IoSupplier<InputStream> input) {
        public InputStream open() throws IOException {
            return input.get();
        }
    }

    record Drop(String path, JsonObject table) {
    }
}
