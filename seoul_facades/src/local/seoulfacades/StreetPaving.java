package local.seoulfacades;

import com.monarchslegacy.entity.street.NetLanes;
import com.monarchslegacy.entity.street.StreetAtlas;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.Parcel;
import com.monarchslegacy.worldgen.city.net.Sample;
import com.monarchslegacy.worldgen.city.net.StreetNet;
import com.monarchslegacy.worldgen.city.net.StreetStyle;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class StreetPaving {
    enum Walk {
        GRANITE(Material.GRANITE), HOSPITAL(Material.LIGHT_GRANITE), BUSINESS(Material.PALE_GRANITE),
        BRICK(Material.BRICK), GRAPHITE(Material.HERRINGBONE);

        final Material material;

        Walk(Material material) {
            this.material = material;
        }
    }

    enum Material {
        ASPHALT(8002), PATCH(8010), WHITE(8033), WHITE_DIAGONAL(8037), YELLOW_DIAGONAL(8042),
        DOUBLE_YELLOW(8104), CROSSING(8107), GRANITE(10493), LIGHT_GRANITE(11526), PALE_GRANITE(11523),
        BRICK(3122), HERRINGBONE(3065), DRAIN(10504), MANHOLE(10514),
        CURB("granite_curb"), WARNING("tactile_warning"), GUIDE("tactile_guide"),
        BORDER("granite_border"), ARROW("road_arrow"),
        RUNNING_PAVERS(10491), SQUARE_PAVERS(10490), PALE_PAVERS(3054), QUAY_EDGE(10499);

        final ResourceLocation id;

        Material(int id) {
            this.id = ResourceLocation.fromNamespaceAndPath("urbanforma_neo", Integer.toString(id));
        }

        Material(String id) {
            this.id = ResourceLocation.fromNamespaceAndPath(SeoulFacades.ID, id);
        }
    }

    private static final int RUN_LENGTH = 16;
    private static final Map<BlockState, Boolean> SOURCES = new ConcurrentHashMap<>();

    private StreetPaving() {}

    static void validate() {
        SeoulFacades.LOGGER.info("SOL-03 pavement: {}/{} full-block materials", Catalog.BLOCKS.size(), Material.values().length);
    }

    static boolean eligible(StreetStyle style, Sample sample, BlockState source) {
        var edge = sample.edge();
        return switch (sample.kind()) {
            case ROAD -> edge == null ? source == style.road()
                : drivable(edge) || pedestrianStreet(edge) && source == style.cobble();
            case BRIDGE -> edge != null && drivable(edge) && source == style.road();
            case SIDEWALK -> source == style.sidewalk() || source == style.sidewalkB();
            case CURB -> source == style.curb();
            default -> false;
        };
    }

    private static boolean drivable(StreetNet.Edge edge) {
        return edge.kind().drivable() && !edge.tunnel();
    }

    private static boolean pedestrianStreet(StreetNet.Edge edge) {
        return edge.kind() == StreetNet.Kind.ALLEY && !edge.tunnel();
    }

    static BlockState surface(Plan plan, CityLayout layout, StreetStyle style, Sample sample,
                              int x, int z, BlockState original, boolean continuous) {
        var edge = sample.edge();
        return switch (sample.kind()) {
            case ROAD -> road(plan, layout, style, sample, x, z, original);
            case BRIDGE -> replace(original, Material.ASPHALT, Direction.NORTH);
            case CURB -> replace(original, Material.CURB, Direction.NORTH);
            case SIDEWALK -> {
                if (plan.vendingSupports.contains(BlockPos.asLong(x, sample.y(), z))) yield original;
                if (edge == null) yield continuous ? original : replace(original, Material.GRANITE, Direction.NORTH);
                var inward = inward(layout.streets().at(edge, sample.along()), x, z);
                var curb = layout.sample(x + inward.getStepX(), z + inward.getStepZ());
                boolean atCurb = curb.kind() == SurfaceKind.CURB && curb.edge() == edge;
                if (atCurb && layout.crosswalk(edge, sample.along())) {
                    yield replace(original, Material.WARNING, inward);
                }
                if (atCurb && nearCrossing(layout, edge, sample.along())) {
                    yield replace(original, Material.GUIDE, inward.getClockWise());
                }
                if (continuous) yield original; // The shared exterior pass chooses the ordinary field and curb.
                var walk = plan.walk(layout, sample, x, z);
                if (atCurb && walk == Walk.BUSINESS) yield replace(original, Material.BORDER, inward);
                yield replace(original, walk.material, inward);
            }
            default -> original;
        };
    }

    private static BlockState road(Plan plan, CityLayout layout, StreetStyle style, Sample sample,
                                   int x, int z, BlockState original) {
        var edge = sample.edge();
        if (edge == null) return replace(original, Material.ASPHALT, Direction.NORTH);
        if (pedestrianStreet(edge)) {
            return replace(original, plan.walk(layout, sample, x, z).material, Direction.NORTH);
        }
        double along = sample.along();
        double offset = sample.offset();
        Vec3 tangent = layout.streets().direction(edge, along);
        Direction axis = cardinal(tangent.x, tangent.z);
        boolean diagonal = isDiagonal(tangent.x, tangent.z);
        if (original == style.centre()) {
            return replace(original, diagonal ? Material.YELLOW_DIAGONAL : Material.DOUBLE_YELLOW,
                diagonal ? diagonalFacing(tangent) : axis);
        }
        if (original == style.marking()) {
            if (layout.crosswalk(edge, along)) return replace(original, Material.CROSSING, axis);
            if (layout.stopLine(edge, along, offset)) {
                return replace(original, Material.CROSSING, axis.getClockWise());
            }
            return replace(original, diagonal ? Material.WHITE_DIAGONAL : Material.WHITE,
                diagonal ? diagonalFacing(tangent) : axis);
        }
        Direction arrow = plan.arrows.get(BlockPos.asLong(x, sample.y(), z));
        if (arrow != null) return replace(original, Material.ARROW, arrow);
        if (!edge.bridge() && !layout.quiet(edge, along) && !diagonal && !layout.crosswalk(edge, along)) {
            int metre = (int) Math.floor(along);
            int phase = Math.floorMod(metre + edge.id(), 71);
            if (phase == 27 && Math.abs(offset) > edge.kind().width / 2.0 - 1.0) {
                return replace(original, Material.DRAIN, axis);
            }
            if (Math.floorMod(metre + edge.id(), 97) == 44 && Math.abs(offset - 1.0) < .45) {
                return replace(original, Material.MANHOLE, axis);
            }
            if (Math.floorMod(metre + edge.id(), 127) == 83 && Math.abs(offset + 2.0) < .45) {
                return replace(original, Material.PATCH, axis);
            }
        }
        return replace(original, Material.ASPHALT, axis);
    }

    private static boolean nearCrossing(CityLayout layout, StreetNet.Edge edge, double along) {
        return layout.crosswalk(edge, along - 6) || layout.crosswalk(edge, along + 6)
            || layout.crosswalk(edge, along - 10) || layout.crosswalk(edge, along + 10);
    }

    private static Direction inward(Vec3 center, int x, int z) {
        return cardinal(center.x - x - .5, center.z - z - .5);
    }

    static Direction cardinal(double x, double z) {
        if (Math.abs(x) > Math.abs(z)) return x > 0 ? Direction.EAST : Direction.WEST;
        return z > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    static boolean isDiagonal(double x, double z) {
        return Math.min(Math.abs(x), Math.abs(z)) > .45;
    }

    private static Direction diagonalFacing(Vec3 tangent) {
        return tangent.x * tangent.z < 0 ? Direction.NORTH : Direction.EAST;
    }

    static BlockState replace(BlockState source, Material material, Direction direction) {
        BlockState candidate = Catalog.BLOCKS.get(material);
        if (candidate == null || !SOURCES.computeIfAbsent(source, StreetPaving::fullCube)
                || !sameMotion(source.getBlock(), candidate.getBlock())) return source;
        return candidate.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
            ? candidate.setValue(BlockStateProperties.HORIZONTAL_FACING, direction) : candidate;
    }

    static boolean fullCube(BlockState state) {
        var level = EmptyBlockGetter.INSTANCE;
        var pos = BlockPos.ZERO;
        return !state.isAir() && !state.hasBlockEntity() && state.getFluidState().isEmpty()
            && state.getLightEmission() == 0 && state.isSolidRender(level, pos)
            && Block.isShapeFullBlock(state.getCollisionShape(level, pos))
            && Block.isShapeFullBlock(state.getShape(level, pos))
            && Block.isShapeFullBlock(state.getBlockSupportShape(level, pos));
    }

    private static boolean sameMotion(Block source, Block target) {
        return source.getFriction() == target.getFriction() && source.getSpeedFactor() == target.getSpeedFactor()
            && source.getJumpFactor() == target.getJumpFactor();
    }

    private static final class Catalog {
        static final Map<Material, BlockState> BLOCKS = load();

        private static Map<Material, BlockState> load() {
            var catalog = new EnumMap<Material, BlockState>(Material.class);
            for (Material material : Material.values()) {
                var block = BuiltInRegistries.BLOCK.getOptional(material.id);
                if (block.isEmpty() || !block.get().getStateDefinition().getPossibleStates().stream()
                        .allMatch(StreetPaving::fullCube)) {
                    SeoulFacades.LOGGER.warn("SOL-03 pavement: {} failed the full-block check", material.id);
                } else {
                    catalog.put(material, block.get().defaultBlockState());
                }
            }
            return Map.copyOf(catalog);
        }
    }

    static Plan plan(CityLayout layout, List<SeoulQuarters.Placed> plots) {
        var frontages = new HashMap<Integer, List<Frontage>>();
        for (var plot : plots) {
            if (!plot.street() || plot.edge() < 0 || plot.shops().size() != 1
                    || FacadeRules.tenant(plot.shops().getFirst()) != FacadeRules.Use.FOOD) continue;
            var edge = layout.streets().edge(plot.edge());
            if (edge == null) continue;
            var point = layout.streets().at(edge, plot.along());
            var direction = layout.streets().direction(edge, plot.along());
            double across = direction.x * (plot.z() + plot.sizeZ() * .5 - point.z)
                - direction.z * (plot.x() + plot.sizeX() * .5 - point.x);
            var list = frontages.computeIfAbsent(plot.edge(), ignored -> new ArrayList<>());
            list.add(new Frontage(across > 0, plot.along(), plot.width() * .5 + 2));
        }
        return new Plan(frontages, arrows(layout), vendingSupports(layout));
    }

    private static Set<Long> vendingSupports(CityLayout layout) {
        var furniture = layout.style().furnitureList();
        var supports = new HashSet<Long>();
        for (var prop : layout.props()) {
            if (prop.type() != CityLayout.Prop.Type.FURNITURE || prop.variant() < 0
                    || prop.variant() >= furniture.size() || !furniture.get(prop.variant()).id().equals("vending")) continue;
            var sample = layout.sample(prop.x(), prop.z());
            if (sample.kind() != SurfaceKind.SIDEWALK || sample.edge() == null
                    || sample.edge().id() != prop.edge()) continue;
            var lateral = prop.toRoad().getClockWise();
            // Stock vending furniture occupies up to three cells across its anchor.
            for (int offset = -1; offset <= 1; offset++) {
                supports.add(BlockPos.asLong(prop.x() + lateral.getStepX() * offset, sample.y(),
                    prop.z() + lateral.getStepZ() * offset));
            }
        }
        return Set.copyOf(supports);
    }

    private static Map<Long, Direction> arrows(CityLayout layout) {
        var lanes = NetLanes.build(NetLanes.plan(layout.streets()), StreetAtlas.leftHand(layout.id()), 0, 0);
        var arrows = new HashMap<Long, Direction>();
        var ambiguous = new HashSet<Long>();
        for (var lane : lanes.lanes()) {
            if (lane.turn) continue;
            for (float distance = 10; distance < lane.length() - 8; distance += 48) {
                var heading = lane.heading(distance);
                if (Math.min(Math.abs(heading[0]), Math.abs(heading[1])) > .2
                        || cardinal(heading[0], heading[1]) != cardinal(lane.heading(distance + 2)[0],
                            lane.heading(distance + 2)[1])) continue;
                int x = (int) Math.floor(lane.x(distance)), z = (int) Math.floor(lane.z(distance));
                var sample = layout.sample(x, z);
                if (sample.kind() != SurfaceKind.ROAD || sample.edge() == null || !drivable(sample.edge())
                        || Math.abs(sample.offset()) < 1 || layout.quiet(sample.edge(), sample.along())) continue;
                long pos = BlockPos.asLong(x, sample.y(), z);
                Direction facing = cardinal(heading[0], heading[1]);
                Direction existing = arrows.putIfAbsent(pos, facing);
                if (existing != null && existing != facing) ambiguous.add(pos);
            }
        }
        ambiguous.forEach(arrows::remove);
        return Map.copyOf(arrows);
    }

    private record Frontage(boolean left, double along, double radius) {}
    private record Run(int edge, boolean left, int index) {}

    static Walk quarter(String label) {
        return switch (label.split("#", 2)[0].toLowerCase(Locale.ROOT)) {
            case "downtown", "gangnam" -> Walk.BUSINESS;
            case "residential" -> Walk.BRICK;
            case "guilds", "hongdae" -> Walk.GRAPHITE;
            default -> Walk.GRANITE;
        };
    }

    static BlockState pedestrianSurface(BlockState source, Walk walk) {
        return replace(source, pedestrianMaterial(walk), Direction.NORTH);
    }

    static Material pedestrianMaterial(Walk walk) {
        return switch (walk) {
            case GRANITE -> Material.RUNNING_PAVERS;
            case HOSPITAL -> Material.SQUARE_PAVERS;
            case BUSINESS -> Material.PALE_PAVERS;
            case BRICK, GRAPHITE -> walk.material;
        };
    }

    static boolean furnitureSupport(Plan plan, int x, int y, int z) {
        return plan.vendingSupports.contains(BlockPos.asLong(x, y, z));
    }

    static final class Plan {
        private final Map<Integer, List<Frontage>> frontages;
        private final Map<Long, Direction> arrows;
        private final Set<Long> vendingSupports;
        private final Map<Run, Walk> walks = new ConcurrentHashMap<>();

        private Plan(Map<Integer, List<Frontage>> frontages, Map<Long, Direction> arrows, Set<Long> vendingSupports) {
            this.frontages = frontages;
            this.arrows = arrows;
            this.vendingSupports = vendingSupports;
        }

        Walk walk(CityLayout layout, Sample sample, int x, int z) {
            var edge = sample.edge();
            Vec3 center = layout.streets().at(edge, sample.along());
            Vec3 direction = layout.streets().direction(edge, sample.along());
            boolean left = !pedestrianStreet(edge)
                && direction.x * (z + .5 - center.z) - direction.z * (x + .5 - center.x) > 0;
            int run = (int) Math.floor(sample.along() / RUN_LENGTH);
            return walks.computeIfAbsent(new Run(edge.id(), left, run), ignored -> select(layout, edge, left, run));
        }

        private Walk select(CityLayout layout, StreetNet.Edge edge, boolean left, int run) {
            double along = Math.min((run + .5) * RUN_LENGTH, layout.streets().length(edge));
            Vec3 center = layout.streets().at(edge, along);
            Vec3 tangent = layout.streets().direction(edge, along);
            double distance = pedestrianStreet(edge) ? 0
                : (edge.kind().width * .5 + edge.kind().sidewalk() + 3) * (left ? 1 : -1);
            int x = (int) Math.floor(center.x - tangent.z * distance);
            int z = (int) Math.floor(center.z + tangent.x * distance);
            for (Parcel parcel : layout.parcels()) {
                var use = FacadeRules.landmark(parcel.key());
                if (use == null || x < parcel.x() - 12 || x >= parcel.x() + parcel.sizeX() + 12
                        || z < parcel.z() - 12 || z >= parcel.z() + parcel.sizeZ() + 12) continue;
                return switch (use) {
                    case HOSPITAL -> Walk.HOSPITAL;
                    case ASSOCIATION -> Walk.BUSINESS;
                    case GUILD -> Walk.GRAPHITE;
                    default -> Walk.GRANITE;
                };
            }
            for (var frontage : frontages.getOrDefault(edge.id(), List.of())) {
                if ((pedestrianStreet(edge) || frontage.left == left)
                        && Math.abs(along - frontage.along) <= frontage.radius + RUN_LENGTH * .5) {
                    return Walk.BRICK;
                }
            }
            return quarter(layout.quarterAt(x, z).orElse(""));
        }
    }
}
