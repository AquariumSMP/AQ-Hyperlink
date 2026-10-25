package com.judamar.hyperlink.client.hud;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.config.HyperlinkConfig;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.notice.ArrivalTracker;
import com.judamar.hyperlink.common.notice.Notice;
import com.judamar.hyperlink.common.notice.NoticeBoard;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Feeds the {@link ArrivalTracker} every client tick with the player's position and dimension, and draws the
 * resulting notice (RF-021, RF-022) near the top of the screen for the configured time.
 */
public final class HudNotices {
    private HudNotices() {}

    private static final Logger LOGGER = LoggerFactory.getLogger("hyperlink");
    private static final long FADE_MILLIS = 1_000;

    private static ArrivalTracker tracker;
    private static NoticeBoard board;
    private static UUID lastActive;

    public static void register() {
        HyperlinkConfig config = HyperlinkConfig.load(FabricLoader.getInstance().getConfigDir().resolve("hyperlink.json"),
                message -> LOGGER.warn("Hyperlink: config/hyperlink.json: {}", message));
        tracker = new ArrivalTracker(config.arrivalRadius());
        board = new NoticeBoard(config.noticeSeconds() * 1_000L, FADE_MILLIS);
        ClientTickEvents.END_CLIENT_TICK.register(HudNotices::tick);
        HudRenderCallback.EVENT.register(HudNotices::render);
    }

    /** Forgets what was reached and hides the notice: on activation changes, joining and leaving. */
    public static void reset() {
        if (tracker == null) return;
        tracker.reset();
        board.clear();
        lastActive = null;
    }

    private static void tick(MinecraftClient client) {
        if (tracker == null) return;
        if (client.player == null || client.world == null) {
            reset();
            return;
        }
        Route active = ClientState.catalog().active().orElse(null);
        UUID activeId = active == null ? null : active.id();
        if (!java.util.Objects.equals(activeId, lastActive)) board.clear(); // deactivated, deleted or replaced
        lastActive = activeId;

        Dimension dim = Dimension.fromWorldId(client.world.getRegistryKey().getValue().toString()).orElse(null);
        tracker.update(active, dim, client.player.getX(), client.player.getY(), client.player.getZ())
                .ifPresent(notice -> board.show(notice, System.currentTimeMillis()));
    }

    private static void render(MatrixStack matrices, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (board == null || client.options.hudHidden) return;
        long now = System.currentTimeMillis();
        Optional<Notice> current = board.current(now);
        if (current.isEmpty()) return;
        float alpha = board.alpha(now);
        int a = (int) (alpha * 255);
        if (a <= 3) return; // the font renderer drops text with a nearly transparent colour

        Notice notice = current.get();
        TextRenderer font = client.textRenderer;
        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();
        List<OrderedText> lines = font.wrapLines(text(notice), Math.max(40, Math.min(screenW - 40, 360)));
        int lineH = font.fontHeight + 2;
        int boxW = lines.stream().mapToInt(font::getWidth).max().orElse(0) + 12;
        int boxH = lines.size() * lineH + 8;
        int x = (screenW - boxW) / 2;
        int y = screenH / 4;

        DrawableHelper.fill(matrices, x, y, x + boxW, y + boxH, ((int) (alpha * 160)) << 24);
        int rgb = notice.kind() == Notice.Kind.DESTINATION ? 0x55FF55 : 0xFFFFFF;
        int ty = y + 5;
        for (OrderedText line : lines) {
            font.drawWithShadow(matrices, line, x + (boxW - font.getWidth(line)) / 2f, ty, (a << 24) | rgb);
            ty += lineH;
        }
    }

    private static Text text(Notice notice) {
        if (notice.kind() == Notice.Kind.DESTINATION) return Text.translatable(Msg.NOTICE_DESTINATION, notice.routeName());
        Point next = notice.next();
        return Text.translatable(Msg.NOTICE_SEGMENT_END, notice.segment(),
                Text.translatable(Msg.dimension(notice.nextDimension())), next.x(), next.y(), next.z());
    }
}
