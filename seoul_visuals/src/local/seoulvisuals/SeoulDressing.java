package local.seoulvisuals;

import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public final class SeoulDressing {
    private static final Map<CityLayout, Plan> PLANS = new WeakHashMap<>();
    private static final TagKey<Block> WALLS = tag("facades");
    private static final TagKey<Block> WINDOWS = tag("windows");
    private static final TagKey<Block> PAVING = tag("paving");

    private SeoulDressing() {}

    public static boolean enabled(WorldGenLevel level) {
        return level.getLevel().dimension() == Level.OVERWORLD && SeoulVisuals.DECORATE.get();
    }

    public static void decorate(WorldGenLevel level, CityLayout layout, BoundingBox bounds, ChunkPos chunk,
                                BoundingBox piece) {
        if (!layout.id().equals("seoul")) return;
        Plan plan;
        synchronized (PLANS) {
            plan = PLANS.computeIfAbsent(layout, SeoulDressing::survey);
        }
        var window = new DecorationWindow(level, bounds, chunk, piece);
        for (Facade facade : plan.facades().getOrDefault(chunk.toLong(), List.of())) facade.decorate(window);
        for (StopBoards.Board board : plan.boards().getOrDefault(chunk.toLong(), List.of())) board.place(window);
    }

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(SeoulVisuals.ID, name));
    }

    private static Plan survey(CityLayout layout) {
        Map<Long, List<Facade>> facades = new HashMap<>();
        for (String key : List.of(SeoulKeys.HOSPITAL, SeoulKeys.ASSOCIATION)) {
            layout.parcel(key).ifPresent(parcel -> add(facades, new Facade(parcel.frame(), parcel.y(),
                key.equals(SeoulKeys.HOSPITAL) ? Use.HOSPITAL : Use.ASSOCIATION, 0)));
        }
        for (var building : SeoulQuarters.audit(layout)) {
            var frame = new Frame(building.x(), building.z(), building.sizeX(), building.sizeZ(), building.front());
            int choice = Math.floorMod(Long.hashCode(layout.seed()) + 31 * building.x() + 67 * building.z(), 7);
            Use use = use(building, layout, frame, choice);
            if (use == null || frame.width() < 7 || frame.depth() < 5) continue;
            int ground = layout.groundY(frame.x(frame.width() / 2, frame.depth() / 2),
                frame.z(frame.width() / 2, frame.depth() / 2));
            add(facades, new Facade(frame, ground, use, choice));
        }
        return new Plan(facades, StopBoards.forLayout(layout));
    }

    private static Use use(SeoulQuarters.Placed building, CityLayout layout, Frame frame, int choice) {
        String quarter = layout.islet(building.islet()).map(CityLayout.Islet::quarter).orElse("");
        String type = building.building().split("/", 2)[0];
        if (type.equals("APARTMENT") || type.equals("MODERN_VILLA")
            || type.equals("MIXED_USE") && quarter.startsWith("residential#") && frame.width() >= 12
                && building.shops().stream().noneMatch(s -> s.equalsIgnoreCase("cafe"))) {
            return choice < 5 ? (type.equals("MIXED_USE") ? Use.FLATS : Use.HOME) : null;
        }
        if (!building.street()) return null;
        if (!building.shops().isEmpty()) {
            if (choice < 3 && (type.equals("HONGDAE_STREET") || type.equals("HONGDAE_CLUB"))) return Use.NIGHT;
            if (building.shops().stream().map(s -> s.toLowerCase(Locale.ROOT))
                .anyMatch(s -> s.contains("cafe") || s.contains("coffee"))) return Use.CAFE;
            return choice < 5 ? Use.SHOP : null;
        }
        return null;
    }

    private static void add(Map<Long, List<Facade>> index, Facade facade) {
        Frame frame = facade.frame();
        BlockPos a = facade.point(0, 0, -2);
        BlockPos b = facade.point(frame.width() - 1, 0, frame.depth() - 1);
        for (int z = Math.min(a.getZ(), b.getZ()) >> 4; z <= Math.max(a.getZ(), b.getZ()) >> 4; z++) {
            for (int x = Math.min(a.getX(), b.getX()) >> 4; x <= Math.max(a.getX(), b.getX()) >> 4; x++) {
                index.computeIfAbsent(ChunkPos.asLong(x, z), ignored -> new ArrayList<>()).add(facade);
            }
        }
    }

    private enum Use {
        HOSPITAL, ASSOCIATION, SHOP, CAFE, HOME, FLATS, NIGHT
    }

    private record Plan(Map<Long, List<Facade>> facades, Map<Long, List<StopBoards.Board>> boards) {}

    private record Facade(Frame frame, int ground, Use use, int choice) {
        BlockPos point(int u, int h, int v) {
            return new BlockPos(frame.x(u, v), ground + h, frame.z(u, v));
        }

        void decorate(DecorationWindow window) {
            boolean publicBuilding = use == Use.HOSPITAL || use == Use.ASSOCIATION;
            Direction front = frame.front();
            int middle = frame.width() / 2;
            boolean housing = use == Use.HOME || use == Use.FLATS;
            int reach = publicBuilding ? 9 : housing ? 12 : 5;
            for (int u = Math.max(1, middle - reach); u < Math.min(frame.width() - 1, middle + reach + 1); u++) {
                int offset = u - middle;
                decorateColumn(window, front, u, offset, publicBuilding);
                if (housing || publicBuilding || use == Use.CAFE) {
                    if (Math.floorMod(u + choice, publicBuilding || housing ? 4 : 3) == 0) blinds(window, front, u);
                }
            }
        }

        private void decorateColumn(DecorationWindow window, Direction front, int u, int offset,
                                    boolean publicBuilding) {
            int distance = Math.abs(offset);
            if (publicBuilding) {
                if (distance == 2 || distance == 6) wall(window, front, u, 3, 5, SeoulVisuals.ENTRY.get());
                if (distance == 8 || distance == 9) wall(window, front, u, 1, 2, SeoulVisuals.CERAMIC.get());
                if (distance == 5 || distance == 7) wallSign(window, front, u, use == Use.HOSPITAL ? "hospital" : "association");
                if (distance <= 2 && use == Use.HOSPITAL) tactile(window, front, u);
                return;
            }
            if (use == Use.HOME) {
                if (distance == 2 || distance == 5) wall(window, front, u, 3, 5, SeoulVisuals.ENTRY.get());
                if (distance == 2) wall(window, front, u, 1, 2, SeoulVisuals.INTERCOM.get());
                if (distance == 4 || distance == 7) wall(window, front, u, 1, 2, SeoulVisuals.PLANTER.get());
                return;
            }
            if (use == Use.FLATS) {
                if (distance == 4 || distance == 7) wall(window, front, u, 4, 6, SeoulVisuals.PLANTER.get());
                return;
            }
            if (distance <= 2) wall(window, front, u, 5, 5, SeoulVisuals.CANOPY.get());
            if (distance == 4) wall(window, front, u, 1, 2, SeoulVisuals.RIBBED.get());
            if (offset == -3) wall(window, front, u, 3, 5, SeoulVisuals.ENTRY.get());
            if (offset == 3 && use == Use.CAFE) {
                wall(window, front, u, 1, 2, SeoulVisuals.MENU.get());
            }
            if (offset == -3 && use == Use.CAFE) wallSign(window, front, u, "cafe");
            if (offset == 5 && (use == Use.NIGHT || choice == 0)) {
                wall(window, front, u, 3, 5, SeoulVisuals.BLADE.get());
            }
        }

        private void wall(DecorationWindow window, Direction front, int u, int low, int high, DetailBlock detail) {
            BlockPos face = solidFace(window, front, u, low, high);
            if (face != null) window.mount(detail, face.relative(front), front);
        }

        private BlockPos solidFace(DecorationWindow window, Direction front, int u, int low, int high) {
            int depth = facadeDepth();
            for (int v = 0; v <= depth; v++) {
                for (int h = low; h <= high; h++) {
                    BlockPos face = point(u, h, v);
                    BlockPos out = face.relative(front);
                    if (window.at(face).is(WALLS) && window.empty(out) && window.empty(out.relative(front))) return face;
                }
            }
            return null;
        }

        private void wallSign(DecorationWindow window, Direction front, int u, String name) {
            BlockPos face = solidFace(window, front, u, 2, 3);
            if (face == null) return;
            Component label = Component.translatable("sign.seoulvisuals." + name);
            Component purpose = Component.translatable("sign.seoulvisuals." + (name.equals("cafe") ? "counter" : "entry"));
            window.sign(Blocks.BIRCH_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, front),
                face.relative(front), face, label, purpose);
        }

        private void tactile(DecorationWindow window, Direction front, int u) {
            for (int v = 0; v <= 12; v++) {
                BlockPos door = point(u, 1, v);
                var state = window.at(door);
                if (!(state.getBlock() instanceof DoorBlock) || state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
                BlockPos outside = door.relative(front);
                if (window.at(outside.below()).is(PAVING) && window.empty(outside.above())) {
                    window.mount(SeoulVisuals.TACTILE.get(), outside, front.getOpposite());
                }
                return;
            }
            BlockPos landing = point(u, 1, 6);
            if (window.at(landing.below()).is(PAVING) && window.empty(landing.above())
                && window.empty(landing.relative(front)) && window.empty(landing.relative(front.getOpposite()))) {
                window.mount(SeoulVisuals.TACTILE.get(), landing, front.getOpposite());
            }
        }

        private int facadeDepth() {
            return Math.min(frame.depth() - 1, switch (use) {
                case HOSPITAL, ASSOCIATION, HOME -> 12;
                default -> 5;
            });
        }

        private void blinds(DecorationWindow window, Direction front, int u) {
            int depth = Math.min(facadeDepth(), frame.depth() - 2);
            boolean housing = use == Use.HOME || use == Use.FLATS;
            for (int h = housing ? 4 : 1; h <= (housing ? 32 : 12); h++) {
                for (int v = 0; v <= depth; v++) {
                    BlockPos glass = point(u, h, v);
                    if (!window.at(glass).is(WINDOWS) || !window.empty(glass.relative(front))) continue;
                    BlockPos interior = glass.relative(front.getOpposite());
                    if (window.mount(SeoulVisuals.BLIND.get(), interior, front)) h += 2;
                    break;
                }
            }
        }
    }
}
