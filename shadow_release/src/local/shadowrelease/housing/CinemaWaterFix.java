package local.shadowrelease.housing;

import com.monarchslegacy.core.gate.SGDimensions;
import com.monarchslegacy.core.housing.HousingRules;
import com.monarchslegacy.core.housing.HousingService;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Restore the Bedrock water layer for the affected decorations in the approved Bukchon template. */
public final class CinemaWaterFix {
    private static final ResourceLocation BUKCHON = ResourceLocation.fromNamespaceAndPath("shadowrelease", "cinema/bukchon");
    private static final BlockPos DRY_CORAL_FAN = new BlockPos(32, 6, 25);

    private CinemaWaterFix() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("cinema")
            .then(Commands.literal("repairwater").executes(context -> {
                var source = context.getSource();
                int result = repairOwnedBukchon(source.getPlayerOrException());
                if (result < 0) {
                    source.sendFailure(Component.translatable("housing.shadowrelease.water.own_bukchon"));
                    return 0;
                }
                source.sendSuccess(() -> Component.translatable("housing.shadowrelease.water.repaired", result), false);
                return result;
            })));
    }

    public static StructureTemplate template(ResourceLocation building, StructureTemplate original) {
        if (!BUKCHON.equals(building)) return original;
        CompoundTag data = original.save(new CompoundTag());
        var entries = data.getList("blocks", Tag.TAG_COMPOUND);
        var palette = data.getList("palette", Tag.TAG_COMPOUND);
        Map<Integer, Integer> replacements = new HashMap<>();
        for (int i = 0; i < entries.size(); i++) {
            var cell = entries.getCompound(i);
            int stateIndex = cell.getInt("state");
            var encoded = palette.getCompound(stateIndex);
            if (!waterDecoration(encoded)) continue;
            var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), encoded);
            if (!dryDecoration(localPosition(cell), state)) continue;
            int replacement = replacements.computeIfAbsent(stateIndex, ignored -> {
                int index = palette.size();
                palette.add(NbtUtils.writeBlockState(state.setValue(BlockStateProperties.WATERLOGGED, false)));
                return index;
            });
            cell.putInt("state", replacement);
        }
        if (replacements.isEmpty()) return original;
        var result = new StructureTemplate();
        result.load(BuiltInRegistries.BLOCK.asLookup(), data);
        return result;
    }

    private static boolean dryDecoration(BlockPos position, BlockState state) {
        if (!state.hasProperty(BlockStateProperties.WATERLOGGED)
            || !state.getValue(BlockStateProperties.WATERLOGGED)) return false;
        // The six original wet pickles are on the bottom of this pond, on local Y=3.
        return (state.is(Blocks.SEA_PICKLE) && position.getY() > 3)
            || (state.is(Blocks.BRAIN_CORAL_FAN) && DRY_CORAL_FAN.equals(position));
    }

    private static boolean waterDecoration(CompoundTag state) {
        return switch (state.getString("Name")) {
            case "minecraft:sea_pickle", "minecraft:brain_coral_fan" ->
                state.getCompound("Properties").getString("waterlogged").equals("true");
            default -> false;
        };
    }

    public static int repairOwnedBukchon(ServerPlayer owner) {
        var level = owner.serverLevel();
        if (!SGDimensions.isResidence(level)) return -1;
        var home = HousingService.home(owner).orElse(null);
        if (home == null || HousingRules.slotOf(owner.blockPosition().getX()) != home.slot()) return -1;
        var plot = HousingService.plot(owner.registryAccess(), home).orElse(null);
        if (plot == null || !HousingRules.inPlot(home.slot(), plot, owner.blockPosition())) return -1;
        var installed = home.placed().orElse(null);
        if (installed == null || !BUKCHON.equals(CinemaFronts.source(installed.building()))) return -1;
        var source = level.getServer().getStructureManager().get(BUKCHON).orElse(null);
        if (source == null) return -1;

        var center = HousingRules.centre(home.slot());
        var base = center.offset(installed.origin());
        var data = source.save(new CompoundTag());
        var entries = data.getList("blocks", Tag.TAG_COMPOUND);
        var palette = data.getList("palette", Tag.TAG_COMPOUND);
        int dried = 0;
        for (int i = 0; i < entries.size(); i++) {
            var cell = entries.getCompound(i);
            var encoded = palette.getCompound(cell.getInt("state"));
            if (!waterDecoration(encoded)) continue;
            var position = localPosition(cell);
            var expected = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), encoded);
            if (!dryDecoration(position, expected)) continue;
            var target = base.offset(position);
            if (!HousingRules.inPlot(home.slot(), plot, target)
                || !level.hasChunkAt(target) || level.getBlockState(target) != expected) continue;
            if (level.setBlock(target, expected.setValue(BlockStateProperties.WATERLOGGED, false), Block.UPDATE_ALL)) dried++;
        }
        return dried;
    }

    private static BlockPos localPosition(CompoundTag block) {
        var coordinates = block.getList("pos", Tag.TAG_INT);
        return new BlockPos(coordinates.getInt(0), coordinates.getInt(1), coordinates.getInt(2));
    }
}
