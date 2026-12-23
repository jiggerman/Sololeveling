package local.shadowrelease.client.systemui;

import com.mojang.blaze3d.platform.InputConstants;
import com.monarchslegacy.SGConfig;
import com.monarchslegacy.client.SGKeyMappings;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import local.shadowrelease.AriseTargetPayload;
import local.shadowrelease.ShadowExtraction;
import local.shadowrelease.ShadowExtraction.Candidate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

public final class ShadowCards {
    private static final int PADDING = 6;
    private static final int MAX_WIDTH = 154;
    private static final String LANG = "gui.shadowrelease.arise.";

    private record Snapshot(IntegratedServer server, ResourceKey<Level> dimension, int playerId,
                            List<Candidate> candidates) {
        boolean matches(Minecraft client) {
            return client.getSingleplayerServer() == server && client.level.dimension().equals(dimension)
                && client.player.getId() == playerId;
        }
    }

    private record WorldFrame(ClientLevel level, Vec3 eye, float tick, Matrix4f projection) {}

    private record Card(Candidate candidate, ShadowCardLayout layout, String name, String stats, String chance) {}

    private record Hover(ClientLevel level, Candidate candidate, Vec3 eye, Vec3 aim, int width, int height) {}

    private static Snapshot snapshot;
    private static WorldFrame worldFrame;
    private static Hover hover;
    private static final ArrayDeque<AriseTargetPayload> presses = new ArrayDeque<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ShadowCards::publishCandidates);
        NeoForge.EVENT_BUS.addListener(ShadowCards::captureWorld);
        NeoForge.EVENT_BUS.addListener(ShadowCards::drawCards);
        NeoForge.EVENT_BUS.addListener(ShadowCards::key);
        NeoForge.EVENT_BUS.addListener(ShadowCards::mouse);
        NeoForge.EVENT_BUS.addListener(ShadowCards::sendPresses);
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening event) -> clearInput());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            clearInput();
            snapshot = null;
            worldFrame = null;
        });
    }

    private static void publishCandidates(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 4 != 0
            || !(player.getServer() instanceof IntegratedServer server)
            || !server.isSingleplayerOwner(player.getGameProfile())) return;
        var update = new Snapshot(server, player.level().dimension(), player.getId(), ShadowExtraction.candidates(player));
        var client = Minecraft.getInstance();
        client.execute(() -> {
            if (client.getSingleplayerServer() == server) snapshot = update;
        });
    }

    private static void captureWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft client = Minecraft.getInstance();
        hover = null;
        worldFrame = canUse(client) ? new WorldFrame(client.level, event.getCamera().getPosition(),
            event.getCamera().getPartialTickTime(), new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix())) : null;
    }

    private static void drawCards(RenderGuiEvent.Pre event) {
        hover = null;
        WorldFrame frame = worldFrame;
        worldFrame = null;
        Minecraft client = Minecraft.getInstance();
        if (!canUse(client) || frame == null || frame.level() != client.level || snapshot == null
            || !snapshot.matches(client) || snapshot.candidates().isEmpty()) return;

        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Font font = client.font;
        int step = font.lineHeight + 1;
        String hint = SGKeyMappings.ARISE.isUnbound() ? Component.translatable(LANG + "unbound").getString()
            : Component.translatable(LANG + "hint", SGKeyMappings.ARISE.getTranslatedKeyMessage()).getString();
        boolean russian = client.getLanguageManager().getSelected().equals("ru_ru");
        double range = SGConfig.EXTRACTION_RANGE.get();
        var cards = new ArrayList<Card>();
        for (Candidate candidate : snapshot.candidates()) {
            LivingEntity body = currentBody(client.level, candidate);
            if (body == null) continue;
            Vec3 position = body.getPosition(frame.tick());
            Vec3 center = ShadowExtraction.center(body, position);
            if (!ShadowExtraction.inRange(client.player.getEyePosition(frame.tick()), center, range)) continue;
            Vec3 anchor = ShadowExtraction.anchor(body, position);
            String name = body.getName().getString();
            String stats = Component.translatable(LANG + "stats", number(candidate.maxHealth(), russian),
                number(candidate.mana(), russian)).getString();
            String chance = Component.translatable(LANG + "chance", Math.round(candidate.chance() * 100),
                candidate.attempts()).getString();
            int textWidth = Math.max(Math.max(font.width(name), font.width(hint)), Math.max(font.width(stats), font.width(chance)));
            int cardWidth = Math.min(width, Math.min(MAX_WIDTH, Math.max(100, textWidth + 2 * PADDING)));
            ShadowCardLayout layout = ShadowCardLayout.project(candidate.uuid(), frame.projection(),
                anchor.subtract(frame.eye()), width, height, cardWidth, 4 * step + 8);
            if (layout != null && ShadowExtraction.clearLine(client.level, client.player, frame.eye(), anchor)
                && ShadowExtraction.clearLine(client.level, client.player, frame.eye(), center)) {
                cards.add(new Card(candidate, layout, name, stats, chance));
            }
        }

        cards.sort(Comparator.comparing(Card::layout, ShadowCardLayout.PAINT_ORDER));
        Card focused = ShadowCardLayout.atReticle(cards, Card::layout, width, height);
        if (focused != null) {
            Vec3 aim = frame.eye().add(focused.layout().pointAtReticle(new Matrix4f(frame.projection()).invert(), width, height));
            if (ShadowExtraction.clearLine(client.level, client.player, frame.eye(), aim)) {
                hover = new Hover(client.level, focused.candidate(), frame.eye(), aim, width, height);
            } else {
                focused = null;
            }
        }
        for (Card card : cards) drawCard(graphics, font, step, card, hint, card == focused);
    }

    private static void drawCard(GuiGraphics graphics, Font font, int step, Card card, String hint, boolean focused) {
        var rect = card.layout().bounds();
        graphics.fillGradient(rect.x(), rect.y(), rect.right(), rect.bottom(),
            focused ? 0xff12466a : 0xff0a2b49, 0xff07172d);
        MenuSkin.outline(graphics, rect, focused ? MenuSkin.LIGHT : MenuSkin.LINE);
        int left = rect.x() + PADDING;
        int top = rect.y() + 4;
        int available = rect.width() - 2 * PADDING;
        graphics.drawString(font, MenuSkin.fit(font, card.name(), available), left, top, MenuSkin.TEXT, false);
        graphics.drawString(font, MenuSkin.fit(font, card.stats(), available), left, top + step, MenuSkin.MUTED, false);
        graphics.drawString(font, MenuSkin.fit(font, card.chance(), available), left, top + 2 * step, MenuSkin.MUTED, false);
        graphics.hLine(left, rect.right() - PADDING - 1, top + 3 * step - 1, MenuSkin.LINE);
        graphics.drawString(font, MenuSkin.fit(font, hint, available), left, top + 3 * step + 1,
            focused ? MenuSkin.LIGHT : MenuSkin.MUTED, false);
    }

    private static String number(double value, boolean russian) {
        if (value == Math.rint(value)) return Long.toString(Math.round(value));
        String text = String.format(Locale.ROOT, "%.2f", value);
        if (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        return russian ? text.replace('.', ',') : text;
    }

    private static void key(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) press(InputConstants.getKey(event.getKey(), event.getScanCode()));
    }

    private static void mouse(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS) press(InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
    }

    private static void press(InputConstants.Key key) {
        Minecraft client = Minecraft.getInstance();
        Hover target = hover;
        if (!canUse(client) || target == null || !SGKeyMappings.ARISE.isActiveAndMatches(key)
            || target.level() != client.level || target.width() != client.getWindow().getGuiScaledWidth()
            || target.height() != client.getWindow().getGuiScaledHeight()
            || currentBody(client.level, target.candidate()) == null
            || !ShadowExtraction.clearLine(client.level, client.player, target.eye(), target.aim())) return;
        presses.addLast(new AriseTargetPayload(client.level.dimension().location(), client.player.getId(),
            target.candidate().entityId(), target.candidate().uuid()));
    }

    private static void sendPresses(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (!canUse(client)) {
            clearInput();
            return;
        }
        // Send after the normal movement packets, so the stock alignment check sees the current look angle.
        for (AriseTargetPayload target; (target = presses.pollFirst()) != null;) {
            if (target.playerId() == client.player.getId() && target.dimension().equals(client.level.dimension().location())) {
                PacketDistributor.sendToServer(target);
            }
        }
    }

    private static LivingEntity currentBody(ClientLevel level, Candidate candidate) {
        return level.getGameTime() < candidate.expiresAt() && level.getEntity(candidate.entityId()) instanceof LivingEntity body
            && !body.isRemoved() && body.getUUID().equals(candidate.uuid()) ? body : null;
    }

    private static boolean canUse(Minecraft client) {
        return client.getSingleplayerServer() != null && client.level != null && client.player != null && client.player.isAlive()
            && !client.player.isSpectator() && client.getCameraEntity() == client.player && client.options.getCameraType().isFirstPerson()
            && client.screen == null && client.getOverlay() == null && !client.options.hideGui && client.mouseHandler.isMouseGrabbed();
    }

    private static void clearInput() {
        hover = null;
        presses.clear();
    }

    private ShadowCards() {}
}
