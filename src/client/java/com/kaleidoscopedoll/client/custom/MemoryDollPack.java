package com.kaleidoscopedoll.client.custom;

import com.kaleidoscopedoll.compat.DollPackResources;
import com.kaleidoscopedoll.data.custom.TransferableDollPack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

final class MemoryDollPack extends DollPackResources {
    private static final String ASSETS = "assets/";
    private final ZipFile zip;

    private MemoryDollPack(String id, ZipFile zip) {
        super(id);
        this.zip = zip;
    }

    static MemoryDollPack open(String id, byte[] bytes) throws IOException {
        var zip = openZip(bytes);
        boolean valid = false;
        try {
            TransferableDollPack.validate(zip.getEntries(), zip::getInputStream);
            var result = new MemoryDollPack(id, zip);
            valid = true;
            return result;
        } catch (RuntimeException e) {
            throw new IOException("Invalid server doll ZIP", e);
        } finally {
            if (!valid) {
                ZipFile.closeQuietly(zip);
            }
        }
    }

    @SuppressWarnings("deprecation") // This constructor exists in all supported clients.
    private static ZipFile openZip(byte[] bytes) throws IOException {
        return new ZipFile(new SeekableInMemoryByteChannel(bytes));
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... segments) {
        return resource(String.join("/", segments));
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
        return type == PackType.CLIENT_RESOURCES ? resource(ASSETS + id.getNamespace() + "/" + id.getPath()) : null;
    }

    private IoSupplier<InputStream> resource(String name) {
        var entry = zip.getEntry(name);
        return entry == null || entry.isDirectory() ? null : () -> zip.getInputStream(entry);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES) {
            return;
        }
        String namespacePath = ASSETS + namespace + "/";
        String prefix = path.isEmpty() ? namespacePath : namespacePath + path + "/";
        var entries = zip.getEntries();
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            if (!entry.isDirectory() && entry.getName().startsWith(prefix)) {
                var id = Identifier.fromNamespaceAndPath(namespace, entry.getName().substring(namespacePath.length()));
                output.accept(id, () -> zip.getInputStream(entry));
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        if (type != PackType.CLIENT_RESOURCES) {
            return Set.of();
        }
        var namespaces = new HashSet<String>();
        var entries = zip.getEntries();
        while (entries.hasMoreElements()) {
            var entry = entries.nextElement();
            String name = entry.getName();
            if (!entry.isDirectory() && name.startsWith(ASSETS)) {
                namespaces.add(name.substring(ASSETS.length(), name.indexOf('/', ASSETS.length())));
            }
        }
        return namespaces;
    }

    @Override
    public void close() {
        ZipFile.closeQuietly(zip);
    }
}
