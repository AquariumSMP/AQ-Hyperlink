package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Point;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.query.PanelCommands;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.AlwaysSelectedEntryListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

/** The points of one route, segment by segment, and the buttons that edit them. Indexes are 1-based. */
final class EditRouteScreen extends Screen {
    private static final int LIST_TOP = 24;

    private final Screen parent;
    private final UUID routeId;
    private PointList list;
    private Route shown;
    private int selectedSegment; // 0 = no point selected
    private int selectedPoint;
    private ButtonWidget moveHere;
    private ButtonWidget moveTo;
    private ButtonWidget insert;
    private ButtonWidget deletePoint;
    private ButtonWidget deleteSegment;

    EditRouteScreen(Screen parent, UUID routeId) {
        super(Text.translatable(Msg.GUI_EDIT_TITLE, ""));
        this.parent = parent;
        this.routeId = routeId;
    }

    private Optional<Route> route() {
        return ClientState.catalog().get(routeId)
                .or(() -> ClientState.draft().filter(d -> d.id().equals(routeId)));
    }

    @Override
    protected void init() {
        list = new PointList(client, width, height, LIST_TOP, height - 64);
        addSelectableChild(list);
        int x = width / 2 - 154;
        moveHere = button(Msg.GUI_MOVE_HERE, x, height - 50, () -> onPoint((r, s) ->
                PanelCommands.moverAqui(r.name(), s, selectedPoint)));
        moveTo = button(Msg.GUI_MOVE_TO, x + 104, height - 50, this::promptPosition);
        insert = button(Msg.GUI_INSERT_HERE, x + 208, height - 50, this::insertHere);
        deletePoint = button(Msg.GUI_DELETE_POINT, x, height - 26, () -> onPoint((r, s) ->
                PanelCommands.borrarPunto(r.name(), s, selectedPoint)));
        deleteSegment = button(Msg.GUI_DELETE_SEGMENT, x + 104, height - 26, () -> route().ifPresent(r -> {
            int segment = selectedSegment;
            PanelActions.confirm(client, this, Text.translatable(Msg.GUI_CONFIRM_DELETE_SEGMENT, segment, r.name()),
                    () -> PanelActions.send(client, PanelCommands.borrarTramo(r.name(), segment)));
        }));
        button(Msg.GUI_CLOSE, x + 208, height - 26, this::close);
        shown = null;
        refresh();
    }

    private ButtonWidget button(String key, int x, int y, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.translatable(key), b -> action.run())
                .dimensions(x, y, 100, 20).build());
    }

    private void onPoint(BiFunction<Route, Integer, Optional<String>> command) {
        route().ifPresent(r -> PanelActions.send(client, command.apply(r, selectedSegment)));
    }

    /** Before the selected point, or at the end of the last segment. */
    private void insertHere() {
        route().ifPresent(r -> {
            boolean selected = selectedSegment > 0;
            int segment = selected ? selectedSegment : r.segments().size();
            int at = selected ? selectedPoint : r.segments().get(segment - 1).points().size() + 1;
            PanelActions.send(client, PanelCommands.insertarAqui(r.name(), segment, at));
        });
    }

    private void promptPosition() {
        route().ifPresent(r -> {
            int segment = selectedSegment;
            int point = selectedPoint;
            Point old = r.segments().get(segment - 1).points().get(point - 1);
            client.setScreen(new TextPromptScreen(this, Text.translatable(Msg.GUI_PROMPT_XYZ),
                    old.x() + " " + old.y() + " " + old.z(), 40, text -> PanelCommands.parseXyz(text).ifPresentOrElse(
                    p -> PanelActions.send(client, PanelCommands.moverA(r.name(), segment, point, p[0], p[1], p[2])),
                    () -> PanelActions.error(client, Text.translatable(Msg.GUI_BAD_XYZ)))));
        });
    }

    /** Rebuilds when the route changed under us (the server's answer, or another player's edit). */
    private void refresh() {
        Route now = route().orElse(null);
        if (now == null) {
            client.setScreen(parent);
            return;
        }
        if (now != shown) {
            shown = now;
            list.show(now);
        }
        boolean modify = ClientState.canModify();
        boolean point = selectedSegment > 0;
        moveHere.active = modify && point;
        moveTo.active = modify && point;
        deletePoint.active = modify && point;
        deleteSegment.active = modify && point;
        insert.active = modify;
    }

    @Override
    public void tick() {
        refresh();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.enableScissor(0, LIST_TOP, width, height - 64);
        list.render(context, mouseX, mouseY, delta);
        context.disableScissor();
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable(Msg.GUI_EDIT_TITLE, shown == null ? "" : shown.name()), width / 2, 8, 0xFFFFFF);
        PanelActions.drawReply(context, textRenderer, width / 2 - 154, height - 61, 308);
        super.render(context, mouseX, mouseY, delta);
    }

    private final class PointList extends AlwaysSelectedEntryListWidget<PointList.Row> {
        PointList(MinecraftClient client, int width, int height, int top, int bottom) {
            super(client, width, height, top, bottom, 12);
            setRenderBackground(false);
            setRenderHorizontalShadows(false);
        }

        @Override
        public void setSelected(Row row) {
            super.setSelected(row);
            selectedSegment = row == null ? 0 : row.segment;
            selectedPoint = row == null ? 0 : row.index;
        }

        /** Keeps the selection by position: segment and point number. */
        void show(Route route) {
            int segment = selectedSegment;
            int point = selectedPoint;
            setSelected(null);
            clearEntries();
            for (int s = 1; s <= route.segments().size(); s++) {
                var points = route.segments().get(s - 1).points();
                for (int n = 1; n <= points.size(); n++) {
                    Row row = new Row(s, n, points.get(n - 1));
                    addEntry(row);
                    if (s == segment && n == point) setSelected(row);
                }
            }
            setScrollAmount(getScrollAmount()); // clamp after rows went away
        }

        private final class Row extends AlwaysSelectedEntryListWidget.Entry<Row> {
            private final int segment;
            private final int index;
            private final Text label;

            Row(int segment, int index, Point p) {
                this.segment = segment;
                this.index = index;
                this.label = Text.translatable(Msg.GUI_POINT_ROW, segment, index, p.x(), p.y(), p.z());
            }

            @Override
            public void render(DrawContext context, int i, int y, int x, int entryWidth, int entryHeight,
                               int mouseX, int mouseY, boolean hovered, float tickDelta) {
                context.drawTextWithShadow(textRenderer, label, x + 2, y, 0xFFFFFF);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                setSelected(this);
                return true;
            }

            @Override
            public Text getNarration() {
                return label;
            }
        }
    }
}
