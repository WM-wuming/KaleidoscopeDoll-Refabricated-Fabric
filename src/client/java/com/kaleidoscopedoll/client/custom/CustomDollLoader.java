package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.client.bedrock.BedrockModel;
import com.kaleidoscopedoll.client.custom.CustomDollAssets.Kind;
import com.kaleidoscopedoll.data.custom.CustomDollConfigPacks;
import com.kaleidoscopedoll.data.custom.DollPack;
import com.kaleidoscopedoll.data.custom.DollPackState;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicLong;

public class CustomDollLoader {
    private static final Path ROOT = CustomDollConfigPacks.ROOT;
    private static final Kind[] KINDS = Kind.values();

    private static CustomDollAssets assets = new CustomDollAssets();
    private static final AtomicLong generation = new AtomicLong();

    public static void init() throws IOException {
        generation.incrementAndGet();
        apply(prepare(Minecraft.getInstance().getResourceManager(), ClientDollPackSync.mountedSources()));
    }

    public static void reloadAsync() {
        var client = Minecraft.getInstance();
        var connection = client.getConnection();
        prepareReload(client.getResourceManager(), ForkJoinPool.commonPool()).thenAcceptAsync(reload -> {
            if (client.getConnection() == connection) reload.run();
            else reload.discard();
        }, client).exceptionally(error -> {
            KaleidoscopeDoll.LOGGER.error("Failed to reload custom dolls", error);
            return null;
        });
    }

    public static CompletableFuture<Reload> prepareReload(ResourceManager manager, Executor executor) {
        long version = generation.incrementAndGet();
        var sources = ClientDollPackSync.mountedSources();
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new Reload(version, sources, prepare(manager, sources));
            } catch (IOException e) {
                KaleidoscopeDoll.LOGGER.error("Failed to prepare custom dolls", e);
                return new Reload(version, sources, null);
            }
        }, executor);
    }

    public static final class Reload implements Runnable {
        private final long version;
        private final Set<String> sources;
        private final CustomDollAssets loaded;

        private Reload(long version, Set<String> sources, CustomDollAssets loaded) {
            this.version = version;
            this.sources = sources;
            this.loaded = loaded;
        }

        @Override
        public void run() {
            if (loaded == null) return;
            if (generation.get() == version && sources.equals(ClientDollPackSync.mountedSources())) {
                apply(loaded);
            } else {
                discard();
            }
        }

        private void discard() {
            if (loaded != null) loaded.discardPending();
        }
    }

    private static void loadSynced(CustomDollAssets loaded, ResourceManager manager, Set<String> sources) {
        if (sources.isEmpty()) return;
        for (Kind kind : KINDS) {
            String prefix = CustomDollConfigPacks.RESOURCE_ROOT + kind.directory;
            manager.listResourceStacks(prefix, id -> id.getNamespace().equals(KaleidoscopeDoll.MOD_ID)
                    && id.getPath().endsWith(kind.extension)).forEach((id, resources) -> {
                for (var resource : resources) {
                    if (!sources.contains(resource.sourcePackId())) continue;
                    try (var stream = resource.open()) {
                        loaded.read(kind, kind.assetName(id.getPath()), stream);
                    } catch (IOException | RuntimeException e) {
                        KaleidoscopeDoll.LOGGER.error("Failed to load synced doll resource: {}", id, e);
                    }
                }
            });
        }
    }

    private static CustomDollAssets prepare(ResourceManager manager, Set<String> sources) throws IOException {
        Files.createDirectories(ROOT);
        var disabled = DollPackState.readDisabled();
        CustomDollAssets loaded = new CustomDollAssets();
        try (var paths = Files.list(ROOT)) {
            for (Path path : paths.filter(DollPack::isCandidate).sorted().toList()) {
                if (!disabled.contains(path.getFileName().toString())) loadPack(loaded, path);
            }
            loadSynced(loaded, manager, sources);
            return loaded;
        } catch (UncheckedIOException e) {
            loaded.discardPending();
            throw e.getCause();
        } catch (IOException | RuntimeException e) {
            loaded.discardPending();
            throw e;
        }
    }

    private static void apply(CustomDollAssets loaded) {
        loaded.uploadTextures();
        var textures = Minecraft.getInstance().getTextureManager();
        assets.textures.forEach((name, id) -> {
            if (!loaded.textures.containsKey(name)) textures.release(id);
        });
        assets.closeAnimations();
        assets = loaded;
    }

    private static void loadPack(CustomDollAssets target, Path source) {
        try (var pack = DollPack.open(source)) {
            for (var entry : pack.clientFiles().entrySet()) {
                String path = entry.getKey();
                for (Kind kind : KINDS) {
                    if (!path.startsWith(kind.directory + "/")) continue;
                    try (var stream = entry.getValue().open()) {
                        target.read(kind, kind.assetName(path), stream);
                    } catch (IOException | RuntimeException e) {
                        KaleidoscopeDoll.LOGGER.error("Failed to load custom doll file: {}", entry.getValue().location(), e);
                    }
                    break;
                }
            }
        } catch (IOException | UncheckedIOException e) {
            KaleidoscopeDoll.LOGGER.warn("Skipping custom doll pack {}: {}", source, e.getMessage());
        }
    }

    public static @Nullable BedrockModel getModel(String id) {
        return assets.models.get(id);
    }

    public static @Nullable Identifier getTexture(String name) {
        return assets.textures.get(name);
    }

    public static void tickTextures() {
        assets.tickTextures();
    }

    public static String getLanguage(String locale, String key) {
        Map<String, String> translations = assets.languages.get(locale);
        if (translations != null) {
            String translation = translations.get(key);
            if (translation != null) {
                return translation;
            }
        }
        Map<String, String> english = assets.languages.get("en_us");
        return english == null ? key : english.getOrDefault(key, key);
    }
}
