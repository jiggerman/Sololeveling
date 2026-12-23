package local.seoulfacades;

import com.monarchslegacy.worldgen.city.Canvas;
import com.monarchslegacy.worldgen.city.Frame;
import com.monarchslegacy.worldgen.city.net.BlockFiller;
import com.monarchslegacy.worldgen.city.net.CityLayout;
import com.monarchslegacy.worldgen.city.net.Parcel;
import com.monarchslegacy.worldgen.city.net.Sample;
import com.monarchslegacy.worldgen.city.net.StreetStyle;
import com.monarchslegacy.worldgen.city.net.SurfaceKind;
import com.monarchslegacy.worldgen.city.seoul.SeoulKeys;
import com.monarchslegacy.worldgen.city.seoul.fill.SeoulQuarters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import static local.seoulfacades.FacadeRules.Face;
import static local.seoulfacades.FacadeRules.Role;
import static local.seoulfacades.FacadeRules.Style;
import static local.seoulfacades.FacadeRules.Use;

public final class FacadePaint {
    private static final ThreadLocal<Pass> CURRENT = new ThreadLocal<>();
    private static final Map<CityLayout, QuarterPlan> QUARTERS = new WeakHashMap<>();
    private static final boolean AUDIT = Boolean.getBoolean("seoulfacades.audit");
    private static final String STOCK = "chests/city/stock/";

    private FacadePaint() {}

    public static void paint(WorldGenLevel level, BoundingBox bounds, BoundingBox piece,
                             ChunkPos chunk, int design, Runnable paint) {
        int version = SeoulFacades.rulesVersion(level.getLevel());
        if (design != 3 || version == 0) {
            paint.run();
            return;
        }
        var previous = CURRENT.get();
        CURRENT.set(new Pass(level.getSeed(), level.getMinBuildHeight(), level.getMaxBuildHeight(),
            chunk, bounds, piece, version));
        try {
            paint.run();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static BlockState roadSurface(CityLayout layout, StreetStyle style, Sample sample, int x, int z,
                                         BlockState original) {
        var pass = CURRENT.get();
        if (pass == null || !pass.paving || !"seoul".equals(layout.id())
                || !pass.contains(x, sample.y(), z)) return original;
        if (pass.outdoor && OutdoorPaving.streetGround(style, sample, original)) {
            if (sample.kind() == SurfaceKind.SIDEWALK) {
                if (pass.streets == null) pass.streets = quarters(layout).streets(layout);
                if (StreetPaving.furnitureSupport(pass.streets, x, sample.y(), z)) return original;
                BlockState tactile = StreetPaving.surface(pass.streets, layout, style, sample, x, z, original, true);
                if (tactile != original) {
                    if (AUDIT) auditSurface(pass, "SIDEWALK", x, sample.y(), z, original, tactile);
                    return tactile;
                }
            }
            return continuousGround(pass, layout, sample, sample.kind().name(), x, z, original);
        }
        if (pass.outdoor && sample.kind() == SurfaceKind.FILLER && sample.fillerId() != null
                && OutdoorPaving.stonePaving(original)
                && OutdoorPaving.openGround(layout, sample.fillerId(), x, sample.y(), z,
                    quarters(layout).plotsByIslet.getOrDefault(sample.fillerId(), List.of()))) {
            return continuousGround(pass, layout, sample, "COURTYARD/BASE", x, z, original);
        }
        if (!StreetPaving.eligible(style, sample, original)) return original;
        if (pass.streets == null) pass.streets = quarters(layout).streets(layout);
        BlockState state = StreetPaving.surface(pass.streets, layout, style, sample, x, z, original, false);
        if (AUDIT && state != original) {
            String role = sample.kind() + (sample.edge() == null ? "" : "/" + sample.edge().kind());
            auditSurface(pass, role, x, sample.y(), z, original, state);
        }
        return state;
    }

    public static BlockState outdoorGround(BlockFiller.Ctx context, boolean plaza, int x, int y, int z,
                                           BlockState original) {
        var pass = CURRENT.get();
        if (pass == null || !pass.outdoor || !pass.contains(x, y, z) || !context.inWindow(x, z)
                || !OutdoorPaving.stonePaving(original)) return original;
        var layout = context.layout();
        if (!"seoul".equals(layout.id())) return original;
        var buildings = plaza ? List.<SeoulQuarters.Placed>of()
            : quarters(layout).plotsByIslet.getOrDefault(context.id(), List.of());
        if (!OutdoorPaving.openGround(layout, context.id(), x, y, z, buildings)) return original;
        return continuousGround(pass, layout, layout.sample(x, z), plaza ? "PLAZA/ISLET" : "COURTYARD",
            x, z, original);
    }

    private static BlockState continuousGround(Pass pass, CityLayout layout, Sample sample, String role,
                                               int x, int z, BlockState original) {
        var district = layout.quarterAt(x, z).orElse("");
        var material = OutdoorPaving.material(layout::sample, sample, x, z, OutdoorPaving.palette(district));
        BlockState state = StreetPaving.replace(original, material, Direction.NORTH);
        if (AUDIT && state != original) auditSurface(pass, role, x, sample.y(), z, original, state);
        return state;
    }

    private static BlockState outdoorSurface(Pass pass, String role, StreetPaving.Walk walk,
                                              int x, int y, int z, BlockState original) {
        var state = StreetPaving.pedestrianSurface(original, walk);
        if (AUDIT && state != original) auditSurface(pass, role, x, y, z, original, state);
        return state;
    }

    private static void auditSurface(Pass pass, String role, int x, int y, int z, BlockState from, BlockState to) {
        System.out.printf("SEOUL_PAVING\t%d\t%s\t%d,%d,%d\t%s\t%s%n", pass.seed, role, x, y, z, from, to);
    }

    public static void parcel(CityLayout layout, Canvas canvas, Frame frame, Runnable emit) {
        var pass = CURRENT.get();
        if (pass == null) {
            emit.run();
            return;
        }
        int x = Math.min(frame.x(0, 0), frame.x(frame.width() - 1, frame.depth() - 1));
        int z = Math.min(frame.z(0, 0), frame.z(frame.width() - 1, frame.depth() - 1));
        Building building = null;
        for (Parcel parcel : layout.parcels()) {
            if (parcel.x() != x || parcel.z() != z || parcel.front() != frame.front()
                    || parcel.width() != frame.width() || parcel.depth() != frame.depth()) continue;
            if (pass.outdoor && "seoul".equals(layout.id()) && SeoulKeys.ASSOCIATION_PLAZA.equals(parcel.key())) {
                var previous = pass.associationPlaza;
                pass.associationPlaza = canvas;
                try {
                    emit.run();
                } finally {
                    pass.associationPlaza = previous;
                }
                return;
            }
            Use use = FacadeRules.landmark(parcel.key());
            if (use != null) building = new Building(parcel.key(), parcel.key(), use, x, z, List.of());
            break;
        }
        emit(pass, building, canvas, emit);
    }

    public static void quarter(CityLayout layout, String islet, Canvas canvas,
                               int x, int z, Direction front, Runnable emit) {
        var pass = CURRENT.get();
        if (pass == null) {
            emit.run();
            return;
        }
        emit(pass, quarters(layout).buildings.get(new Plot(islet, x, z, front)), canvas, emit);
    }

    private static QuarterPlan quarters(CityLayout layout) {
        synchronized (QUARTERS) {
            return QUARTERS.computeIfAbsent(layout, FacadePaint::survey);
        }
    }

    private static QuarterPlan survey(CityLayout layout) {
        var plots = List.copyOf(SeoulQuarters.audit(layout));
        var buildings = new HashMap<Plot, Building>();
        var plotsByIslet = new HashMap<String, List<SeoulQuarters.Placed>>();
        for (var placed : plots) {
            plotsByIslet.computeIfAbsent(placed.islet(), ignored -> new ArrayList<>()).add(placed);
            String type = placed.building().split("/", 2)[0];
            String quarter = layout.islet(placed.islet()).map(CityLayout.Islet::quarter).orElse("");
            Use use = FacadeRules.building(type, quarter);
            if (use == null) continue;
            String key = placed.islet() + "/" + placed.x() + "/" + placed.z();
            var plot = new Plot(placed.islet(), placed.x(), placed.z(), placed.front());
            buildings.put(plot, new Building(key, type, use, placed.x(), placed.z(), placed.shops()));
        }
        plotsByIslet.replaceAll((islet, entries) -> List.copyOf(entries));
        return new QuarterPlan(Map.copyOf(buildings), plots, Map.copyOf(plotsByIslet));
    }

    private static void emit(Pass pass, Building building, Canvas canvas, Runnable emit) {
        if (building == null) {
            emit.run();
            return;
        }
        var previous = pass.facade;
        pass.facade = new Facade(canvas, building, FacadeRules.variant(pass.seed, building.x, building.z),
            tenants(building, canvas));
        try {
            emit.run();
        } finally {
            pass.facade = previous;
        }
    }

    public static void column(Canvas canvas, int u, int v, Canvas.CellVisitor visitor,
                              Frame frame, int originX, int originZ, int baseY) {
        var pass = CURRENT.get();
        if (pass != null && pass.associationPlaza == canvas) {
            int x = originX + frame.x(u, v), z = originZ + frame.z(u, v);
            canvas.column(u, v, (localX, y, localZ, source) -> {
                BlockState target = source;
                if (pass.contains(x, baseY + y, z)
                        && OutdoorPaving.associationPath(SeoulKeys.ASSOCIATION_PLAZA, canvas, localX, y, localZ, source)) {
                    target = outdoorSurface(pass, "PLAZA/ASSOCIATION", StreetPaving.Walk.BUSINESS,
                        x, baseY + y, z, source);
                }
                visitor.visit(localX, y, localZ, target);
            });
            return;
        }
        if (pass == null || pass.facade == null || pass.facade.canvas != canvas || !pass.facade.nearEdge(u, v)) {
            canvas.column(u, v, visitor);
            return;
        }
        int x = originX + frame.x(u, v);
        int z = originZ + frame.z(u, v);
        if ((x >> 4) != pass.chunk.x || (z >> 4) != pass.chunk.z) {
            canvas.column(u, v, visitor);
            return;
        }
        var pos = new BlockPos.MutableBlockPos();
        Facade facade = pass.facade;
        canvas.column(u, v, (localX, y, localZ, source) -> {
            int worldY = baseY + y;
            BlockState target = source;
            if (worldY >= pass.minY && worldY < pass.maxY && pass.clip.isInside(pos.set(x, worldY, z))
                    && pass.piece.isInside(pos)) {
                target = facade.replace(pass.seed, frame, localX, y, localZ, pos, source);
            }
            visitor.visit(localX, y, localZ, target);
        });
    }

    static Face exterior(Canvas canvas, int u, int y, int v, int inset) {
        // Inspect the untouched building buffer, including the part in neighbouring chunks.
        // A corner belongs to the front, then to either side, then to the back.
        if (v <= inset && exposed(canvas, u, y, v, 0, -1)) return Face.FRONT;
        if (u <= inset && exposed(canvas, u, y, v, -1, 0)) return Face.LEFT;
        if (canvas.width - 1 - u <= inset && exposed(canvas, u, y, v, 1, 0)) return Face.RIGHT;
        if (canvas.depth - 1 - v <= inset && exposed(canvas, u, y, v, 0, 1)) return Face.BACK;
        return null;
    }

    private static boolean exposed(Canvas canvas, int u, int y, int v, int du, int dv) {
        if (!surface(canvas.get(u, y - 1, v)) && !surface(canvas.get(u, y + 1, v))) return false;
        for (u += du, v += dv; canvas.inside(u, y, v); u += du, v += dv) {
            BlockState block = canvas.get(u, y, v);
            if (block != null && !block.isAir()) return false;
        }
        return true;
    }

    private static boolean surface(BlockState state) {
        return FacadePalette.wall(state, true) || FacadePalette.window(state);
    }

    private record Plot(String islet, int x, int z, Direction front) {}
    private record Building(String key, String type, Use use, int x, int z, List<String> shops) {}

    private static final class QuarterPlan {
        final Map<Plot, Building> buildings;
        final List<SeoulQuarters.Placed> plots;
        final Map<String, List<SeoulQuarters.Placed>> plotsByIslet;
        private StreetPaving.Plan streets;

        QuarterPlan(Map<Plot, Building> buildings, List<SeoulQuarters.Placed> plots,
                    Map<String, List<SeoulQuarters.Placed>> plotsByIslet) {
            this.buildings = buildings;
            this.plots = plots;
            this.plotsByIslet = plotsByIslet;
        }

        synchronized StreetPaving.Plan streets(CityLayout layout) {
            if (streets == null) streets = StreetPaving.plan(layout, plots);
            return streets;
        }
    }

    private record Tenants(Use left, Use right, boolean divided, int split) {
        Use useAt(int u, Face face, int h, Use fallback) {
            if (h > 4 || face != Face.FRONT) return fallback;
            Use shop = divided && u > split ? right : left;
            return shop == null ? fallback : shop;
        }
    }

    private static Tenants tenants(Building building, Canvas canvas) {
        if (building.use == Use.RETAIL && building.shops.size() == 1) {
            return new Tenants(FacadeRules.tenant(building.shops.getFirst()), null, false, 0);
        }
        if (building.use != Use.MIXED && building.use != Use.RETAIL) return new Tenants(null, null, false, 0);
        // MixedUseBuilder reserves its core beside the shop and can put a wall between two shop rooms.
        // Use the room's stock marker to identify each tenant in the same immutable buffer.
        int split = canvas.width / 2 + 1;
        Use left = null;
        Use right = null;
        boolean hasLeft = false;
        boolean hasRight = false;
        for (var loot : canvas.loot().entrySet()) {
            int[] p = loot.getKey();
            var id = loot.getValue();
            if (p[1] + canvas.base() < 1 || p[1] + canvas.base() > 4
                    || !id.getNamespace().equals("monarchslegacy") || !id.getPath().startsWith(STOCK)) continue;
            Use shop = FacadeRules.tenant(id.getPath().substring(STOCK.length()));
            if (p[0] < split) {
                left = hasLeft && left != shop ? null : shop;
                hasLeft = true;
            } else if (p[0] > split) {
                right = hasRight && right != shop ? null : shop;
                hasRight = true;
            }
        }
        if (building.use == Use.RETAIL && building.shops.size() > 1) return new Tenants(null, null, false, 0);
        if (hasLeft && hasRight) return new Tenants(left, right, true, split);
        return new Tenants(hasLeft ? left : right, null, false, split);
    }

    private record Facade(Canvas canvas, Building building, int variation, Tenants tenants) {
        private int inset() {
            return switch (building.use) {
                case ASSOCIATION, HOSPITAL, GUILD, MALL, OFFICE -> 12;
                default -> 4;
            };
        }

        boolean nearEdge(int u, int v) {
            int margin = inset();
            return u <= margin || v <= margin || canvas.width - 1 - u <= margin || canvas.depth - 1 - v <= margin;
        }

        BlockState replace(long seed, Frame frame, int u, int y, int v, BlockPos pos, BlockState source) {
            int h = y + canvas.base();
            if (h < 1 || y >= canvas.height - 1) return source;
            boolean window = FacadePalette.window(source);
            if (!window && !FacadePalette.wall(source, h > 6)) return source;
            Face face = exterior(canvas, u, y, v, inset());
            if (face == null) return source;
            if (face == Face.FRONT && h <= 4 && tenants.divided && u == tenants.split) return source;
            Use use = tenants.useAt(u, face, h, building.use);
            Style style = FacadeRules.style(use, h, variation);
            boolean end = face == Face.FRONT || face == Face.BACK;
            Role role = FacadeRules.role(use, face, h, end ? u : v, end ? canvas.width : canvas.depth, window);
            if (role == Role.WALL && FacadePalette.window(canvas.get(u, y - 1, v))) role = Role.BELT;
            var material = window ? FacadePalette.glass(use, role, source.getBlock() instanceof IronBarsBlock)
                : FacadePalette.wall(use, style, role, variation);
            var target = FacadePalette.replacement(source, material);
            if (AUDIT) {
                System.out.printf("SEOUL_FACADE\t%d\tminecraft:overworld\t3\t%s\t%s\t%s\t%s\t%s\t%s\t%s,%s,%s\t%s\t%s\t%s%n",
                    seed, building.key, building.type, frame.front(), style, face, role, pos.getX(), pos.getY(), pos.getZ(),
                    source.rotate(frame.rotation()), target.rotate(frame.rotation()),
                    target == source ? "unresolved" : "applied");
            }
            return target;
        }
    }

    private static final class Pass {
        final long seed;
        final int minY;
        final int maxY;
        final ChunkPos chunk;
        final BoundingBox clip;
        final BoundingBox piece;
        final boolean paving;
        final boolean outdoor;
        StreetPaving.Plan streets;
        Facade facade;
        Canvas associationPlaza;

        Pass(long seed, int minY, int maxY, ChunkPos chunk, BoundingBox clip, BoundingBox piece, int version) {
            this.seed = seed;
            this.minY = minY;
            this.maxY = maxY;
            this.chunk = chunk;
            this.clip = clip;
            this.piece = piece;
            this.paving = SeoulFacades.pavingEnabled(version);
            this.outdoor = SeoulFacades.outdoorEnabled(version);
        }

        boolean contains(int x, int y, int z) {
            return (x >> 4) == chunk.x && (z >> 4) == chunk.z && y >= minY && y < maxY
                && clip.isInside(x, y, z) && piece.isInside(x, y, z);
        }
    }
}
