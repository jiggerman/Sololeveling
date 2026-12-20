package local.shadowrelease;

import com.monarchslegacy.capabilities.SGAttachments;
import com.monarchslegacy.client.SGKeyMappings;
import com.monarchslegacy.client.screen.ArmyView;
import com.monarchslegacy.client.ui.SystemButton;
import com.monarchslegacy.client.ui.SystemTextField;
import com.monarchslegacy.client.ui.SystemTheme;
import com.monarchslegacy.core.shadow.ShadowArmy;
import com.monarchslegacy.core.shadow.ShadowRole;
import com.monarchslegacy.core.shadow.ShadowSoldier;
import local.shadowrelease.Formation.Preset;
import local.shadowrelease.mixin.ArmyStats;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import java.util.*;

final class ManagementScreen extends Screen {
    private static final int PAD = 8;
    private static final int ROW = 12;
    private static final int BODY = 108;
    private static final int TEXT = 0xffe6ecfb;
    private static final int MUTED = 0xff9aaac3;
    private static final int GOLD = 0xffffce72;
    private static final int BLUE = 0xff7aceff;
    private static final Preset[] PRESETS = Preset.values();
    private static final int[] SQUADS = {-1, 0, 1, 2, 3};

    private enum Sort {
        PRIORITY("Приоритет"), NAME("Имя"), LEVEL("Ур."), HEALTH("ОЗ"), ATTACK("Атака");
        final String label;
        Sort(String label) { this.label = label; }
    }

    private record RowData(ShadowSoldier soldier, long health, double attack, boolean deployed,
                           CombatProfile.Profile profile) {
        UUID id() { return soldier.id(); }
    }

    private final Screen parent;
    private final Set<UUID> marked = new LinkedHashSet<>();
    private final Map<UUID, RowData> army = new LinkedHashMap<>();
    private final Map<UUID, Integer> priority = new HashMap<>();
    private final EnumMap<Preset, SystemButton> presets = new EnumMap<>(Preset.class);
    private final List<SystemButton> moves = new ArrayList<>();
    private List<RowData> rows = List.of();
    private Set<String> roles;
    private List<UUID> draft = List.of();
    private List<UUID> baseline = List.of();
    private Set<UUID> membership = Set.of();
    private ArmyActions.Snapshot state;
    private Preset viewed = Preset.ALL;
    private Preset rosterFilter;
    private Sort sort = Sort.PRIORITY;
    private boolean ascending;
    private boolean initialized;
    private boolean starFilter;
    private boolean deployedFilter;
    private boolean narrowCard;
    private boolean saving;
    private int squad;
    private int scroll;
    private int cardScroll;
    private int nextCount;
    private int hidden;
    private int ticks;
    private String query;
    private String summary = "";
    private long summaryUntil;
    private UUID selected;
    private UUID pinned;
    private UUID anchor;

    private SystemButton auto;
    private SystemButton save;
    private SystemButton cancel;
    private SystemButton activate;
    private SystemButton findAll;
    private SystemButton clear;
    private SystemButton add;
    private SystemButton exclude;
    private SystemButton squadFilter;
    private SystemButton roleFilter;
    private SystemButton stars;
    private SystemButton deployed;
    private SystemButton roster;
    private SystemButton cardToggle;
    private SystemButton pin;
    private SystemButton favorite;
    private SystemButton delete;
    private Component hover;

    ManagementScreen(Screen parent, ShadowSoldier selected, int squad, String query, Set<String> roles,
                     boolean summonedOnly) {
        super(Component.literal("Управление теневой армией"));
        this.parent = parent;
        this.selected = selected == null ? null : selected.id();
        this.squad = squad == 0 ? -1 : squad;
        this.query = query == null ? "" : query;
        this.roles = Set.copyOf(roles);
        this.deployedFilter = summonedOnly;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        int workWidth = width - 2 * PAD;
        int presetWidth = (workWidth - 68) / PRESETS.length;
        presets.clear();
        moves.clear();
        for (Preset preset : PRESETS) {
            presets.put(preset, button(preset.label, PAD + preset.ordinal() * presetWidth, 32, presetWidth - 3,
                () -> switchView(preset), "Открыть для просмотра и правок. Активный состав отмечен точкой."));
        }
        button("?", width - PAD - 62, 32, 18, this::help, "Клавиши и правила теневой армии");
        button("Назад", width - PAD - 40, 32, 40, this::onClose, "Вернуться на исходную вкладку");

        int actionWidth = workWidth / 4;
        auto = button("Автоподбор", PAD, 49, actionWidth - 3, this::suggest, "Сравнить варианты перед применением");
        save = button("Сохранить", PAD + actionWidth, 49, actionWidth - 3, () -> saveDraft(null), "Сохранить изменения состава");
        cancel = button("Отменить", PAD + 2 * actionWidth, 49, actionWidth - 3, this::discard, "Вернуть сохранённый список");
        String activateLabel = font.width("Сделать активным") + 6 <= actionWidth ? "Сделать активным" : "Активировать";
        activate = button(activateLabel, PAD + 3 * actionWidth, 49, actionWidth - 3,
            () -> ShadowRelease.activate(viewed), "Применить сохранённый состав к клавише призыва");

        int filterWidth = Math.min(196, workWidth / 2);
        var search = new SystemTextField(font, PAD, 66, workWidth - filterWidth - 3, 14, Component.literal("Поиск по имени"));
        search.setHint(Component.literal("Поиск по имени"));
        search.setMaxLength(64);
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            filterChanged();
        });
        addRenderableWidget(search);

        int remaining = width - PAD - filterWidth;
        int third = filterWidth / 3;
        stars = button("Избранные", remaining, 66, third - 3, () -> {
            starFilter = !starFilter;
            filterChanged();
        }, "Показывать избранные тени");
        deployed = button("Призваны", remaining + third, 66, third - 3, () -> {
            deployedFilter = !deployedFilter;
            filterChanged();
        }, "Показывать призванные тени");
        cardToggle = button("Карточка", remaining + 2 * third, 66, filterWidth - 2 * third, () -> {
            narrowCard = !narrowCard;
            cardScroll = 0;
            updateButtons();
        }, "Переключить список и карточку");
        cardToggle.visible = !wide();

        squadFilter = button("", PAD, 83, actionWidth - 3, this::cycleSquad, "Переключить фильтр отрядов");
        roleFilter = button("", PAD + actionWidth, 83, actionWidth - 3, this::cycleRole, "Переключить фильтр ролей");
        roster = button("", PAD + 2 * actionWidth, 83, workWidth - 2 * actionWidth, this::cycleRoster,
            "Фильтр по составу. Для открытого состава учитываются несохранённые правки.");

        int cardX = wide() ? listRight() + 8 : PAD;
        int cardWidth = width - PAD - cardX;
        int cardButton = cardWidth / 3;
        favorite = button(wide() ? "★" : "Избранное", cardX, height - 61, cardButton - 3, () -> {
            var row = army.get(selected);
            if (row != null) ShadowRelease.star(row.soldier());
        }, "Избранное");
        pin = button("Образец", cardX + cardButton, height - 61, cardButton - 3, () -> {
            pinned = Objects.equals(selected, pinned) ? null : selected;
            updateButtons();
        }, "Сравнить ОЗ и атаку со следующей выбранной тенью");
        delete = button("Удалить", cardX + 2 * cardButton, height - 61, cardWidth - 2 * cardButton, () -> {
            var row = army.get(selected);
            if (row != null) ShadowRelease.ask(row.soldier());
        }, "Удалить выбранную тень");

        int leftWidth = workWidth * 2 / 5;
        int small = (workWidth - leftWidth) / 4;
        findAll = button("Выбрать найденных", PAD, height - 35, leftWidth - 3, this::selectFound,
            "Включает все найденные строки, в том числе за пределами экрана");
        clear = button("Снять выделение", PAD, height - 18, leftWidth - 3, () -> {
            marked.clear();
            anchor = null;
            filterRows();
        }, "Снять выделение со всех теней");
        for (int i = 0; i <= 3; i++) {
            int destination = i;
            int column = i == 0 ? 3 : i - 1;
            moves.add(button(i == 0 ? "Без отряда" : "В " + Formation.squad(i), PAD + leftWidth + column * small,
                height - 35, small - (i == 0 ? 0 : 3), () -> moveSelection(destination), "Перевести выделенных теней"));
        }
        int rosterWidth = (workWidth - leftWidth) / 2;
        add = button("Добавить в состав", PAD + leftWidth, height - 18, rosterWidth - 3,
            () -> editMembers(true), "Добавить выделенных в открытый состав");
        exclude = button("Исключить из состава", PAD + leftWidth + rosterWidth, height - 18, rosterWidth,
            () -> editMembers(false), "Исключить выделенных из открытого состава");
        refresh();
    }

    private SystemButton button(String label, int x, int y, int w, Runnable click, String tip) {
        return addRenderableWidget(SystemButton.builder(Component.literal(label), button -> click.run())
            .bounds(x, y, w, 14).tooltip(tip(tip)).build());
    }

    private static Tooltip tip(String text) {
        return Tooltip.create(Component.literal(text));
    }

    private boolean wide() { return width >= 480; }
    private boolean showCard() { return wide() || narrowCard; }
    private boolean showList() { return wide() || !narrowCard; }
    private int listRight() { return wide() ? width - 175 : width - PAD; }
    private int listEnd() { return height - (wide() ? 51 : 50); }
    private int pageRows() { return Math.max(0, (listEnd() - BODY) / ROW); }
    private boolean ready() { return state != null && state.valid(); }
    private boolean dirty() { return !draft.equals(baseline); }

    @Override
    public void tick() {
        if (++ticks % 5 == 0) refresh();
    }

    private void refresh() {
        ShadowRelease.refresh();
        state = ShadowRelease.state();
        if (!initialized && ready()) {
            initialized = true;
            viewed = state.active();
            discard();
        } else if (ready() && !dirty() && !saving) {
            baseline = state.roster(viewed);
            draft = baseline;
        }
        var progression = ArmyStats.shadowrelease$progression();
        var registries = minecraft.level == null ? null : minecraft.level.registryAccess();
        ShadowArmy current = minecraft.player == null ? null : SGAttachments.shadowArmy(minecraft.player);
        army.clear();
        if (current != null) {
            for (ShadowSoldier soldier : current.soldiers()) {
                army.put(soldier.id(), new RowData(soldier, ArmyStats.shadowrelease$health(progression, soldier),
                    ArmyStats.shadowrelease$attack(progression, soldier), current.isDeployed(soldier.id()),
                    CombatProfile.inspect(soldier, registries)));
            }
        }
        priority.clear();
        nextCount = 0;
        if (ready()) {
            List<ShadowSoldier> ordered = Formation.ordered(army.values().stream().map(RowData::soldier).toList(),
                state.stars(), state.active() == Preset.ALL ? null : state.roster(state.active()));
            int rank = 0;
            for (ShadowSoldier candidate : ordered) priority.put(candidate.id(), rank++);
            if (state.allowed()) nextCount = Math.min(state.limit(), ordered.size());
        }
        filterRows();
    }

    private void filterChanged() {
        scroll = 0;
        anchor = null;
        filterRows();
    }

    private void filterRows() {
        membership = Set.copyOf(draft);
        Set<UUID> filteredRoster = rosterFilter == null ? Set.of() :
            rosterFilter == viewed ? membership : state == null ? Set.of() : Set.copyOf(state.roster(rosterFilter));
        Comparator<RowData> order = switch (sort) {
            case PRIORITY -> Comparator.comparingInt(row -> priority.getOrDefault(row.id(), Integer.MAX_VALUE));
            case NAME -> Comparator.comparing(row -> ArmyView.fold(row.soldier().name()));
            case LEVEL -> Comparator.comparingInt(row -> row.soldier().level());
            case HEALTH -> Comparator.comparingLong(RowData::health);
            case ATTACK -> Comparator.comparingDouble(RowData::attack);
        };
        boolean flip = sort == Sort.NAME || sort == Sort.PRIORITY ? ascending : !ascending;
        if (flip) order = order.reversed();
        String text = ArmyView.fold(query.trim());
        rows = army.values().stream().filter(row -> squad < 0 || row.soldier().squad() == squad)
            .filter(row -> roles.isEmpty() || roles.contains(row.soldier().role().getSerializedName()))
            .filter(row -> !starFilter || isStar(row.id()))
            .filter(row -> !deployedFilter || row.deployed())
            .filter(row -> rosterFilter == null || filteredRoster.contains(row.id()))
            .filter(row -> text.isEmpty() || ArmyView.fold(row.soldier().name()).contains(text))
            .sorted(order).toList();
        hidden = marked.size() - (int) rows.stream().filter(row -> marked.contains(row.id())).count();
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - pageRows()));
        updateButtons();
    }

    private void updateButtons() {
        boolean edit = ready() && !saving && viewed != Preset.ALL;
        boolean any = !marked.isEmpty();
        boolean card = showCard() && army.containsKey(selected);
        presets.forEach((preset, button) -> {
            boolean active = ready() && preset == state.active();
            button.setMessage(Component.literal((active ? "• " : "") + preset.label));
            button.setVariant(preset == viewed ? SystemTheme.Variant.PRIMARY : SystemTheme.Variant.NORMAL);
            button.active = ready() && !saving;
        });
        auto.active = edit && !army.isEmpty();
        save.active = cancel.active = edit && dirty();
        activate.active = ready() && !saving && !dirty() && viewed != state.active();
        findAll.active = !rows.isEmpty();
        clear.active = any;
        add.active = exclude.active = edit && any;
        moves.forEach(button -> button.active = any && !saving);
        squadFilter.setMessage(Component.literal(squad < 0 ? "Все отряды" : Formation.squad(squad)));
        String role = roles.isEmpty() ? "Все роли" : "Ролей " + roles.size();
        for (ShadowRole candidate : ShadowRole.values()) {
            if (roles.size() == 1 && roles.contains(candidate.getSerializedName())) {
                role = Component.translatable(candidate.translationKey()).getString();
            }
        }
        roleFilter.setMessage(Component.literal(role));
        roster.setMessage(Component.literal(rosterFilter == null ? "Все составы" : "Только «" + rosterFilter.label + "»"));
        stars.setVariant(starFilter ? SystemTheme.Variant.PRIMARY : SystemTheme.Variant.NORMAL);
        deployed.setVariant(deployedFilter ? SystemTheme.Variant.PRIMARY : SystemTheme.Variant.NORMAL);
        cardToggle.setMessage(Component.literal(narrowCard ? "Список" : "Карточка"));
        favorite.visible = pin.visible = delete.visible = showCard();
        favorite.active = card && ready();
        pin.active = card;
        pin.setMessage(Component.literal(Objects.equals(selected, pinned) && pinned != null ? "Открепить" : "Образец"));
        boolean starred = card && isStar(selected);
        favorite.setVariant(starred ? SystemTheme.Variant.PRIMARY : SystemTheme.Variant.NORMAL);
        favorite.setTooltip(tip(!ready() ? ShadowRelease.dataStatus() : starred ? "Снять звезду" : "В избранное"));
        delete.active = card && ready() && !starred && !saving;
        delete.setTooltip(tip(!ready() ? ShadowRelease.dataStatus() : starred ? "Сначала сними звезду" : "Удалить выбранную тень"));
    }

    private boolean isStar(UUID id) {
        return ready() && id != null && state.stars().contains(id);
    }

    private void cycleSquad() {
        squad = SQUADS[(squad + 2) % SQUADS.length];
        filterChanged();
    }

    private void cycleRole() {
        var values = ShadowRole.values();
        int after = 0;
        for (int i = 0; i < values.length; i++) {
            if (roles.size() == 1 && roles.contains(values[i].getSerializedName())) after = i + 1;
        }
        roles = after == values.length ? Set.of() : Set.of(values[after].getSerializedName());
        filterChanged();
    }

    private void cycleRoster() {
        int next = rosterFilter == null ? 1 : (rosterFilter.ordinal() + 1) % PRESETS.length;
        rosterFilter = next == 0 ? null : PRESETS[next];
        filterChanged();
    }

    private void selectFound() {
        rows.forEach(row -> marked.add(row.id()));
        anchor = null;
        filterRows();
    }

    private void mark(int index, boolean range) {
        UUID id = rows.get(index).id();
        int begin = -1;
        if (range && anchor != null) {
            for (int i = 0; i < rows.size(); i++) {
                if (rows.get(i).id().equals(anchor)) { begin = i; break; }
            }
        }
        if (begin < 0) {
            if (!marked.add(id)) marked.remove(id);
            anchor = id;
        } else {
            for (int i = Math.min(begin, index); i <= Math.max(begin, index); i++) marked.add(rows.get(i).id());
        }
        filterRows();
    }

    private String selectionInfo() {
        return marked.size() + (hidden > 0 ? " · скрыто фильтрами " + hidden : "");
    }

    private void moveSelection(int destination) {
        Set<UUID> ids = Set.copyOf(marked);
        String where = destination == 0 ? "Без отряда" : "Отряд " + Formation.squad(destination);
        confirm("Перевести бойцов?", where + " · выбрано " + selectionInfo(), "Перевести",
            () -> ShadowRelease.move(ids, destination, this::showSummary));
    }

    private void showSummary(String result) {
        summary = result;
        summaryUntil = System.nanoTime() + 6_000_000_000L;
    }

    private void editMembers(boolean include) {
        Set<UUID> ids = new LinkedHashSet<>(marked);
        String action = include ? "Добавить" : "Исключить";
        confirm(action + " бойцов?", "Состав «" + viewed.label + "» · выбрано " + selectionInfo(), action, () -> {
            var updated = new LinkedHashSet<>(draft);
            if (include) updated.addAll(ids);
            else updated.removeAll(ids);
            draft = List.copyOf(updated);
            filterRows();
        });
    }

    private void suggest() {
        var choices = army.values().stream().map(row -> new AutoRoster.Choice(row.id(), isStar(row.id()), row.health(),
            row.attack(), row.profile())).toList();
        var picks = AutoRoster.choose(viewed, choices, state.limit());
        var ids = picks.stream().map(pick -> pick.choice().id()).toList();
        List<String> details = new ArrayList<>();
        Set<UUID> included = Set.copyOf(ids);
        int removed = (int) draft.stream().filter(id -> !included.contains(id)).count();
        int added = (int) ids.stream().filter(id -> !membership.contains(id)).count();
        details.add("«" + viewed.label + "» · " + ids.size() + " из " + state.limit() + " мест");
        details.add("Добавится " + added + " · будет исключено " + removed);
        for (UUID id : draft) {
            if (!included.contains(id)) details.add("− " + (army.containsKey(id) ? army.get(id).soldier().name() : "Недоступная тень"));
        }
        for (var pick : picks) {
            UUID id = pick.choice().id();
            RowData row = army.get(id);
            details.add((membership.contains(id) ? "  " : "+ ") + row.soldier().name() + " · ур. " + row.soldier().level() +
                " · " + row.health() + " ОЗ / " + attack(row.attack()) + " атаки · " + pick.reason() +
                (isStar(id) ? " · избранная" : ""));
        }
        minecraft.setScreen(new ArmyNotes(this, "Предпросмотр автоподбора", details, "Применить", () -> {
            draft = ids;
            filterRows();
        }));
    }

    private void discard() {
        baseline = state == null ? List.of() : state.roster(viewed);
        draft = baseline;
        filterRows();
    }

    private void saveDraft(Runnable after) {
        if (!dirty() || saving || !ready()) return;
        saving = true;
        updateButtons();
        ShadowRelease.save(viewed, draft, success -> {
            saving = false;
            state = ShadowRelease.state();
            if (success) {
                discard();
                if (after != null) after.run();
            } else {
                updateButtons();
            }
        });
    }

    private void switchView(Preset preset) {
        if (preset == viewed) return;
        finishEditing(() -> {
            viewed = preset;
            discard();
            filterChanged();
        });
    }

    private void finishEditing(Runnable next) {
        if (saving) return;
        if (!dirty()) {
            next.run();
            return;
        }
        minecraft.setScreen(new ArmyNotes(this, "Сохранить правки состава «" + viewed.label + "»?",
            List.of("Сохранить изменения, отбросить их или вернуться к редактированию."),
            "Сохранить", () -> saveDraft(next), "Отбросить", () -> {
                discard();
                next.run();
            }));
    }

    @Override
    public void onClose() {
        finishEditing(() -> minecraft.setScreen(parent));
    }

    private void confirm(String title, String detail, String action, Runnable accepted) {
        minecraft.setScreen(new ConfirmScreen(yes -> {
            minecraft.setScreen(this);
            if (yes) accepted.run();
        }, Component.literal(title), Component.literal(detail), Component.literal(action), Component.literal("Отмена")));
    }

    private void help() {
        minecraft.setScreen(new ArmyNotes(this, "Управление теневой армией", List.of(
            "Отряды I, II и III получают отдельные приказы. Тень служит в одном отряде или остаётся без отряда.",
            "Составы «Боссы», «Фарм» и «Защита» можно пересекать. «Сделать активным» меняет состав для следующего вызова. Текущие приказы и призванные тени сохраняются.",
            key(SGKeyMappings.TOGGLE_ARMY) + " · Отозвать всех. После отката нажми ещё раз, чтобы призвать активный состав. В «Вся армия» доступны все тени.",
            "Кнопки армии и отдельных отрядов выполняют ручной призыв. У всех отрядов общий лимит.",
            "★ · Избранное. Даёт приоритет среди допустимых бойцов и защищает от удаления. Для удаления сначала сними звезду.",
            "Флажки · временное выделение. Shift + щелчок по флажку выделяет диапазон в текущем порядке. Действия над выделением учитывают показанный счётчик скрытых теней.",
            key(SGKeyMappings.ORDER_ATTACK) + " · Общая атака. " + key(SGKeyMappings.ORDER_HOLD) + " · Удерживать позицию / следовать. Общий приказ следования или удержания сбрасывает отдельные приказы отрядов.",
            key(SGKeyMappings.SHADOW_SPECIAL) + " · Особые атаки выбранного отряда. На общей вкладке действует на всю армию. " + key(SGKeyMappings.RADIAL) + " · Радиальное меню.",
            "Боевой клич даёт силу и скорость до 24 живым теням владельца в области, расширенной на 12 блоков по осям. Служащий в отряде усиливает только свой отряд. У бойца без отряда фильтра по отряду нет.",
            "Перед входом в новые врата проверь приказы удержания и при необходимости выбери «За мной».",
            "Совет по схеме: I · передняя линия, II · ударная группа, III · поддержка. Это подсказка для распределения отрядов."
        ), null, null));
    }

    static String key(KeyMapping mapping) {
        return mapping.getTranslatedKeyMessage().getString();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int x, int y, float partialTick) {
        // The panel draws its own backdrop before the widgets.
    }

    private int[] columns() {
        int end = listRight();
        return new int[] {PAD, PAD + 15, PAD + 29, end - 149, end - 124, end - 84, end - 49, end - 24, end};
    }

    @Override
    public void render(GuiGraphics graphics, int mx, int my, float partialTick) {
        graphics.fill(0, 0, width, height, 0xfb0b1120);
        graphics.fill(0, 0, width, 29, 0xff142039);
        hover = null;
        String key = key(SGKeyMappings.TOGGLE_ARMY);
        String status = ready() ? "Активен для " + key + " · " + state.active().label : ShadowRelease.dataStatus();
        text(graphics, status, PAD, 6, width - 2 * PAD, ready() ? GOLD : TEXT, mx, my);
        if (ready()) {
            String next = state.deployed() > 0 ? " · после отзыва " : " · войдёт по " + key + " ";
            String sizes = "Призвано " + state.deployed() + "/" + state.limit() + next + nextCount;
            sizes += " · " + viewed.label + " " + (viewed == Preset.ALL ? army.size() : draft.size());
            if (dirty()) sizes += " · правки";
            text(graphics, sizes, PAD, 18, width - 2 * PAD, TEXT, mx, my);
        }
        if (showList()) renderList(graphics, mx, my, key);
        if (showCard()) renderCard(graphics, mx, my);
        String selection = "Выделено " + selectionInfo() + " · найдено " + rows.size() +
            (System.nanoTime() < summaryUntil ? " · " + summary : "");
        text(graphics, selection +
            (saving ? " · сохраняется…" : ""), PAD, height - 47, width - 2 * PAD, MUTED, mx, my);
        super.render(graphics, mx, my, partialTick);
        if (hover != null) graphics.renderTooltip(font, hover, mx, my);
    }

    private void renderList(GuiGraphics g, int mx, int my, String key) {
        int[] x = columns();
        g.fill(PAD, 97, listRight(), listEnd(), 0xff111a2b);
        String[] header = {"□", "★", "Имя", "Ур.", "ОЗ", "Атака", "Отр.", "Ст."};
        for (int column = 0; column < header.length; column++) {
            text(g, header[column], x[column] + 2, BODY - 10, x[column + 1] - x[column] - 3, BLUE, mx, my);
        }
        if (mx >= x[7] && mx < x[8] && my >= BODY - 10 && my < BODY) {
            hover = Component.literal("Приоритет призыва · щёлкни для сортировки");
        }
        if (rows.isEmpty()) {
            text(g, army.isEmpty() ? "Армия пуста или ещё синхронизируется" : "По этим фильтрам теней нет",
                PAD + 4, BODY + 2, listRight() - 2 * PAD, MUTED, mx, my);
        }
        int end = Math.min(rows.size(), scroll + pageRows());
        for (int index = scroll; index < end; index++) {
            RowData row = rows.get(index);
            int y = BODY + (index - scroll) * ROW;
            UUID id = row.id();
            boolean checked = marked.contains(id);
            boolean starred = isStar(id);
            boolean next = priority.getOrDefault(id, Integer.MAX_VALUE) < nextCount;
            boolean in = viewed == Preset.ALL || membership.contains(id);
            if (Objects.equals(id, selected)) g.fill(PAD, y, listRight(), y + ROW, 0xff284368);
            else if (index % 2 == 0) g.fill(PAD, y, listRight(), y + ROW, 0xff182438);
            String status = (row.deployed() ? "●" : "") + (next ? "+" : "−") + (in && viewed != Preset.ALL ? "✓" : "");
            String[] values = {checked ? "✓" : "□", starred ? "★" : "☆", row.soldier().name(),
                Integer.toString(row.soldier().level()), Long.toString(row.health()), attack(row.attack()),
                row.soldier().squad() == 0 ? "—" : Formation.squad(row.soldier().squad()), status};
            for (int col = 0; col < values.length; col++) {
                int color = col == 1 ? starred ? GOLD : MUTED : col == 7 ? next ? BLUE : MUTED : TEXT;
                text(g, values[col], x[col] + 2, y + 2, x[col + 1] - x[col] - 3, color, mx, my);
            }
            if (mx >= x[7] && mx < x[8] && my >= y && my < y + ROW) {
                hover = Component.literal((row.deployed() ? "Призван · " : "") +
                    (next ? "Войдёт по " + key : "Резерв") + " · «" + viewed.label + "» " + (in ? "✓" : "—"));
            } else if (mx >= x[1] && mx < x[2] && my >= y && my < y + ROW) {
                hover = Component.literal(starred ? "Снять звезду" : "В избранное");
            }
        }
        if (rows.size() > pageRows() && pageRows() > 0) {
            int track = pageRows() * ROW;
            int thumb = Math.max(4, track * pageRows() / rows.size());
            int y = BODY + (track - thumb) * scroll / (rows.size() - pageRows());
            g.fill(listRight() - 1, y, listRight(), y + thumb, BLUE);
        }
    }

    private void renderCard(GuiGraphics g, int mx, int my) {
        int left = wide() ? listRight() + 8 : PAD;
        int right = width - PAD;
        int bottom = height - 64;
        g.fill(left, 97, right, bottom, 0xff141e32);
        var row = army.get(selected);
        if (row == null) {
            text(g, "Выбери тень в списке", left + 4, 102, right - left - 8, MUTED, mx, my);
            return;
        }
        text(g, row.soldier().name(), left + 4, 102, right - left - 8, GOLD, mx, my);
        var profile = row.profile();
        List<String> details = new ArrayList<>();
        details.add("Ур. " + row.soldier().level() + " · ОЗ " + row.health() + " · атака " + attack(row.attack()));
        details.add("Роль · " + Component.translatable(row.soldier().role().translationKey()).getString());
        details.add("Отряд · " + Formation.squad(row.soldier().squad()));
        String lists = String.join(", ", Arrays.stream(PRESETS).filter(preset -> preset != Preset.ALL)
            .filter(preset -> preset == viewed ? membership.contains(row.id()) :
                state != null && state.roster(preset).contains(row.id())).map(preset -> preset.label).toList());
        details.add(lists.isEmpty() ? "В сохранённых составах —" : "Составы · " + lists);
        details.add("Стиль атаки · " + profile.style());
        details.add("Особый навык · " + Component.translatable(profile.special().translationKey()).getString());
        details.add("Позиция · " + profile.position() + " · совет для отряда " + Formation.squad(profile.squad()));
        details.add("Почему · " + profile.reason());
        var sample = army.get(pinned);
        if (sample != null) {
            details.add("Образец · " + sample.soldier().name());
            details.add(String.format(Locale.ROOT, "Разница · ОЗ %+d · атака %+.1f",
                row.health() - sample.health(), row.attack() - sample.attack()).replace('.', ','));
        }
        int first = 115;
        int capacity = Math.max(0, (bottom - first) / 10);
        var wrapped = details.stream().flatMap(line -> font.split(Component.literal(line), right - left - 10).stream()).toList();
        cardScroll = Mth.clamp(cardScroll, 0, Math.max(0, wrapped.size() - capacity));
        for (int i = cardScroll; i < Math.min(wrapped.size(), cardScroll + capacity); i++) {
            FormattedCharSequence line = wrapped.get(i);
            g.drawString(font, line, left + 4, first + (i - cardScroll) * 10, TEXT, false);
        }
    }

    private static String attack(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value).replace('.', ',');
    }

    private void text(GuiGraphics graphics, String value, int x, int y, int max, int color, int mx, int my) {
        boolean clip = font.width(value) > max;
        String shown = clip ? font.plainSubstrByWidth(value, Math.max(0, max - font.width("…"))) + "…" : value;
        graphics.drawString(font, shown, x, y, color, false);
        if (clip && mx >= x && mx < x + max && my >= y && my < y + 10) hover = Component.literal(value);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (showCard() && (!wide() || x >= listRight()) && y >= 97 && y < height - 61) {
            cardScroll = Math.max(0, cardScroll - (int) Math.signum(vertical) * 3);
            return true;
        }
        if (showList() && x >= PAD && x < listRight() && y >= BODY && y < listEnd()) {
            scroll = Mth.clamp(scroll - (int) Math.signum(vertical) * 3, 0, Math.max(0, rows.size() - pageRows()));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (super.mouseClicked(x, y, button)) return true;
        if (button != 0 || !showList() || x < PAD || x >= listRight()) return false;
        int[] columns = columns();
        if (y >= BODY - 10 && y < BODY) {
            Sort clicked = x >= columns[7] ? Sort.PRIORITY : x >= columns[6] ? null :
                x >= columns[5] ? Sort.ATTACK : x >= columns[4] ? Sort.HEALTH :
                x >= columns[3] ? Sort.LEVEL : x >= columns[2] ? Sort.NAME : null;
            if (clicked != null) {
                ascending = sort == clicked && !ascending;
                sort = clicked;
                filterChanged();
                return true;
            }
        }
        if (y < BODY || y >= BODY + pageRows() * ROW) return false;
        int index = scroll + (int) (y - BODY) / ROW;
        if (index >= rows.size()) return false;
        var row = rows.get(index);
        if (x < columns[1]) mark(index, Screen.hasShiftDown());
        else if (x < columns[2]) ShadowRelease.star(row.soldier());
        else {
            selected = row.id();
            cardScroll = 0;
            updateButtons();
        }
        return true;
    }
}

