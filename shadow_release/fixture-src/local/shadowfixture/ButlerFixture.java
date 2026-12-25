package local.shadowfixture;

import com.monarchslegacy.core.economy.Won;
import com.monarchslegacy.core.economy.WonService;
import com.monarchslegacy.core.housing.HousingService;
import com.monarchslegacy.core.housing.ResidenceButler;
import com.monarchslegacy.core.housing.ResidenceData;
import com.monarchslegacy.entity.HunterEntity;
import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import local.shadowrelease.client.housing.ButlerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import static local.shadowrelease.housing.ButlerProtocol.*;

/** Drives the menu and the registered payload channel with a disposable local player. */
final class ButlerFixture {
    private static final String LONG_NAME =
        "Зачарованный меч берегового дозорного с очень длинным памятным названием";
    private static final int[][] SIZES = {{1280, 720, 2}, {1280, 720, 3},
        {1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}};

    private final Minecraft client = Minecraft.getInstance();
    private boolean started;
    private int tick;
    private int step;
    private BlockPos chest;
    private BlockPos post;
    private BlockPos far;
    private int unloadingChecks;
    private int npc;
    private CompletableFuture<Void> pending;

    void tick(ClientTickEvent.Post event) {
        if (!java.nio.file.Files.isRegularFile(java.nio.file.Path.of("shadow-test-profile"))) return;
        if (!started && client.screen instanceof TitleScreen title) {
            started = true;
            client.options.pauseOnLostFocus = false;
            HousingFixture.flat(client, title, "ButlerTest");
        }
        if (client.player == null || client.getSingleplayerServer() == null) return;
        if (pending != null && !pending.isDone()) return;
        if (pending != null) pending.join();
        if (++tick < (step == 0 ? 85 : 13)) return;
        tick = 0;

        switch (step++) {
            case 0 -> server(this::setup);
            case 1 -> open();
            case 2 -> press("repair");
            case 3 -> {
                require(view().page() == Page.REPAIR && view().rows().size() >= 12, "repair list");
                selectRepair(false);
            }
            case 4 -> {
                expect(Result.FUNDS);
                server(p -> {
                    checkRepair(p, 15, 15, 1000);
                    WonService.account(p).set(200_000);
                });
            }
            case 5 -> send(Action.REPAIR);
            case 6 -> selectRepair(true);
            case 7 -> {
                expect(Result.REPAIRED);
                server(p -> checkRepair(p, 0, 15, 197_000));
            }
            case 8 -> send(Action.SALE);
            case 9 -> {
                require(view().rows().isEmpty() && view().containers() >= 2, "empty inventory");
                server(this::fill);
            }
            case 10 -> send(Action.SALE);
            case 11 -> {
                require(view().rows().size() == 13 && view().excluded() == 3, "double chest and protected stacks");
                require(view().rows().stream().anyMatch(row -> row.position().equals(chest))
                    && view().rows().stream().anyMatch(row -> row.position().equals(chest.east())), "physical sources");
                transact(0, List.of(row(Items.ROTTEN_FLESH, 1)), false);
            }
            case 12 -> {
                expect(Result.ZERO);
                server(p -> {
                    assertSaleState(p, 8, 5, 197_000);
                    var a = box(p, chest);
                    a.setItem(8, a.getItem(8).copy());
                });
            }
            case 13 -> transact(10_000, basket(), false);
            case 14 -> {
                expect(Result.CHANGED);
                server(p -> {
                    assertSaleState(p, 8, 5, 197_000);
                    box(p, chest.east()).getItem(7).shrink(1);
                });
            }
            case 15 -> transact(10_000, basket(), false);
            case 16 -> {
                expect(Result.CHANGED);
                server(p -> {
                    assertSaleState(p, 8, 4, 197_000);
                    box(p, chest.east()).getItem(7).grow(1);
                    WonService.account(p).set(Won.MAX_BALANCE - 1000);
                });
            }
            case 17 -> send(Action.SALE);
            case 18 -> transact(10_000, basket(), false);
            case 19 -> {
                expect(Result.ROOM);
                server(p -> {
                    assertSaleState(p, 8, 5, Won.MAX_BALANCE - 1000);
                    WonService.account(p).set(197_000);
                });
            }
            case 20 -> send(Action.SALE);
            case 21 -> transact(10_000, basket(), true);
            case 22 -> {
                expect(Result.SOLD);
                require(view().receipt() == 10_000 && view().balance() == 207_000 && view().rows().size() == 2,
                    "receipt and fresh balance");
                capture("receipt");
                server(p -> assertSaleState(p, 3, 3, 207_000));
            }
            case 23 -> server(ButlerFaults::failNextPayout);
            case 24 -> send(Action.SALE);
            case 25 -> transact(3000, List.of(row(Items.BONE, 2)), false);
            case 26 -> {
                expect(Result.ERROR);
                server(p -> assertSaleState(p, 3, 3, 207_000));
                send(Action.TIDY);
            }
            case 27 -> {
                expect(Result.SORTED);
                server(p -> {
                    assertSaleState(p, 3, 3, 207_000);
                    p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "monarchslegacy butler tidy");
                    assertSaleState(p, 3, 3, 207_000);
                });
            }
            case 28 -> send(Action.SALE);
            case 29 -> server(p -> teleport(p, post.offset(12, 0, 0)));
            case 30 -> transact(4000, List.of(row(Items.BONE, 2), row(Items.ROTTEN_FLESH, 1)), false);
            case 31 -> {
                require(view().page() == Page.UNAVAILABLE, "distance rechecked");
                server(p -> {
                    assertSaleState(p, 3, 3, 207_000);
                    teleport(p, post.west());
                });
            }
            case 32 -> open();
            case 33 -> send(Action.SALE);
            case 34 -> server(p -> {
                var data = ResidenceData.get(p.server);
                var state = data.state();
                var home = data.home(p.getUUID()).orElseThrow();
                data.restore(new ResidenceData.State(java.util.Map.of(UUID.randomUUID(), home.withGuest(p.getUUID(), true)),
                    state.next(), state.visits()));
            });
            case 35 -> transact(4000, List.of(row(Items.BONE, 2), row(Items.ROTTEN_FLESH, 1)), false);
            case 36 -> {
                require(view().page() == Page.UNAVAILABLE, "guest has no owner permissions");
                server(p -> {
                    assertSaleState(p, 3, 3, 207_000);
                    var data = ResidenceData.get(p.server);
                    var state = data.state();
                    var home = state.homes().values().iterator().next().withGuest(p.getUUID(), false);
                    data.restore(new ResidenceData.State(java.util.Map.of(p.getUUID(), home), state.next(), state.visits()));
                });
            }
            case 37 -> open();
            case 38 -> send(Action.MEAL);
            case 39 -> {
                expect(Result.MEAL);
                send(Action.MEAL);
            }
            case 40 -> {
                expect(Result.MEAL_DONE);
                server(p -> {
                    var data = ResidenceData.get(p.server);
                    var home = data.home(p.getUUID()).orElseThrow().withLevel("radius", 4);
                    data.put(p.getUUID(), home);
                    far = com.monarchslegacy.core.housing.HousingRules.centre(home.slot()).offset(120, 0, 120);
                    var level = p.serverLevel();
                    level.setChunkForced(far.getX() >> 4, far.getZ() >> 4, true);
                    level.setBlockAndUpdate(far, Blocks.CHEST.defaultBlockState());
                    box(p, far).setItem(0, new ItemStack(Items.SLIME_BALL, 4));
                });
            }
            case 41 -> send(Action.SALE);
            case 42 -> {
                require(view().loaded() < view().total() && view().rows().stream().anyMatch(r -> r.position().equals(far)),
                    "partial loaded scope includes the temporarily loaded source");
                server(p -> p.serverLevel().setChunkForced(far.getX() >> 4, far.getZ() >> 4, false));
            }
            case 43 -> server(p -> {
                if (p.serverLevel().getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) != null) {
                    if (++unloadingChecks < 5) {
                        step--;
                        return;
                    }
                    ButlerFaults.hide(far);
                    System.out.println("SHADOW_BUTLER_CHUNK_ABSENCE simulated at the loaded-chunk boundary");
                } else {
                    System.out.println("SHADOW_BUTLER_CHUNK_ABSENCE natural unload");
                }
                require(p.serverLevel().getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null,
                    "source chunk absent");

            });
            case 44 -> transact(10_000, List.of(row(Items.SLIME_BALL, 4)), false);
            case 45 -> {
                expect(Result.CHANGED);
                server(p -> {
                    assertSaleState(p, 3, 3, 207_000);
                    ButlerFaults.hide(null);
                    p.serverLevel().getChunk(far);
                    require(box(p, far).getItem(0).getCount() == 4, "unloaded stack retained");
                    WonService.account(p).set(Won.MAX_BALANCE - 100_000);
                });
            }
            case 46 -> send(Action.REPAIR);
            default -> matrix(step - 48);
        }
    }

    private void setup(ServerPlayer player) {
        var id = ResourceLocation.fromNamespaceAndPath("monarchslegacy", "studio");
        require(HousingService.grant(player, id), "studio");
        var data = ResidenceData.get(player.server);
        var home = data.home(player.getUUID()).orElseThrow().withExtension(ResidenceButler.SERVICE);
        data.put(player.getUUID(), home);
        require(HousingService.enter(player), "enter studio");
        home = data.home(player.getUUID()).orElseThrow();
        post = HousingService.arrival(home).offset(1,0,-1);
        ResidenceButler.ensure(player.serverLevel(), player.getUUID(), home);
        var butler = player.serverLevel().getEntitiesOfClass(HunterEntity.class, new AABB(post).inflate(5),
            ResidenceButler::isButler).getFirst();
        butler.setNoAi(true);
        npc = butler.getId();
        teleport(player, post.west());
        chest = post.offset(-5, 0, 0);
        var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        player.serverLevel().setBlock(chest, state.setValue(ChestBlock.TYPE, ChestType.LEFT), flags);
        player.serverLevel().setBlock(chest.east(), state.setValue(ChestBlock.TYPE, ChestType.RIGHT), flags);

        var inventory = player.getInventory();
        for (int slot = 0; slot < 12; slot++) {
            var sword = new ItemStack(Items.DIAMOND_SWORD);
            sword.setDamageValue(15);
            sword.set(DataComponents.CUSTOM_NAME, Component.literal(LONG_NAME));
            inventory.add(sword);
        }
        // Leave the starter card in place and pin two identical pieces to known slots.
        inventory.setItem(20, damaged());
        inventory.setItem(21, damaged());
        inventory.setItem(22, new ItemStack(Items.ROTTEN_FLESH, 31));
        require(WonService.hasOwnCard(player), "starter card");
        WonService.account(player).set(1000);
    }

    private static ItemStack damaged() {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setDamageValue(15);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal(LONG_NAME));
        return sword;
    }

    private void fill(ServerPlayer player) {
        ChestBlockEntity a = box(player, chest);
        ChestBlockEntity b = box(player, chest.east());
        a.setItem(8, new ItemStack(Items.BONE, 8));
        a.setItem(13, new ItemStack(Items.ROTTEN_FLESH, 10));
        ItemStack protectedDrop = new ItemStack(Items.ROTTEN_FLESH, 6);
        protectedDrop.set(DataComponents.CUSTOM_NAME, Component.literal(LONG_NAME));
        a.setItem(17, protectedDrop);
        a.setItem(19, new ItemStack(Items.DIAMOND, 3));
        var componentStack = new ItemStack(Items.GUNPOWDER, 4);
        componentStack.set(DataComponents.CONTAINER,
            net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        a.setItem(20, componentStack);
        b.setItem(7, new ItemStack(Items.FEATHER, 5));
        for (int slot = 13; slot < 23; slot++) b.setItem(slot, new ItemStack(Items.STRING, 1));
    }

    private void open() {
        client.setScreen(null);
        var entity = client.level.getEntity(npc);
        require(entity != null, "tracked butler");
        client.gameMode.interact(client.player, entity, InteractionHand.MAIN_HAND);
    }

    private void selectRepair(boolean repeat) {
        int index = indexOf(row -> row.slot() == 20, view().rows());
        var current = view();
        var request = new Request(current.session(), current.revision(), Action.CONFIRM, List.of(new Selection(index, 1)),
            true, 3000);
        PacketDistributor.sendToServer(request);
        if (repeat) PacketDistributor.sendToServer(request);
    }

    private static void checkRepair(ServerPlayer player, int first, int second, long funds) {
        require(player.getInventory().getItem(20).getDamageValue() == first
            && player.getInventory().getItem(21).getDamageValue() == second, "individual repair slots");
        require(WonService.account(player).balance() == funds, "repair balance");
        require(player.getInventory().getItem(20).getHoverName().getString().equals(LONG_NAME), "repair components");
    }

    private void assertSaleState(ServerPlayer player, int bones, int feathers, long balance) {
        var a = box(player, chest);
        var b = box(player, chest.east());
        require(count(a, Items.BONE, false) == bones && count(b, Items.FEATHER, false) == feathers, "sale quantities");
        require(count(a, Items.DIAMOND, false) == 3 && count(a, Items.ROTTEN_FLESH, true) == 6
            && count(a, Items.ROTTEN_FLESH, false) == 10 && count(b, Items.STRING, false) == 10
            && count(a, Items.GUNPOWDER, false) == 4, "protected and unsold items");
        for (int i = 0; i < a.getContainerSize(); i++) {
            var stack = a.getItem(i);
            if (stack.is(Items.GUNPOWDER)) {
                require(stack.get(DataComponents.CONTAINER).copyOne().is(Items.DIAMOND), "contents component");
            }
        }
        require(player.getInventory().getItem(22).getCount() == 31 && WonService.account(player).balance() == balance,
            "inventory and credited balance");
    }

    private static int count(ChestBlockEntity box, net.minecraft.world.item.Item item, boolean name) {
        int total = 0;
        for (int slot = 0; slot < box.getContainerSize(); slot++) {
            var stack = box.getItem(slot);
            if (stack.is(item) && stack.has(DataComponents.CUSTOM_NAME) == name) total += stack.getCount();
        }
        return total;
    }

    private ChestBlockEntity box(ServerPlayer player, BlockPos pos) {
        return (ChestBlockEntity)player.serverLevel().getBlockEntity(pos);
    }

    private void transact(long amount, List<Selection> rows, boolean repeat) {
        var offer = view();
        var request = new Request(offer.session(), offer.revision(), Action.CONFIRM, rows, false, amount);
        PacketDistributor.sendToServer(request);
        if (repeat) PacketDistributor.sendToServer(request);
    }

    private List<Selection> basket() { return List.of(row(Items.BONE, 5), row(Items.FEATHER, 2)); }

    private Selection row(net.minecraft.world.item.Item item, int count) {
        return new Selection(indexOf(row -> row.item().is(item), view().rows()), count);
    }

    private static int indexOf(java.util.function.Predicate<Row> predicate, List<Row> rows) {
        for (int i = 0; i < rows.size(); i++) {
            if (predicate.test(rows.get(i))) return i;
        }
        throw new AssertionError("row missing");
    }

    private void expect(Result result) {
        require(view().result() == result, "expected " + result + ", received " + view().result());
    }

    private void send(Action action) {
        var offer = view();
        PacketDistributor.sendToServer(new Request(offer.session(), offer.revision(), action, List.of(), false, 0));
    }

    private void press(String label) {
        var widget = client.screen.children().stream().filter(AbstractWidget.class::isInstance)
            .map(AbstractWidget.class::cast).filter(w -> w.getMessage().getContents() instanceof TranslatableContents key
                && key.getKey().equals("shadowrelease.butler." + label)).findFirst().orElseThrow();
        require(widget.mouseClicked(widget.getX() + 3, widget.getY() + 3, 0), "pressed " + label);
    }

    private View view() {
        require(client.screen instanceof ButlerScreen, "butler screen");
        return (View)field("view");
    }

    private Object field(String name) {
        try {
            Field field = ButlerScreen.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(client.screen);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    private void matrix(int tickIndex) {
        int format = tickIndex / 4;
        if (format >= SIZES.length) {
            client.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
            require(client.screen == null, "Escape closes without purchasing");
            var id = client.player.getUUID();
            client.getSingleplayerServer().submit(() -> {
                assertSaleState(client.getSingleplayerServer().getPlayerList().getPlayer(id), 3, 3, Won.MAX_BALANCE - 100_000);
            }).join();
            System.out.println("SHADOW_BUTLER_WORLD_PASS");
            client.stop();
            return;
        }
        int[] size = SIZES[format];
        switch (tickIndex % 4) {
            case 0 -> {
                if (format != 0) send(Action.REPAIR);
                GLFW.glfwSetWindowSize(client.getWindow().getWindow(), size[0], size[1]);
                client.options.guiScale().set(size[2]);
                client.resizeDisplay();
            }
            case 1 -> {
                checkUi(size, Page.REPAIR);
                capture("repair");
                send(Action.SALE);
            }
            case 2 -> {
                checkUi(size, Page.SALE);
                capture("sale");
                var screen = client.screen;
                require(screen.mouseScrolled(screen.width / 2.0, screen.height / 2.0, 0, -1), "sale scroll");
                require((int)field("top") > 0, "scroll reaches additional rows");
            }
            case 3 -> {
                capture("sale-scrolled");
                if (format == 0) {
                    press("stack");
                    if (java.util.Arrays.stream((int[])field("selected")).anyMatch(n -> n > 1)) {
                        press("sell_for");
                        require((boolean)field("review"), "sale confirmation from selection");
                        client.screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                        require(!(boolean)field("review") && view().page() == Page.SALE, "Escape abandons confirmation");
                        press("clear");
                    }
                }
            }
            default -> throw new AssertionError();
        }
    }

    private void checkUi(int[] size, Page page) {
        var window = client.getWindow();
        require(view().page() == page && window.getWidth() == size[0] && window.getHeight() == size[1]
            && (int)window.getGuiScale() == size[2], "display matrix");
        for (var child : client.screen.children()) {
            if (child instanceof AbstractWidget w) {
                require(w.getX() >= 0 && w.getY() >= 0 && w.getRight() <= window.getGuiScaledWidth()
                    && w.getBottom() <= window.getGuiScaledHeight(), "widget bounds");
            }
        }
        require(java.util.Arrays.stream((int[])field("selected")).allMatch(n -> n == 0), "selection defaults");
    }

    private void capture(String name) {
        var w = client.getWindow();
        String file = "butler-" + name + "-" + w.getWidth() + "x" + w.getHeight() + "-gui" + (int)w.getGuiScale() + ".png";
        Screenshot.grab(client.gameDirectory, file, client.getMainRenderTarget(),
            result -> System.out.println("SHADOW_BUTLER_FRAME " + result.getString()));
    }

    private void server(Consumer<ServerPlayer> operation) {
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        pending = server.submit(() -> operation.accept(server.getPlayerList().getPlayer(id)));
    }

    private static void teleport(ServerPlayer player, BlockPos position) {
        player.teleportTo(player.serverLevel(), position.getX() + 0.5, position.getY(), position.getZ() + 0.5, 0, 0);
    }

    private static void require(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }
}
