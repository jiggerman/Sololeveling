package local.seouldiagnostic;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;

public final class SavedChunkDiff {
    private static final String AIR = "minecraft:air";
    private static final int SECTOR = 4096;
    private static final int SIDE = 16;
    private static final int VOLUME = SIDE * SIDE * SIDE;

    public static void main(String[] args) throws IOException {
        var first = Path.of(args[0]);
        var second = Path.of(args[1]);
        boolean all = args.length > 2 && args[2].equals("--all");
        for (int i = all ? 3 : 2; i < args.length; i += 2) {
            compare(first, second, Integer.parseInt(args[i]), Integer.parseInt(args[i + 1]), all);
        }
    }

    private static CompoundTag readChunk(Path region, int x, int z) throws IOException {
        var file = region.resolve("r." + Math.floorDiv(x, 32) + "." + Math.floorDiv(z, 32) + ".mca");
        byte[] payload;
        RegionFileVersion version;
        try (var input = new RandomAccessFile(file.toFile(), "r")) {
            int index = Math.floorMod(x, 32) + Math.floorMod(z, 32) * 32;
            input.seek(4L * index);
            int header = input.readInt();
            int sectors = header & 255;
            long offset = (long) (header >>> 8) * SECTOR;
            if (sectors == 0 || offset < 2 * SECTOR || offset + SECTOR * sectors > input.length()) {
                throw new IOException("Missing or invalid location for chunk " + x + " " + z);
            }
            input.seek(offset);
            int size = input.readInt();
            if (size <= 1 || size > SECTOR * sectors - 4) {
                throw new IOException("Invalid chunk size " + size);
            }
            int marker = input.readUnsignedByte();
            if ((marker & 128) != 0) throw new IOException("External chunk streams are outside this probe");
            version = RegionFileVersion.fromId(marker);
            if (version == null) throw new IOException("Unknown chunk compression " + marker);
            payload = new byte[size - 1];
            input.readFully(payload);
        }
        try (var stream = new DataInputStream(version.wrap(new ByteArrayInputStream(payload)))) {
            var data = NbtIo.read(stream, NbtAccounter.create(32L << 20));
            if (data.getInt("xPos") != x || data.getInt("zPos") != z || !data.getString("Status").equals("minecraft:full")) {
                throw new IOException("Expected the requested FULL chunk " + x + " " + z);
            }
            return data;
        }
    }

    private static Map<Integer, Section> sections(CompoundTag data) {
        var sections = new TreeMap<Integer, Section>();
        for (var entry : data.getList("sections", Tag.TAG_COMPOUND)) {
            var section = (CompoundTag) entry;
            var blocks = section.getCompound("block_states");
            var palette = new ArrayList<String>();
            for (var item : blocks.getList("palette", Tag.TAG_COMPOUND)) {
                var state = (CompoundTag) item;
                var properties = state.getCompound("Properties");
                var names = new TreeMap<String, String>();
                for (String key : properties.getAllKeys()) names.put(key, properties.getString(key));
                palette.add(state.getString("Name") + (names.isEmpty() ? "" : names.toString()));
            }
            if (palette.isEmpty()) continue;
            int bits = Math.max(4, Integer.SIZE - Integer.numberOfLeadingZeros(palette.size() - 1));
            var storage = palette.size() == 1 ? null : new SimpleBitStorage(bits, VOLUME, blocks.getLongArray("data"));
            sections.put((int) section.getByte("Y"), new Section(palette, storage));
        }
        return sections;
    }

    private static void compare(Path first, Path second, int x, int z, boolean all) throws IOException {
        var firstChunk = readChunk(first, x, z);
        var secondChunk = readChunk(second, x, z);
        var left = sections(firstChunk);
        var right = sections(secondChunk);
        if (all) {
            boolean equal = blockEntities(firstChunk).equals(blockEntities(secondChunk));
            System.out.printf("SEOUL_SAVED_BLOCK_ENTITIES chunk=[%d,%d] equal=%s%n", x, z, equal);
        }
        var range = new TreeSet<>(left.keySet());
        range.addAll(right.keySet());
        Map<String, Integer> changes = new TreeMap<>();
        int count = 0;
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int y : range) {
            for (int i = 0; i < VOLUME; i++) {
                String before = left.getOrDefault(y, Section.EMPTY).state(i);
                String after = right.getOrDefault(y, Section.EMPTY).state(i);
                if (before.equals(after)) continue;
                int localY = i / (SIDE * SIDE);
                int worldY = y * SIDE + localY;
                lowest = Math.min(lowest, worldY);
                highest = Math.max(highest, worldY);
                if (++count <= 12 || all) {
                    int localX = i % SIDE;
                    int localZ = i / SIDE % SIDE;
                    System.out.printf("SEOUL_SAVED_BLOCK chunk=[%d,%d] local=[%d,%d,%d] xyz=[%d,%d,%d] %s -> %s%n",
                        x, z, localX, localY, localZ, x * SIDE + localX, worldY, z * SIDE + localZ, before, after);
                }
                changes.merge(id(before) + " -> " + id(after), 1, Integer::sum);
            }
        }
        String limits = count == 0 ? "-" : lowest + ".." + highest;
        System.out.printf("SEOUL_SAVED_DIFF chunk=[%d,%d] states=%d height=%s kinds=%s%n", x, z, count, limits, changes);
    }

    private static Map<String, CompoundTag> blockEntities(CompoundTag chunk) {
        var entries = new TreeMap<String, CompoundTag>();
        for (Tag item : chunk.getList("block_entities", Tag.TAG_COMPOUND)) {
            var value = ((CompoundTag) item).copy();
            value.remove("keepPacked");
            entries.put(value.getInt("x") + "," + value.getInt("y") + "," + value.getInt("z"), value);
        }
        return entries;
    }

    private static String id(String state) {
        int properties = state.indexOf('{');
        return properties < 0 ? state : state.substring(0, properties);
    }

    private record Section(List<String> palette, SimpleBitStorage data) {
        static final Section EMPTY = new Section(List.of(AIR), null);

        String state(int index) {
            return palette.get(data == null ? 0 : data.get(index));
        }
    }
}
