package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.network.DollPackEncryption;
import com.kaleidoscopedoll.network.DollPackPackets;
import net.minecraft.server.packs.PackType;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ClientPackSmoke {
    private ClientPackSmoke() {
    }

    public static void verify(Path workDir) throws IOException {
        var archive = fixture();
        var info = DollPackPackets.PackInfo.of(archive);
        var key = DollPackEncryption.newKey();
        var encrypted = DollPackEncryption.seal(archive, key);
        var corrupted = encrypted.clone();
        corrupted[corrupted.length - 1] ^= 1;
        var root = Files.createTempDirectory(workDir, "cache-test-");
        var cache = new ServerDollPackCache(root, "smoke.invalid");
        var path = cache.path(info, key);
        try (var prepared = cache.store(info, encrypted, key)) {
            require(Arrays.equals(encrypted, Files.readAllBytes(path)), "The disk cache did not preserve the encrypted archive");
            try (var reopened = cache.open(info, key)) {
                checkModel(reopened);
            }
            requireRejected(cache, info, corrupted, key);
            require(Arrays.equals(encrypted, Files.readAllBytes(path)), "A rejected download overwrote the valid cache");

            Files.write(path, corrupted);
            requireRejected(cache, info, null, key);
            checkModel(prepared);
        } finally {
            cache.prune(List.of());
            Files.deleteIfExists(path.getParent());
            Files.deleteIfExists(root);
        }
    }

    private static byte[] fixture() throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var metadata = ClientPackSmoke.class.getResourceAsStream("/client-smoke-pack.mcmeta");
             var zip = new ZipOutputStream(bytes)) {
            if (metadata == null) throw new IOException("Missing version-specific client smoke pack metadata");
            zip.putNextEntry(new ZipEntry("pack.mcmeta"));
            metadata.transferTo(zip);
            zip.putNextEntry(new ZipEntry("assets/cache_smoke/models/block/doll/fixture.json"));
            zip.write(new byte[] {'{', '}'});
        }
        return bytes.toByteArray();
    }

    private static void checkModel(MemoryDollPack pack) {
        var type = PackType.CLIENT_RESOURCES;
        require(pack.getNamespaces(type).equals(Set.of("cache_smoke")), "The cached pack lost the fixture namespace");
        var entries = new ArrayList<String>();
        pack.listResources(type, "cache_smoke", "models/block/doll", (id, resource) -> {
            try (var input = resource.get()) {
                require(input.read() == '{' && input.read() == '}' && input.read() == -1, "The cached model data changed");
                entries.add(id.toString());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        require(entries.equals(List.of("cache_smoke:models/block/doll/fixture.json")), "The cached pack lost the fixture model");
    }

    private static void requireRejected(ServerDollPackCache cache, DollPackPackets.PackInfo info, byte[] download, byte[] key) {
        try (var ignored = download == null ? cache.open(info, key) : cache.store(info, download, key)) {
            throw new IllegalStateException("The client accepted a corrupt " + (download == null ? "disk cache" : "download"));
        } catch (IOException expected) {
            // Rejection must leave any already-open validated pack usable.
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
