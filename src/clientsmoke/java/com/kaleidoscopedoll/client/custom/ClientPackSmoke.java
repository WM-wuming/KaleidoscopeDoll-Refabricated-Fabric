package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.data.custom.CustomDollConfigPacks;
import com.kaleidoscopedoll.data.custom.DollPack;
import com.kaleidoscopedoll.data.custom.ServerCustomDollLoader;
import com.kaleidoscopedoll.data.custom.TransferableDollPack;
import com.kaleidoscopedoll.network.DollPackEncryption;
import com.kaleidoscopedoll.network.DollPackPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ForkJoinPool;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ClientPackSmoke {
    private static final String MODEL_ID = "geometry.cache_smoke";
    private static final String MODEL = """
            {"format_version":"1.21.0","minecraft:geometry":[{"description":{"identifier":"geometry.cache_smoke",
            "texture_width":1,"texture_height":1,"visible_bounds_width":1,"visible_bounds_height":1,
            "visible_bounds_offset":[0,0,0]},"bones":[]}]}
            """;
    private static final byte[] TEXTURE = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jK9sAAAAASUVORK5CYII=");

    private ClientPackSmoke() {
    }

    public static void verify(Path workDir) throws IOException {
        var archive = verifyLocalPacks();
        var sponsorPack = System.getProperty("kaleidoscopedoll.sponsorPackSmoke");
        if (sponsorPack != null) verifySponsorPack(Path.of(sponsorPack), workDir);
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

    private static void verifySponsorPack(Path source, Path workDir) throws IOException {
        var local = Files.createTempFile(CustomDollConfigPacks.ROOT, "sponsors-smoke-", ".zip");
        try {
            Files.copy(source, local, StandardCopyOption.REPLACE_EXISTING);
            Set<String> ids;
            try (var pack = DollPack.open(local)) {
                ids = Set.copyOf(pack.models());
                require(ids.size() == 634, "The pack did not preserve the 634 upstream sponsor IDs");
                TransferableDollPack.validate(pack.archive(16 * 1024 * 1024));
            }
            ServerCustomDollLoader.init();
            CustomDollLoader.init();
            require(ServerCustomDollLoader.getModels().containsAll(ids), "The server did not register all sponsor dolls");
            for (String id : ids) {
                require(CustomDollLoader.getModel(id) != null && CustomDollLoader.getTexture(id) != null,
                        "The client did not load sponsor model and texture: " + id);
                require(!CustomDollLoader.getLanguage("en_us", id).equals(id)
                                && !CustomDollLoader.getLanguage("zh_cn", id).equals(id),
                        "The client did not load sponsor credits: " + id);
            }

            verifySponsorAnimation(workDir);
            System.out.println("Sponsor pack smoke passed: all 634 assets and credits, including texture animation.");
        } finally {
            Files.deleteIfExists(local);
            ServerCustomDollLoader.init();
            CustomDollLoader.init();
        }
    }

    private static void verifySponsorAnimation(Path workDir) throws IOException {
        var manager = Minecraft.getInstance().getTextureManager();
        var texture = (DynamicTexture) manager.getTexture(CustomDollLoader.getTexture("geometry.doll_154"));
        var image = texture.getPixels();
        var frame = Files.createTempFile(workDir, "sponsor-frame-", ".png");
        try {
            image.writeToFile(frame);
            byte[] firstFrame = Files.readAllBytes(frame);
            for (int tick = 0; tick < 14; tick++) {
                CustomDollLoader.tickTextures();
                image.writeToFile(frame);
                if (!Arrays.equals(firstFrame, Files.readAllBytes(frame))) return;
            }
            throw new IllegalStateException("The sponsor texture did not advance to a different frame");
        } finally {
            Files.deleteIfExists(frame);
        }
    }

    private static byte[] verifyLocalPacks() throws IOException {
        Files.createDirectories(CustomDollConfigPacks.ROOT);
        var folder = Files.createTempDirectory(CustomDollConfigPacks.ROOT, "cache-smoke-");
        var model = folder.resolve("models/" + MODEL_ID + ".json");
        var texture = folder.resolve("textures/" + MODEL_ID + ".png");
        var language = folder.resolve("lang/en_us.json");
        var metadata = folder.resolve(DollPack.MANIFEST);
        Path zipFile = null;
        try {
            Files.createDirectory(model.getParent());
            Files.createDirectory(texture.getParent());
            Files.createDirectory(language.getParent());
            Files.writeString(model, MODEL);
            Files.write(texture, TEXTURE);
            Files.writeString(language, "{\"geometry.cache_smoke\":\"Cache Smoke Doll\"}");
            Files.writeString(metadata, "{\"name\":\"Cache Smoke\",\"description\":\"Client test pack\"}");
            CustomDollLoader.init();
            checkLocalAssets();
            byte[] folderArchive;
            try (var pack = DollPack.open(folder)) {
                folderArchive = pack.archive(64 * 1024);
            }

            zipFile = Files.createTempFile(CustomDollConfigPacks.ROOT, "cache-smoke-", ".zip");
            try (var zip = new ZipOutputStream(Files.newOutputStream(zipFile))) {
                zip.putNextEntry(new ZipEntry("Cache Smoke/"));
                for (Path path : List.of(metadata, model, texture, language)) {
                    zip.putNextEntry(new ZipEntry("Cache Smoke/" + folder.relativize(path).toString().replace('\\', '/')));
                    Files.copy(path, zip);
                }
            }
            Files.delete(metadata);
            var manager = Minecraft.getInstance().getResourceManager();
            CustomDollLoader.prepareReload(manager, ForkJoinPool.commonPool()).join().run();
            checkLocalAssets();
            ServerCustomDollLoader.init();
            var zipId = zipFile.getFileName().toString();
            try {
                var previous = CustomDollLoader.prepareReload(manager, ForkJoinPool.commonPool()).join();
                require(ServerCustomDollLoader.setPackEnabled(zipId, false), "Could not disable the test ZIP");
                CustomDollLoader.init();
                previous.run();
                require(CustomDollLoader.getModel(MODEL_ID) == null && CustomDollLoader.getTexture(MODEL_ID) == null
                                && CustomDollLoader.getLanguage("zh_cn", MODEL_ID).equals(MODEL_ID),
                        "The disabled local pack still supplies client assets");
                require(ServerCustomDollLoader.setPackEnabled(zipId, true), "Could not re-enable the test ZIP");
                CustomDollLoader.init();
                checkLocalAssets();
            } finally {
                ServerCustomDollLoader.setPackEnabled(zipId, true);
            }
            try (var pack = DollPack.open(zipFile)) {
                byte[] zipArchive = pack.archive(64 * 1024);
                require(Arrays.equals(folderArchive, zipArchive), "Equivalent folders and ZIPs must sync the same assets");
                return zipArchive;
            }
        } finally {
            if (zipFile != null) Files.deleteIfExists(zipFile);
            Files.deleteIfExists(metadata);
            for (Path path : List.of(model, texture, language)) {
                Files.deleteIfExists(path);
                Files.deleteIfExists(path.getParent());
            }
            Files.deleteIfExists(folder);
            CustomDollLoader.init();
            require(CustomDollLoader.getModel(MODEL_ID) == null && CustomDollLoader.getTexture(MODEL_ID) == null,
                    "The removed pack's model or texture is still loaded");
        }
    }

    private static void checkLocalAssets() {
        require(CustomDollLoader.getModel(MODEL_ID) != null, "The pack did not load its Bedrock model");
        require(CustomDollLoader.getTexture(MODEL_ID) != null, "The pack did not load its texture");
        require(CustomDollLoader.getLanguage("zh_cn", MODEL_ID).equals("Cache Smoke Doll"), "The pack did not load its fallback language");
    }

    private static void checkModel(MemoryDollPack pack) {
        var type = PackType.CLIENT_RESOURCES;
        require(pack.getNamespaces(type).equals(Set.of(KaleidoscopeDoll.MOD_ID)), "The cached pack lost the fixture namespace");
        var entries = new ArrayList<String>();
        pack.listResources(type, KaleidoscopeDoll.MOD_ID, "custom_dolls/models", (id, resource) -> {
            try (var input = resource.get()) {
                require(new String(input.readAllBytes(), StandardCharsets.UTF_8).equals(MODEL), "The cached model data changed");
                entries.add(id.toString());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        require(entries.equals(List.of(KaleidoscopeDoll.MOD_ID + ":custom_dolls/models/" + MODEL_ID + ".json")),
                "The cached pack lost the fixture model");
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
