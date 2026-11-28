package com.kaleidoscopedoll.data.custom;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.network.ServerDollPackSync;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

public class ServerCustomDollLoader {
    private static final Path ROOT = CustomDollConfigPacks.ROOT;
    private static volatile Snapshot snapshot = new Snapshot(new LinkedHashSet<>(), Map.of(), new DropSnapshot(Map.of()));

    public static synchronized void init() throws IOException {
        prepare(DollPackState.readDisabled()).publish();
    }

    public static synchronized boolean setPackEnabled(String id, boolean enabled) throws IOException {
        var current = snapshot.packs().get(id);
        if (current == null || current.enabled() == enabled) return false;

        var disabled = new HashSet<>(DollPackState.readDisabled());
        if (enabled) disabled.remove(id);
        else disabled.add(id);

        var prepared = prepare(disabled);
        if (!prepared.snapshot().packs().containsKey(id)) return false;
        DollPackState.saveDisabled(disabled);
        prepared.publish();
        return true;
    }

    private static Prepared prepare(Set<String> disabled) throws IOException {
        Files.createDirectories(ROOT);
        var models = new LinkedHashSet<String>();
        var packs = new LinkedHashMap<String, PackStatus>();
        var loadedDrops = new HashMap<String, DollPack.Drop>();
        var sync = new ServerDollPackSync.Preparation();
        try (var paths = Files.list(ROOT)) {
            for (Path path : paths.filter(DollPack::isCandidate).sorted().toList()) {
                try (var pack = DollPack.open(path)) {
                    if (pack.models().isEmpty()) continue;
                    String packId = path.getFileName().toString();
                    boolean enabled = !disabled.contains(packId);
                    packs.put(packId, new PackStatus(pack.metadata(), enabled));
                    if (!enabled) continue;
                    KaleidoscopeDoll.LOGGER.debug("Loading doll pack {} from {}", pack.metadata().name(), path);
                    for (String id : pack.models()) {
                        models.add(id);
                        var drop = pack.drop(id);
                        if (drop != null) {
                            loadedDrops.put(id, drop);
                        } else {
                            loadedDrops.remove(id);
                        }
                    }
                    sync.add(path, pack);
                } catch (IOException | UncheckedIOException e) {
                    KaleidoscopeDoll.LOGGER.warn("Skipping custom doll pack {}: {}", path, e.getMessage());
                }
            }
        } catch (UncheckedIOException e) {
            throw e.getCause();
        }
        return new Prepared(new Snapshot(models, Collections.unmodifiableMap(packs),
                new DropSnapshot(Map.copyOf(loadedDrops))), sync);
    }

    public static Map<String, PackStatus> getPacks() {
        return snapshot.packs();
    }

    public record PackStatus(DollPack.Metadata metadata, boolean enabled) {
    }

    private record Snapshot(Set<String> models, Map<String, PackStatus> packs, DropSnapshot drops) {
    }

    private record Prepared(Snapshot snapshot, ServerDollPackSync.Preparation sync) {
        void publish() {
            sync.publish(ROOT);
            ServerCustomDollLoader.snapshot = snapshot;
        }
    }

    public static Optional<List<ItemStack>> blockDrops(String modelId, BlockState state, LootParams.Builder params) {
        return rollDrops(modelId, params.getLevel(), () ->
                params.withParameter(LootContextParams.BLOCK_STATE, state).create(LootContextParamSets.BLOCK));
    }

    public static Optional<List<ItemStack>> entityDrops(String modelId, ServerLevel level, Entity entity, DamageSource source) {
        return rollDrops(modelId, level, () -> {
            var builder = new LootParams.Builder(level)
                    .withParameter(LootContextParams.THIS_ENTITY, entity)
                    .withParameter(LootContextParams.ORIGIN, entity.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                    .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                    .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
            if (source.getEntity() instanceof Player player) {
                builder.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player).withLuck(player.getLuck());
            }
            return builder.create(LootContextParamSets.ENTITY);
        });
    }

    private static Optional<List<ItemStack>> rollDrops(String modelId, ServerLevel level, Supplier<LootParams> params) {
        if (modelId == null) return Optional.empty();
        var snapshot = ServerCustomDollLoader.snapshot.drops();
        var drop = snapshot.definitions.get(modelId);
        if (drop == null) return Optional.empty();
        try {
            return snapshot.table(level, modelId, drop).map(value -> value.getRandomItems(params.get()));
        } catch (RuntimeException e) {
            KaleidoscopeDoll.LOGGER.warn("Could not roll doll loot table {}: {}", drop.path(), e.getMessage());
            return Optional.empty();
        }
    }

    private static Optional<LootTable> readLootTable(ServerLevel level, DollPack.Drop drop) {
        var parsed = LootTable.DIRECT_CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, level.getServer().reloadableRegistries().lookup()), drop.table());
        parsed.error().ifPresent(error -> KaleidoscopeDoll.LOGGER.warn("Invalid doll loot table {}: {}", drop.path(), error.message()));
        return parsed.result();
    }

    private static final class DropSnapshot {
        private final Map<String, DollPack.Drop> definitions;
        private final Map<String, Optional<LootTable>> decoded = new HashMap<>();
        private Object context;

        private DropSnapshot(Map<String, DollPack.Drop> definitions) {
            this.definitions = definitions;
        }

        synchronized Optional<LootTable> table(ServerLevel level, String modelId, DollPack.Drop drop) {
            Object registryContext = level.getServer().reloadableRegistries();
            if (context != registryContext) {
                decoded.clear();
                context = registryContext;
            }
            return decoded.computeIfAbsent(modelId, id -> readLootTable(level, drop));
        }
    }

    public static Set<String> getModels() {
        return snapshot.models();
    }
}
