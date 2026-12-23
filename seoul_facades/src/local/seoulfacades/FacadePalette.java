package local.seoulfacades;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.EAST;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.NORTH;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.SOUTH;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.WEST;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;

final class FacadePalette {
    enum Form { WALL, GLASS, PANE }

    enum Material {
        WHITE_PANEL("urbanforma_neo:4016"), GRAY_PANEL("urbanforma_neo:4017"),
        LIMESTONE("urbanforma_neo:3007"), PLASTER("urbanforma_neo:4000"),
        BRICK("urbanforma_neo:4015"), ALUMINUM("urbanforma_neo:5039"),
        SILVER("urbanforma_neo:5000"), METAL("urbanforma_neo:5008"),
        RIBBED("urbanforma_neo:11558"), BRONZE("urbanforma_neo:5018"), DARK_STONE("urbanforma_neo:3056"),
        CONCRETE("chipped:smooth_light_gray_concrete"), GRID("chipped:grid_light_gray_concrete"),
        GRAY_CONCRETE("chipped:smooth_gray_concrete"), BLACK_CONCRETE("chipped:grid_black_concrete"),
        SMALL_BRICKS("chipped:small_bricks_bricks"), OFFSET_BRICKS("chipped:offset_bricks_bricks"),
        SOLDIER_BRICKS("chipped:vertical_cut_bricks"),
        GRANITE("monarchslegacy:campus_granite"), DARK_GRANITE("monarchslegacy:campus_granite_dark"),
        DARK_BRICK("monarchslegacy:campus_brick_dark"),
        CLEAR("clear_glass", Form.GLASS), CLEAR_PANE("clear_glass_pane", Form.PANE),
        LIGHT_BLUE("borderless_glass_light_blue", Form.GLASS), LIGHT_BLUE_PANE("borderless_glass_light_blue_pane", Form.PANE),
        CYAN("borderless_glass_cyan", Form.GLASS), CYAN_PANE("borderless_glass_cyan_pane", Form.PANE),
        LIGHT_GRAY("borderless_glass_light_gray", Form.GLASS), LIGHT_GRAY_PANE("borderless_glass_light_gray_pane", Form.PANE),
        SMOKE("borderless_glass_gray", Form.GLASS), SMOKE_PANE("borderless_glass_gray_pane", Form.PANE);

        final ResourceLocation id;
        final Form form;

        Material(String id) {
            this.id = ResourceLocation.parse(id);
            this.form = Form.WALL;
        }

        Material(String path, Form form) {
            this.id = ResourceLocation.fromNamespaceAndPath("connectedglass", path);
            this.form = form;
        }
    }

    private static final Set<Block> WINDOW = Set.of(Blocks.GLASS, Blocks.GLASS_PANE,
        Blocks.WHITE_STAINED_GLASS, Blocks.WHITE_STAINED_GLASS_PANE,
        Blocks.LIGHT_GRAY_STAINED_GLASS, Blocks.LIGHT_GRAY_STAINED_GLASS_PANE,
        Blocks.GRAY_STAINED_GLASS, Blocks.GRAY_STAINED_GLASS_PANE,
        Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE,
        Blocks.CYAN_STAINED_GLASS, Blocks.CYAN_STAINED_GLASS_PANE, Blocks.BROWN_STAINED_GLASS_PANE);
    // These are also the source walls recognised by SOL-02's facade survey.
    private static final Set<Block> WALL = Set.of(Blocks.WHITE_CONCRETE, Blocks.LIGHT_GRAY_CONCRETE,
        Blocks.GRAY_CONCRETE, Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.SMOOTH_QUARTZ,
        Blocks.QUARTZ_BLOCK, Blocks.SMOOTH_STONE, Blocks.POLISHED_ANDESITE, Blocks.POLISHED_DIORITE,
        Blocks.POLISHED_GRANITE, Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.DEEPSLATE_BRICKS,
        Blocks.POLISHED_DEEPSLATE, Blocks.SMOOTH_SANDSTONE, Blocks.CALCITE);
    private static final Set<Block> DARK_WALL = Set.of(Blocks.BLACK_CONCRETE, Blocks.BLACK_TERRACOTTA,
        Blocks.GRAY_TERRACOTTA, Blocks.DEEPSLATE_TILES, Blocks.POLISHED_BLACKSTONE,
        Blocks.POLISHED_BLACKSTONE_BRICKS);
    private static final List<?> PANE_PROPERTIES = List.of(NORTH, EAST, SOUTH, WEST, WATERLOGGED);

    private FacadePalette() {}

    static void validate() {
        Catalog.STATES.size();
    }

    static boolean window(BlockState state) {
        return state != null && WINDOW.contains(state.getBlock());
    }

    static boolean wall(BlockState state, boolean acceptDark) {
        return state != null && (WALL.contains(state.getBlock()) || acceptDark && DARK_WALL.contains(state.getBlock()));
    }

    static BlockState replacement(BlockState source, Material material) {
        BlockState target = Catalog.STATES.get(material);
        if (target == null) return source;
        if (material.form == Form.PANE) {
            if (!isPane(source)) return source;
            return target.setValue(NORTH, source.getValue(NORTH)).setValue(EAST, source.getValue(EAST))
                .setValue(SOUTH, source.getValue(SOUTH)).setValue(WEST, source.getValue(WEST))
                .setValue(WATERLOGGED, source.getValue(WATERLOGGED));
        }
        return target;
    }

    static Material glass(FacadeRules.Use use, FacadeRules.Role role, boolean pane) {
        if (role == FacadeRules.Role.STOREFRONT) return pane ? Material.CLEAR_PANE : Material.CLEAR;
        return switch (use) {
            case HOSPITAL -> pane ? Material.LIGHT_BLUE_PANE : Material.LIGHT_BLUE;
            case ASSOCIATION, OFFICE -> pane ? Material.CYAN_PANE : Material.CYAN;
            case GUILD, PREMIUM -> pane ? Material.SMOKE_PANE : Material.SMOKE;
            case GEAR, FOOD, RETAIL, MALL -> pane ? Material.CLEAR_PANE : Material.CLEAR;
            default -> pane ? Material.LIGHT_GRAY_PANE : Material.LIGHT_GRAY;
        };
    }

    static Material wall(FacadeRules.Use use, FacadeRules.Style style, FacadeRules.Role role, int variation) {
        return switch (style) {
            case STONE -> switch (role) {
                case BASE -> Material.GRANITE;
                case BELT -> Material.CONCRETE;
                case PIER -> variation == 1 ? Material.GRID : Material.GRAY_PANEL;
                case ENTRY -> use == FacadeRules.Use.HOSPITAL ? Material.ALUMINUM : Material.LIMESTONE;
                default -> use == FacadeRules.Use.HOSPITAL ? Material.WHITE_PANEL
                    : variation == 0 ? Material.PLASTER : Material.LIMESTONE;
            };
            case GLASS -> switch (role) {
                case BASE -> Material.DARK_GRANITE;
                case BELT -> Material.BLACK_CONCRETE;
                case PIER -> Material.ALUMINUM;
                case ENTRY -> Material.SILVER;
                default -> Material.METAL;
            };
            case BRICK -> switch (role) {
                case BASE -> Material.DARK_BRICK;
                case BELT -> Material.SOLDIER_BRICKS;
                case PIER -> Material.LIMESTONE;
                case ENTRY -> Material.LIMESTONE;
                default -> switch (variation) {
                    case 0 -> Material.OFFSET_BRICKS;
                    case 1 -> Material.SMALL_BRICKS;
                    default -> Material.BRICK;
                };
            };
            case METAL -> switch (role) {
                case BASE -> Material.DARK_STONE;
                case BELT -> Material.GRAY_CONCRETE;
                case PIER -> Material.RIBBED;
                case ENTRY -> Material.BRONZE;
                default -> Material.METAL;
            };
        };
    }

    static BlockState resolve(ResourceLocation id, Form form) {
        var registry = BuiltInRegistries.BLOCK;
        if (!registry.containsKey(id)) return null;
        BlockState state = registry.get(id).defaultBlockState();
        return state.isAir() || state.hasBlockEntity() || !validShape(state, form) ? null : state;
    }

    static boolean validShape(BlockState state, Form form) {
        var level = EmptyBlockGetter.INSTANCE;
        var pos = BlockPos.ZERO;
        if (form == Form.PANE) {
            if (!isPane(state)) return false;
            for (BlockState variant : state.getBlock().getStateDefinition().getPossibleStates()) {
                var vanilla = Blocks.GLASS_PANE.defaultBlockState()
                    .setValue(NORTH, variant.getValue(NORTH)).setValue(EAST, variant.getValue(EAST))
                    .setValue(SOUTH, variant.getValue(SOUTH)).setValue(WEST, variant.getValue(WEST))
                    .setValue(WATERLOGGED, variant.getValue(WATERLOGGED));
                if (Shapes.joinIsNotEmpty(vanilla.getCollisionShape(level, pos),
                        variant.getCollisionShape(level, pos), BooleanOp.NOT_SAME)) return false;
            }
            return true;
        }
        if (!state.getProperties().isEmpty() || !Block.isShapeFullBlock(state.getCollisionShape(level, pos))
                || !state.getFluidState().isEmpty() || state.getLightEmission() != 0) return false;
        if (form == Form.GLASS) {
            return state.getLightBlock(level, pos) == 0 && state.propagatesSkylightDown(level, pos);
        }
        for (Direction side : Direction.values()) {
            if (!state.isFaceSturdy(level, pos, side, SupportType.FULL)) return false;
        }
        return state.isSolidRender(level, pos);
    }

    private static boolean isPane(BlockState state) {
        return state.getBlock() instanceof IronBarsBlock && state.getProperties().size() == PANE_PROPERTIES.size()
            && state.getProperties().containsAll(PANE_PROPERTIES);
    }

    private static final class Catalog {
        static final Map<Material, BlockState> STATES = load();

        private static Map<Material, BlockState> load() {
            var entries = new EnumMap<Material, BlockState>(Material.class);
            for (Material material : Material.values()) {
                BlockState state = resolve(material.id, material.form);
                if (state == null) {
                    SeoulFacades.LOGGER.warn("SOL-03: {} отсутствует в реестре или не подходит для {}. Исходный блок сохранится.",
                        material.id, material.form);
                } else {
                    entries.put(material, state);
                }
            }
            return Map.copyOf(entries);
        }
    }
}
