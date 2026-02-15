package dev.zanex.arearesetter.storage.changes;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.storage.StorageBackend;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Compact binary storage for block-change data.
 *
 * Format (v2):
 *   [4] magic 0x41524342
 *   [1] version = 2
 *   [2] string table size (unique block types)
 *   for each string: [1] byte length + [N] UTF-8 bytes
 *   [4] record count
 *   for each record: [4] x  [2] y  [4] z  [2] type index
 *
 * Per-record size: 12 bytes fixed (vs old ~34+ bytes with inline strings).
 * A 1000-block area with 20 unique types uses ~12 KB instead of ~34 KB.
 */
public final class BinaryChangesStorage implements StorageBackend {
    private static final int MAGIC = 0x41524342;
    private static final byte VERSION = 2;

    private final Path dir;
    private final Executor executor;

    public BinaryChangesStorage(Path dir, Executor executor) {
        this.dir = dir;
        this.executor = executor;
        try {
            Files.createDirectories(dir);
        } catch(IOException ignored) {}
    }

    @Override
    public CompletableFuture<Map<String, Map<Long, BlockChange>>> loadAllChanges() {
        return CompletableFuture.supplyAsync(() -> {
            Map<String, Map<Long, BlockChange>> result = new HashMap<>();
            if(!Files.isDirectory(dir)) {
                return result;
            }

            try(DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.area")) {
                for(Path file : stream) {
                    String raw = file.getFileName().toString();
                    String name = raw.substring(0, raw.length() - 4);
                    result.put(name, readBin(file));
                }
            } catch(IOException ignored) {}

            return result;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> saveChanges(String areaName, Map<Long, BlockChange> changes) {
        return CompletableFuture.runAsync(() -> {
            List<String> strings = new ArrayList<>();
            Map<String, Integer> index = new HashMap<>();
            for(BlockChange c : changes.values()) {
                if(!index.containsKey(c.blockData())) {
                    index.put(c.blockData(), strings.size());
                    strings.add(c.blockData());
                }
            }

            Path file = dir.resolve(areaName.toLowerCase() + ".area");
            try(DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
                out.writeInt(MAGIC);
                out.writeByte(VERSION);
                out.writeShort(strings.size());

                for(String s : strings) {
                    byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
                    out.writeByte(bytes.length);
                    out.write(bytes);
                }

                out.writeInt(changes.size());

                for(BlockChange c : changes.values()) {
                    out.writeInt(c.x());
                    out.writeShort(c.y());
                    out.writeInt(c.z());
                    out.writeShort(index.get(c.blockData()));
                }
            } catch(IOException e) {
                Main.getInstance().getLogger().warning(
                        "Failed to save changes for '" + areaName + "': " + e.getMessage());
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteChanges(String areaName) {
        return CompletableFuture.runAsync(() -> {
            try {
                Files.deleteIfExists(dir.resolve(areaName.toLowerCase() + ".area"));
            } catch(IOException ignored) {
            }
        }, executor);
    }

    @Override
    public void close() {}

    private Map<Long, BlockChange> readBin(Path file) {
        Map<Long, BlockChange> map = new HashMap<>();
        try(DataInputStream in = new DataInputStream(
                new BufferedInputStream(Files.newInputStream(file)))) {
            int first = in.readInt();
            if(first == MAGIC) {
                in.readByte(); // version byte, reserved for future use
                readV2(in, map);
            } else {
                readV1Legacy(in, map, first);
            }
        } catch(IOException e) {
            Main.getInstance().getLogger().warning(
                    "Failed to read " + file.getFileName() + ": " + e.getMessage());
        }
        return map;
    }

    private void readV2(DataInputStream in, Map<Long, BlockChange> map) throws IOException {
        int strCount = in.readUnsignedShort();
        String[] strings = new String[strCount];
        for(int i = 0; i < strCount; i++) {
            int len = in.readUnsignedByte();
            byte[] bytes = new byte[len];
            in.readFully(bytes);
            strings[i] = new String(bytes, StandardCharsets.UTF_8);
        }
        int count = in.readInt();
        for(int i = 0; i < count; i++) {
            int x = in.readInt();
            int y = in.readShort();
            int z = in.readInt();
            String data = strings[in.readUnsignedShort()];
            map.put(posKey(x, y, z), new BlockChange(x, y, z, data));
        }
    }

    private void readV1Legacy(DataInputStream in, Map<Long, BlockChange> map, int count) throws IOException {
        for(int i = 0; i < count; i++) {
            int x = in.readInt();
            int y = in.readInt();
            int z = in.readInt();
            String data = in.readUTF();
            map.put(posKey(x, y, z), new BlockChange(x, y, z, data));
        }
    }

    private static long posKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) | (((long) z & 0x3FFFFFF) << 26) | (((long) y & 0xFFF) << 52);
    }
}
