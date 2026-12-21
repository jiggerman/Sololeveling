package local.seouldiagnostic;

import com.monarchslegacy.worldgen.city.CampusBuilder;
import com.monarchslegacy.worldgen.city.net.Parcel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

/** Compares shipped palette entries with the decoded canvas and completed server chunks. */
final class TemplateAudit {
    private static final int TILE_SIDE = 128;
    private static final int TILE_BORDER = 13;
    private static final Set<String> STRUCTURAL = Set.of("campus_concrete", "campus_floor_tile", "campus_wall_plaster",
        "campus_window", "campus_curtain_wall", "palace_stone", "palace_bakseok", "palace_plaster", "palace_beam");

    private TemplateAudit() {}

    static void report(ServerLevel level, Parcel parcel, CampusBuilder.Grounds grounds, Set<ChunkPos> observed) {
        var stats = new Counts();
        var decodedTemplate = CampusBuilder.whole(grounds);
        var paintedPlan = parcel.lot().canvas();
        for (int tile = 0; tile < grounds.columns() * grounds.rows(); tile++) {
            int offsetX = tile % grounds.columns() * TILE_SIDE - TILE_BORDER;
            int offsetZ = tile / grounds.columns() * TILE_SIDE - TILE_BORDER;
            String path = CampusBuilder.resource(grounds, tile);
            try (var stream = Objects.requireNonNull(CampusBuilder.class.getResourceAsStream(path), path)) {
                var asset = NbtIo.readCompressed(stream, NbtAccounter.create(96L << 20));
                var entries = asset.getList("palette", Tag.TAG_COMPOUND);
                var palette = new Alias[entries.size()];
                for (int i = 0; i < entries.size(); i++) {
                    var tag = entries.getCompound(i);
                    var stored = ResourceLocation.parse(tag.getString("Name"));
                    if (!stored.getNamespace().equals("shadowguild")) continue;
                    var target = ResourceLocation.fromNamespaceAndPath("monarchslegacy", stored.getPath());
                    var expectedTag = tag.copy();
                    expectedTag.putString("Name", target.toString());
                    palette[i] = new Alias(stored, target,
                        NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), expectedTag),
                        BuiltInRegistries.BLOCK.containsKey(stored));
                }

                for (var entry : asset.getList("blocks", Tag.TAG_COMPOUND)) {
                    var block = (net.minecraft.nbt.CompoundTag) entry;
                    var alias = palette[block.getInt("state")];
                    if (alias == null) continue;
                    int[] pos = block.getIntArray("pos");
                    if (pos.length != 3) {
                        var list = block.getList("pos", Tag.TAG_INT);
                        pos = new int[]{list.getInt(0), list.getInt(1), list.getInt(2)};
                    }
                    int x = offsetX + pos[0];
                    int y = pos[1];
                    int z = offsetZ + pos[2];
                    if (x < 0 || z < 0 || x >= decodedTemplate.width || z >= decodedTemplate.depth) continue;
                    var world = parcel.point(x, y + paintedPlan.base(), z);
                    if (!observed.contains(new ChunkPos(world))) continue;
                    stats.refs++;
                    if (alias.expected().isAir()) {
                        stats.unresolved.add(alias.source().toString());
                        continue;
                    }
                    if (alias.sourceRegistered()) stats.oldRegistered++;
                    var decoded = decodedTemplate.get(x, y, z);
                    if (decoded != alias.expected()) stats.decodeMismatch++;
                    var planned = paintedPlan.get(x, y, z);
                    if (decoded != null && !decoded.isAir() && planned != decoded) stats.planChanges++;
                    var actual = level.getBlockState(world);
                    if (planned != null && !planned.isAir() && actual.getBlock() == planned.getBlock()) continue;
                    stats.worldMismatch++;
                    if (actual.isAir()) stats.worldAir++;
                    if (STRUCTURAL.contains(alias.target().getPath())) stats.structuralMismatch++;
                    if (stats.worldMismatch <= 5) {
                        System.out.printf("SEOUL_TEMPLATE_BLOCK %s xyz=[%s] chunk=%s status=%s raw=%s expected=%s decoded=%s plan=%s actual=%s%n",
                            parcel.key(), world.toShortString(), new ChunkPos(world), level.getChunkAt(world).getPersistedStatus(),
                            alias.source(), alias.expected(), decoded, planned, actual);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(path, e);
            }
        }
        boolean passed = stats.refs > 0 && stats.unresolved.isEmpty() && stats.decodeMismatch == 0 && stats.worldMismatch == 0;
        System.out.printf("SEOUL_TEMPLATE_CHECK %s refs=%d old_registered=%d unresolved=%s decode_mismatch=%d plan_changes=%d world_mismatch=%d world_air=%d structural_mismatch=%d result=%s%n",
            parcel.key(), stats.refs, stats.oldRegistered, stats.unresolved, stats.decodeMismatch, stats.planChanges, stats.worldMismatch,
            stats.worldAir, stats.structuralMismatch, passed ? "pass" : "fail");
    }

    private record Alias(ResourceLocation source, ResourceLocation target, BlockState expected, boolean sourceRegistered) {}

    private static final class Counts {
        int refs;
        int oldRegistered;
        int decodeMismatch;
        int planChanges;
        int worldMismatch;
        int worldAir;
        int structuralMismatch;
        final Set<String> unresolved = new TreeSet<>();
    }
}
