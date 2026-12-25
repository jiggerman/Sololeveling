package local.shadowfixture;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.screen.SystemInventoryScreen;
import com.monarchslegacy.core.shop.ShopService;
import com.monarchslegacy.core.shop.SystemInventory;
import com.monarchslegacy.core.shop.SystemInventoryMenu;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import local.shadowrelease.inventory.InventorySortPayload;
import local.shadowrelease.inventory.InventorySortPayload.Target;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

final class InventorySortFixture {
    private static final String LABEL = "shadowrelease.inventory.sort";
    private static final int[][] SIZES = {{1280, 720, 2}, {1280, 720, 3}, {1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4}};

    private final Minecraft client = Minecraft.getInstance();
    private boolean started;
    private int age;
    private int step;
    private CompletableFuture<Void> pending;
    private SystemInventory shared;
    private boolean awaitingSystem;
    private int screenWait;

    void tick(ClientTickEvent.Post event) {
        if (!java.nio.file.Files.isRegularFile(java.nio.file.Path.of("shadow-test-profile"))) return;
        if (!started && client.screen instanceof TitleScreen title) {
            started = true;
            client.options.pauseOnLostFocus = false;
            com.monarchslegacy.client.fx.SGClientConfig.SCENES.set(false);
            HousingFixture.flat(client, title, "InventorySortTest");
        }
        if (client.player == null || client.getSingleplayerServer() == null) return;
        if (pending != null && !pending.isDone()) return;
        if (pending != null) pending.join();
        if (awaitingSystem && !(client.screen instanceof SystemInventoryScreen)) {
            require(++screenWait < 200, "system screen did not arrive; screen=" + client.screen
                + ", menu=" + client.player.containerMenu.getClass().getSimpleName());
            return;
        }
        awaitingSystem = false;
        screenWait = 0;
        if (++age < (step == 0 ? 70 : 12)) return;
        age = 0;
        switch (step++) {
            case 0 -> server(this::prepare);
            case 1 -> client.setScreen(new InventoryScreen(client.player));
            case 2 -> click();
            case 3 -> {
                var backpack = client.player.getInventory();
                require(backpack.getItem(9).is(Items.APPLE) && backpack.getItem(10).getHoverName().getString().equals("Именованное"),
                    "backpack updates the client");
                server(InventorySortFixture::checkBackpack);
            }
            case 4 -> {
                client.setScreen(null);
                openSystem();
            }
            case 5 -> {
                var menu = system();
                require(menu.pages() >= 3, "three pages");
                client.gameMode.handleInventoryButtonClick(menu.containerId, SystemInventoryMenu.NEXT);
            }
            case 6 -> {
                var menu = system();
                require(menu.page() == 1, "second page");
                send(Target.SYSTEM, menu.containerId + 1);
            }
            case 7 -> server(player -> {
                require(storage(player).get(2).is(Items.STICK), "stale menu ID ignored");
                player.containerMenu.setCarried(new ItemStack(Items.EGG));
                player.containerMenu.broadcastChanges();
            });
            case 8 -> {
                require(!button().active, "button disabled with cursor item");
                send(Target.SYSTEM, system().containerId);
            }
            case 9 -> server(player -> {
                require(storage(player).get(2).is(Items.STICK)
                    && player.containerMenu.getCarried().is(Items.EGG), "cursor guard on the server");
                player.containerMenu.setCarried(ItemStack.EMPTY);
                player.containerMenu.broadcastChanges();
            });
            case 10 -> click();
            case 11 -> {
                require(system().page() == 0 && system().getSlot(0).getItem().is(Items.APPLE), "system menu synced");
                server(player -> {
                    var personal = storage(player);
                    require(personal.get(0).is(Items.APPLE) && personal.get(0).getCount() == 7, "first stack");
                    require(personal.get(1).is(Items.APPLE) && personal.get(1).getCount() == 3
                        && personal.get(1).getHoverName().getString().equals("Именованное"), "named stack across pages");
                    require(personal.get(2).is(Items.DIAMOND) && personal.get(2).getCount() == 5
                        && personal.get(3).is(Items.STICK) && personal.get(3).getCount() == 16
                        && personal.get(119).isEmpty(), "all used pages compacted");
                    checkBackpack(player);
                });
            }
            case 12 -> {
                client.setScreen(null);
                awaitingSystem = true;
                server(player -> {
                    var own = storage(player);
                    own.set(9, own.get(0));
                    own.set(0, ItemStack.EMPTY);
                    shared = new SystemInventory();
                    shared.set(4, new ItemStack(Items.HEART_OF_THE_SEA));
                    player.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                        SystemInventoryMenu.server(id, inventory, shared, 1), Component.literal("Synthetic shared storage")));
                });
            }
            case 13 -> {
                require(findButton() == null, "shared storage has no sort control");
                send(Target.SYSTEM, system().containerId);
                send(Target.BACKPACK, system().containerId);
            }
            case 14 -> server(player -> {
                require(storage(player).get(9).is(Items.APPLE) && storage(player).get(0).isEmpty()
                    && shared.get(4).is(Items.HEART_OF_THE_SEA) && shared.get(0).isEmpty(), "shared storage rejected");
                checkBackpack(player);
            });
            default -> matrix(step - 16);
        }
    }

    private void openSystem() {
        awaitingSystem = true;
        server(player -> require(ShopService.openInventory(player) && player.containerMenu instanceof SystemInventoryMenu,
            "open personal inventory on server"));
    }

    private void prepare(ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        var progression = SGAttachments.progression(player);
        progression.setAwakened(true);
        progression.setPlayer(true);
        progression.setRank(java.util.Optional.of(com.monarchslegacy.core.progression.Rank.B));
        progression.setLevel(42);
        progression.markAllDirty();
        var bag = player.getInventory();
        bag.clearContent();
        bag.setItem(0, new ItemStack(Items.COMPASS));
        bag.setItem(8, new ItemStack(Items.TORCH, 8));
        bag.setItem(9, new ItemStack(Items.STICK, 12));
        bag.setItem(20, new ItemStack(Items.APPLE, 5));
        bag.setItem(29, new ItemStack(Items.DIAMOND, 2));
        bag.setItem(35, namedApple());
        var boots = new ItemStack(Items.IRON_BOOTS);
        boots.setDamageValue(15);
        bag.setItem(36, boots);
        bag.setItem(40, new ItemStack(Items.SHIELD));
        var storage = storage(player);
        storage.set(2, new ItemStack(Items.STICK, 16));
        storage.set(60, new ItemStack(Items.APPLE, 7));
        storage.set(90, new ItemStack(Items.DIAMOND, 5));
        storage.set(119, namedApple());
        player.inventoryMenu.broadcastChanges();
    }

    private static void checkBackpack(ServerPlayer player) {
        var bag = player.getInventory();
        require(bag.getItem(9).is(Items.APPLE) && bag.getItem(9).getCount() == 5
            && bag.getItem(10).getCount() == 3 && bag.getItem(10).getHoverName().getString().equals("Именованное")
            && bag.getItem(11).is(Items.DIAMOND) && bag.getItem(11).getCount() == 2
            && bag.getItem(12).is(Items.STICK) && bag.getItem(12).getCount() == 12 && bag.getItem(35).isEmpty(),
            "backpack order and components");
        require(bag.getItem(0).is(Items.COMPASS) && bag.getItem(8).getCount() == 8
            && bag.getItem(36).is(Items.IRON_BOOTS) && bag.getItem(36).getDamageValue() == 15
            && bag.getItem(40).is(Items.SHIELD), "hotbar, armor and offhand fixed");
    }

    private void matrix(int index) {
        int layout = index / 4;
        if (layout >= SIZES.length) {
            client.player.closeContainer();
            System.out.println("SHADOW_INVENTORY_SORT_PASS");
            client.stop();
            return;
        }
        int[] size = SIZES[layout];
        switch (index % 4) {
            case 0 -> {
                client.player.closeContainer();
                GLFW.glfwSetWindowSize(client.getWindow().getWindow(), size[0], size[1]);
                client.options.guiScale().set(size[2]);
                client.resizeDisplay();
                client.setScreen(new InventoryScreen(client.player));
            }
            case 1 -> {
                require(client.screen instanceof InventoryScreen, "vanilla inventory screen");
                verifyLayout(size);
                capture(size, "backpack");
                client.setScreen(null);
                openSystem();
            }
            case 2 -> {
                system();
                verifyLayout(size);
                capture(size, "system");
            }
            case 3 -> click();
            default -> throw new AssertionError();
        }
    }

    private void verifyLayout(int[] size) {
        var window = client.getWindow();
        var screen = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) client.screen;
        var button = button();
        require(window.getWidth() == size[0] && window.getHeight() == size[1]
            && (int)window.getGuiScale() == size[2], "requested display format");
        require(button.visible && button.getX() >= 0 && button.getRight() <= screen.width
            && button.getY() >= 0 && button.getBottom() <= screen.height, "button inside screen");
        require(button.getY() >= screen.getGuiTop() + screen.getYSize()
            || button.getX() >= screen.getGuiLeft() + screen.getXSize()
            || button.getBottom() <= screen.getGuiTop(), "button clear of the panel and its controls");
    }

    private void capture(int[] size, String kind) {
        String name = "sort-" + kind + "-" + size[0] + "x" + size[1] + "-gui" + size[2] + ".png";
        Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(),
            result -> System.out.println("SHADOW_INVENTORY_SORT_FRAME " + result.getString()));
    }

    private void click() {
        var button = button();
        require(button.mouseClicked(button.getX() + 3, button.getY() + 3, 0), "click sort");
    }

    private Button button() {
        var button = findButton();
        require(button != null, "sort control");
        return button;
    }

    private Button findButton() {
        return client.screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(button -> button.getMessage().getContents() instanceof TranslatableContents key
                && key.getKey().equals(LABEL)).findFirst().orElse(null);
    }

    private SystemInventoryMenu system() {
        if (!(client.screen instanceof SystemInventoryScreen)) {
            var server = client.getSingleplayerServer();
            var owner = client.player.getUUID();
            String state = server.submit(() -> {
                var player = server.getPlayerList().getPlayer(owner);
                return "server menu=" + player.containerMenu.getClass().getSimpleName() + ", alive=" + player.isAlive()
                    + ", isPlayer=" + SGAttachments.progression(player).isPlayer() + ", level=" + player.level().dimension().location();
            }).join();
            throw new AssertionError("system screen after step " + step + "; " + state + ", client screen=" + client.screen);
        }
        return ((SystemInventoryScreen)client.screen).getMenu();
    }

    private static ItemStack namedApple() {
        var item = new ItemStack(Items.APPLE, 3);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Именованное"));
        return item;
    }

    private static SystemInventory storage(ServerPlayer player) { return player.getData(SGAttachments.SYSTEM_INVENTORY); }

    private static void send(Target target, int id) {
        PacketDistributor.sendToServer(new InventorySortPayload(target, id));
    }

    private void server(Consumer<ServerPlayer> operation) {
        var server = client.getSingleplayerServer();
        var owner = client.player.getUUID();
        pending = server.submit(() -> operation.accept(server.getPlayerList().getPlayer(owner)));
    }

    private static void require(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }
}
