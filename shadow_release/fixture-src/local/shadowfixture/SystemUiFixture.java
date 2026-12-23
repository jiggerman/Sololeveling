package local.shadowfixture;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.screen.*;
import com.monarchslegacy.client.hud.SystemNotificationManager;
import com.monarchslegacy.core.progression.PlayerProgression;
import com.monarchslegacy.network.payload.SystemNotificationPayload;
import com.monarchslegacy.core.SGRegistries;
import com.monarchslegacy.core.progression.Rank;
import com.monarchslegacy.core.quest.*;
import com.monarchslegacy.core.stat.StatAllocation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

/** Runs only in the explicitly flagged, disposable probe profile. */
final class SystemUiFixture {
    private static final List<Class<? extends SystemTab>> PLAYER = List.of(StatusTab.class, QuestsTab.class,
        SkillsTab.class, TitlesTab.class, ArmyTab.class, ShopTab.class, JournalTab.class);
    private static final int[][] SIZES = {
        {1024, 640, 2}, {1280, 720, 2}, {1920, 1080, 2}, {1920, 1080, 3}, {1920, 1080, 4},
        {2560, 1440, 3}, {2560, 1440, 4}, {1024, 640, 0}, {960, 720, 3}
    };
    private final Minecraft client = Minecraft.getInstance();
    private boolean started;
    private int age;
    private int step;
    private int settled;
    private static final int CAPTURES = PLAYER.size() + (SIZES.length - 1) * 2 + 8;
    private int inputTicks;
    private int pendingScale = -1;
    private boolean statClicked;

    void tick(ClientTickEvent.Post event) {
        if (!Files.isRegularFile(Path.of("shadow-test-profile"))) return;
        if (!started && client.screen instanceof TitleScreen title) {
            started = true;
            client.options.pauseOnLostFocus = false;
            client.createWorldOpenFlows().createFreshLevel("SystemTest",
                new LevelSettings("SystemTest", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                    new GameRules(), WorldDataConfiguration.DEFAULT),
                new WorldOptions(707L, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                    .getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, ResourceLocation.withDefaultNamespace("flat")))
                    .createWorldDimensions(), title);
        }
        if (client.player == null || client.level == null) return;
        if (++settled < 90) return;
        if (step >= CAPTURES) {
            input();
            return;
        }
        if (age++ == 0) {
            prepare();
            return;
        }
        if (age == 8 && pendingScale >= 0) {
            client.options.guiScale().set(pendingScale);
            client.resizeDisplay();
            movePointer();
            pendingScale = -1;
        }
        if (age < 12) return;
        var window = client.getWindow();
        String kind = shotName();
        int scale = (int)window.getGuiScale();
        String name = kind + "-" + window.getWidth() + "x" + window.getHeight() + "-gui" + scale + ".png";
        System.out.printf("SOL07_FRAME %s %dx%d logical%n", name, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(),
            result -> System.out.println("SOL07_SAVED " + result.getString()));
        age = 0;
        step++;

    }

    private String shotName() {
        int initial = PLAYER.size() + 1;
        if (step == 0) return "hud";
        if (step < initial) return PLAYER.get(step - 1).getSimpleName();
        int offset = step - initial;
        if (offset < (SIZES.length - 1) * 2) {
            return (offset % 2 == 0 ? "StatusTab" : "QuestsTab") + "-matrix" + offset / 2;
        }
        return switch (offset - (SIZES.length - 1) * 2) {
            case 0 -> "status-zero";
            case 1 -> "hunter-status";
            case 2 -> "hunter-tree";
            case 3 -> "status-resized";
            case 4 -> "quests-daily";
            case 5 -> "army-selected";
            default -> "hud-after";
        };
    }

    private void input() {
        int tick = inputTicks++;
        String prefix = "screen.monarchslegacy.tab.";
        if (tick == 0) {
            resize(SIZES[0]);
            var p = SGAttachments.progression(client.player);
            seedPlayer(p);
            SystemMenuScreen.openAt(StatusTab.class);
        }
        var vitality = StatAllocation.key(ResourceLocation.parse("monarchslegacy:vitality"));
        var p = SGAttachments.progression(client.player);
        if (tick == 10) {
            SystemMenuScreen menu = (SystemMenuScreen)client.screen;
            if (widget(menu, prefix + "quests") == null) {
                System.out.println("SOL07_BASELINE_NO_CUSTOM_NAV");
                client.stop();
                return;
            }
            int balance = p.freePoints();
            for (int i = 0; i < 10; i++) {
                click(menu, widget(menu, prefix + "quests"));
                require(menu.showing(QuestsTab.class), "Mouse did not open Quests");
                menu.setFocused(widget(menu, prefix + "status"));
                require(menu.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0) && menu.showing(StatusTab.class),
                    "Keyboard did not reopen Status");
            }
            require(p.freePoints() == balance, "Navigation spent points");
            System.out.println("SOL07_INPUT_PASS 20 mouse/keyboard tab changes");
            var server = client.getSingleplayerServer();
            var uuid = client.player.getUUID();
            if (server == null) throw new AssertionError("Expected fixture singleplayer server");
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                var state = SGAttachments.progression(player);
                seedPlayer(state);
                state.setAllocated(vitality, 2);
                state.markAllDirty();
            });
        }
        if (!statClicked && tick >= 20 && p.freePoints() == 6 && p.allocated(vitality) == 2) {
            var menu = (SystemMenuScreen)client.screen;
            var button = menu.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
                .filter(w -> w.visible && w.active && w.getMessage().getString().equals("+1")).findFirst().orElseThrow();
            click(menu, button);
            statClicked = true;
        }
        if (statClicked && p.freePoints() == 5 && p.allocated(vitality) == 3) {
            System.out.println("SOL07_INPUT_PASS server confirmed one vitality point and five points remain");
            client.setScreen(null);
            client.stop();
        } else if (tick > 240) {
            throw new AssertionError("Expected server sync after " + (statClicked ? "click" : "fixture setup")
                + ", received free points=" + p.freePoints() + ", vitality=" + p.allocated(vitality));
        }
    }

    private static AbstractWidget widget(SystemMenuScreen menu, String key) {
        return menu.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
            .filter(w -> w.visible && w.getMessage().getContents() instanceof TranslatableContents t && t.getKey().equals(key))
            .findFirst().orElse(null);
    }

    private static void click(SystemMenuScreen menu, AbstractWidget widget) {
        if (widget == null) throw new AssertionError("Widget is missing");
        double x = widget.getX() + widget.getWidth() / 2.0;
        double y = widget.getY() + widget.getHeight() / 2.0;
        require(menu.mouseClicked(x, y, 0), "Widget did not consume its click");
        menu.mouseReleased(x, y, 0);
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }

    private static void seedPlayer(PlayerProgression p) {
        p.setPlayer(true);
        p.setAwakened(true);
        p.setRank(Optional.of(Rank.B));
        p.setPlayerClass(Optional.of(ResourceKey.create(SGRegistries.PLAYER_CLASS,
            ResourceLocation.parse("monarchslegacy:mage"))));
        p.setLevel(42);
        p.setFreePoints(6);
        p.setMana(186);
        p.setFatigue(12);
        p.setAllocated(StatAllocation.key(ResourceLocation.parse("monarchslegacy:intelligence")), 41);
    }

    private void prepare() {
        var p = SGAttachments.progression(client.player);
        seedPlayer(p);
        var registry = client.level.registryAccess().registryOrThrow(SGRegistries.QUEST);
        List<QuestInstance> quests = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (var category : List.of(QuestCategory.STORY, QuestCategory.DISTRICT, QuestCategory.DAILY_TASK, QuestCategory.DAILY)) {
            registry.holders().filter(q -> q.value().category() == category)
                .sorted(java.util.Comparator.comparing(q -> q.key().location())).findFirst()
                .ifPresent(q -> quests.add(QuestInstance.start(q.key(), 1, now, category == QuestCategory.STORY ? 0 : now + 240_000, List.of())));
        }
        client.player.setData(SGAttachments.QUEST_LOG, new QuestLog(quests, List.of(), 1, 3, 0));
        int initial = PLAYER.size() + 1;
        if (step == 0) {
            resize(SIZES[0]);
            client.setScreen(null);
        } else if (step < initial) {
            if (PLAYER.get(step - 1) == JournalTab.class) seedJournal();
            SystemMenuScreen.openAt(PLAYER.get(step - 1));
        } else {
            int offset = step - initial;
            if (offset < (SIZES.length - 1) * 2) {
                resize(SIZES[1 + offset / 2]);
                SystemMenuScreen.openAt(offset % 2 == 0 ? StatusTab.class : QuestsTab.class);
            } else switch (offset - (SIZES.length - 1) * 2) {
                case 0 -> {
                    resize(SIZES[0]);
                    p.setFreePoints(0);
                    SystemMenuScreen.openAt(StatusTab.class);
                }
                case 1, 2 -> {
                    p.setPlayer(false);
                    var tab = offset - (SIZES.length - 1) * 2 == 1 ? StatusTab.class : HunterTreeTab.class;
                    SystemMenuScreen.openAt(tab);
                }
                case 3 -> {
                    SystemMenuScreen.openAt(StatusTab.class);
                    resize(SIZES[4]);
                }
                case 4 -> {
                    resize(SIZES[0]);
                    var menu = SystemMenuScreen.openAt(QuestsTab.class);
                    var daily = widget(menu, "screen.monarchslegacy.quests.cat.daily");
                    if (daily != null) click(menu, daily);
                }
                case 5 -> {
                    var menu = SystemMenuScreen.openAt(ArmyTab.class);
                    double x = client.getWindow().getGuiScaledWidth() / 8.0;
                    double y = client.getWindow().getGuiScaledHeight() / 2.0;
                    menu.mouseClicked(x, y, 0);
                    menu.mouseReleased(x, y, 0);
                    GLFW.glfwSetCursorPos(client.getWindow().getWindow(), 0, 0);
                }
                default -> {
                    resize(SIZES[0]);
                    client.setScreen(null);
                }
            }
        }
        movePointer();
    }

    private void movePointer() {
        if (client.screen instanceof SystemMenuScreen menu && menu.showing(StatusTab.class)) {
            var window = client.getWindow();
            GLFW.glfwSetCursorPos(window.getWindow(), window.getScreenWidth() / 2.0, window.getScreenHeight() / 2.0
                + (window.getGuiScaledHeight() < 300 ? 23 : 55) * window.getGuiScale());
        } else {
            GLFW.glfwSetCursorPos(client.getWindow().getWindow(), 0, 0);
        }
    }

    private static void seedJournal() {
        String body = "Система сохранила запись о пробной экспедиции. Отряд вернулся к вратам, "
            + "передал отчёт и продолжил наблюдение за районом. ";
        SystemNotificationManager.enqueue(new SystemNotificationPayload(
            Component.literal("Отчёт экспедиции"),
            List.of(Component.literal(body.repeat(11) + "Конец записи.")),
            Optional.empty(), 1, 0x80deff, 0, true, true));
    }

    private void resize(int[] size) {
        var window = client.getWindow();
        client.options.guiScale().set(size[2]);
        GLFW.glfwSetWindowSize(window.getWindow(), size[0], size[1]);
        client.resizeDisplay();
        pendingScale = size[2];
    }
}
