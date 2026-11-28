package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.KaleidoscopeDoll;
import com.kaleidoscopedoll.network.DollPackPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.server.packs.PackResources;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

public final class ClientDollPackSync {
    private static ClientPacketListener connection;
    private static ServerDollPackCache cache;
    private static DollPackPackets.Offer latestOffer;
    private static Download download;
    private static Selection active = Selection.EMPTY;
    private static List<MemoryDollPack> preparedPacks = List.of();
    private static boolean mounted;

    private ClientDollPackSync() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(DollPackPackets.Offer.TYPE,
                (offer, context) -> receiveOffer(context.client(), context.player().connection, offer));
        ClientPlayNetworking.registerGlobalReceiver(DollPackPackets.Chunk.TYPE,
                (chunk, context) -> receiveChunk(context.client(), context.player().connection, chunk));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            if (connection == handler) {
                connection = null;
                cache = null;
                latestOffer = null;
                download = null;
                deactivate(client);
            }
        }));
    }

    private static void receiveOffer(Minecraft client, ClientPacketListener handler, DollPackPackets.Offer offer) {
        if (client.getConnection() != handler || handler.getConnection().isMemoryConnection()
                || !offer.isWithinLimits()) {
            return;
        }
        if (connection != handler) {
            deactivate(client);
            connection = handler;
            latestOffer = null;
            var server = handler.getServerData();
            String address = server != null ? server.ip : handler.getConnection().getRemoteAddress().toString();
            cache = new ServerDollPackCache(address);
        }
        if (latestOffer != null && offer.version() <= latestOffer.version()) {
            return;
        }
        latestOffer = offer;
        download = null;
        if (!Arrays.equals(active.key(), offer.key())) {
            deactivate(client);
        }
        if (offer.key().length != 0) {
            cache.removePlaintext();
        }
        var selection = Selection.from(offer);
        if (active.matches(selection) && (selection.packs().isEmpty() || mounted || !preparedPacks.isEmpty())) {
            cache.prune(selection.paths(cache));
            return;
        }
        var sources = new ArrayList<MemoryDollPack>();
        try {
            for (var info : selection.packs()) {
                sources.add(cache.open(info, selection.key()));
            }
        } catch (IOException e) {
            sources.forEach(MemoryDollPack::close);
            if (!selection.packs().containsAll(active.packs())) {
                deactivate(client);
            }
            if (ClientPlayNetworking.canSend(DollPackPackets.Request.TYPE)) {
                download = new Download(offer);
                ClientPlayNetworking.send(new DollPackPackets.Request(offer.version()));
            }
            return;
        }
        apply(client, selection, sources);
    }

    private static void receiveChunk(Minecraft client, ClientPacketListener handler, DollPackPackets.Chunk chunk) {
        if (handler != connection || client.getConnection() != handler
                || download == null || chunk.version() != latestOffer.version()) {
            return;
        }
        try {
            if (download.accept(chunk)) {
                var complete = download;
                download = null;
                apply(client, Selection.from(complete.offer), storeDownloadedPacks(complete));
            }
        } catch (IOException e) {
            download = null;
            cache.prune(active.paths(cache));
            KaleidoscopeDoll.LOGGER.warn("Could not sync server doll config: {}", e.getMessage());
        }
    }

    private static List<MemoryDollPack> storeDownloadedPacks(Download complete) throws IOException {
        var sources = new ArrayList<MemoryDollPack>();
        var seen = new HashSet<DollPackPackets.PackInfo>();
        boolean stored = false;
        try {
            for (int i = 0; i < complete.archives.length; i++) {
                var info = complete.offer.packs().get(i);
                var pack = cache.store(info, complete.archives[i], complete.offer.key());
                if (seen.add(info)) sources.add(pack);
                else pack.close();
            }
            stored = true;
            return sources;
        } finally {
            if (!stored) sources.forEach(MemoryDollPack::close);
        }
    }

    private static void deactivate(Minecraft client) {
        if (active != Selection.EMPTY) {
            discardPreparedPacks();
            active = Selection.EMPTY;
            client.reloadResourcePacks();
        }
    }

    private static void apply(Minecraft client, Selection selection, List<MemoryDollPack> sources) {
        var selectedCache = cache;
        discardPreparedPacks();
        active = selection;
        preparedPacks = sources;
        client.reloadResourcePacks().whenCompleteAsync((unused, error) -> {
            if (cache == selectedCache && active == selection) {
                discardPreparedPacks();
                if (error == null) selectedCache.prune(selection.paths(selectedCache));
            }
        }, client);
    }

    private static void discardPreparedPacks() {
        preparedPacks.forEach(MemoryDollPack::close);
        preparedPacks = List.of();
    }

    public static List<PackResources> addToReload(Minecraft client, List<PackResources> packs, boolean recovery) {
        mounted = false;
        if (recovery || connection == null || client.getConnection() != connection || active.packs().isEmpty()) {
            return packs;
        }
        var sources = new ArrayList<PackResources>();
        if (!preparedPacks.isEmpty()) {
            // Hand ownership to the resource manager. Other reloads reopen the cache.
            sources.addAll(preparedPacks);
            preparedPacks = List.of();
        } else {
            for (var info : active.packs()) {
                try {
                    sources.add(cache.open(info, active.key()));
                } catch (IOException e) {
                    sources.forEach(PackResources::close);
                    KaleidoscopeDoll.LOGGER.warn("Could not open server doll config {}: {}", info.sha256(), e.getMessage());
                    return packs;
                }
            }
        }
        // The resource manager owns these handles; the pack repository never sees them.
        sources.addAll(packs);
        mounted = true;
        return sources;
    }

    public static boolean retryWithoutServerDolls(Minecraft client) {
        if (!mounted) {
            return false;
        }
        mounted = false;
        deactivate(client);
        return true;
    }

    static boolean isCurrentSource(String sourceId) {
        return sourceId.startsWith(ServerDollPackCache.SOURCE_PREFIX)
                && connection != null && Minecraft.getInstance().getConnection() == connection
                && active.packs().stream().anyMatch(info ->
                        ServerDollPackCache.sourceId(cache.path(info, active.key())).equals(sourceId));
    }

    private record Selection(List<DollPackPackets.PackInfo> packs, byte[] key) {
        private static final Selection EMPTY = new Selection(List.of(), new byte[0]);

        static Selection from(DollPackPackets.Offer offer) {
            return new Selection(offer.packs().stream().distinct().toList(), offer.key());
        }

        boolean matches(Selection other) {
            return packs.equals(other.packs) && Arrays.equals(key, other.key);
        }

        List<Path> paths(ServerDollPackCache cache) {
            return packs.stream().map(info -> cache.path(info, key)).toList();
        }
    }

    static final class Download {
        private final DollPackPackets.Offer offer;
        private final byte[][] archives;
        private int index;
        private int offset;

        Download(DollPackPackets.Offer offer) {
            this.offer = offer;
            archives = new byte[offer.packs().size()][];
        }

        boolean accept(DollPackPackets.Chunk chunk) throws IOException {
            if (index >= archives.length || chunk.packIndex() != index || chunk.offset() != offset) {
                throw new IOException("Out of order server doll ZIP chunk");
            }
            int size = offer.transferSize(index);
            int length = chunk.data().length;
            if (length != Math.min(DollPackPackets.CHUNK_BYTES, size - offset)) {
                throw new IOException("Invalid server doll ZIP chunk size");
            }
            if (offset == 0) {
                archives[index] = new byte[size];
            }
            System.arraycopy(chunk.data(), 0, archives[index], offset, length);
            offset += length;
            if (offset == size) {
                index++;
                offset = 0;
            }
            return index == archives.length;
        }
    }
}
