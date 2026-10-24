package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.catalog.Catalog;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.ClientMode;
import com.judamar.hyperlink.common.query.RouteQuery;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.AlwaysSelectedEntryListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

/** Lists the catalog, filters it as you type, and activates the selected route (RF-017). Opened by {@code /hyperlink}. */
public final class RouteListScreen extends Screen {
    private static final int TOP = 56;

    private final Catalog catalog = ClientState.catalog();
    private TextFieldWidget search;
    private RouteList list;
    private ButtonWidget activate;
    private ButtonWidget deactivate;
    private int shownRevision = -1;

    public RouteListScreen() {
        super(Text.translatable(Msg.GUI_TITLE));
    }

    @Override
    protected void init() {
        search = new TextFieldWidget(textRenderer, width / 2 - 100, 28, 200, 20, Text.translatable(Msg.GUI_SEARCH_HINT));
        search.setPlaceholder(Text.translatable(Msg.GUI_SEARCH_HINT));
        search.setChangedListener(text -> rebuild());
        addDrawableChild(search);
        setInitialFocus(search);

        list = new RouteList(client, width, height, TOP, height - 40);
        addSelectableChild(list);

        activate = addDrawableChild(ButtonWidget.builder(Text.translatable(Msg.GUI_ACTIVATE), b -> activateSelected())
                .dimensions(width / 2 - 155, height - 28, 100, 20).build());
        deactivate = addDrawableChild(ButtonWidget.builder(Text.translatable(Msg.GUI_DEACTIVATE), b -> catalog.deactivate())
                .dimensions(width / 2 - 50, height - 28, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable(Msg.GUI_CLOSE), b -> close())
                .dimensions(width / 2 + 55, height - 28, 100, 20).build());
        rebuild();
    }

    private void activateSelected() {
        RouteList.Row row = list.getSelectedOrNull();
        if (row == null) return;
        try {
            catalog.activate(row.route.name());
            close();
        } catch (InvalidRouteException e) {
            rebuild(); // the route vanished between the click and now
        }
    }

    private void rebuild() {
        list.show(RouteQuery.search(catalog.all(), search.getText()), catalog.active().map(Route::id));
        shownRevision = catalog.revision();
    }

    @Override
    public void tick() {
        search.tick();
        if (catalog.revision() != shownRevision) rebuild();
        activate.active = list.getSelectedOrNull() != null;
        deactivate.active = catalog.active().isPresent();
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        renderBackground(matrices);
        list.render(matrices, mouseX, mouseY, delta);
        drawCenteredTextWithShadow(matrices, textRenderer, title, width / 2, 12, 0xFFFFFF);
        if (list.isEmpty()) {
            boolean local = ClientState.mode() == ClientMode.LOCAL_NO_SERVER_MOD || ClientState.mode() == ClientMode.LOCAL_INCOMPATIBLE;
            drawCenteredTextWithShadow(matrices, textRenderer,
                    Text.translatable(local ? Msg.GUI_NO_SERVER_MOD : Msg.GUI_NO_ROUTES), width / 2, (TOP + height - 40) / 2, 0xAAAAAA);
        }
        super.render(matrices, mouseX, mouseY, delta);
    }

    private final class RouteList extends AlwaysSelectedEntryListWidget<RouteList.Row> {
        RouteList(MinecraftClient client, int width, int height, int top, int bottom) {
            super(client, width, height, top, bottom, 20);
        }

        boolean isEmpty() {
            return children().isEmpty();
        }

        /** Replaces the rows, keeping the selection when that route is still listed. */
        void show(List<Route> routes, Optional<UUID> active) {
            Optional<UUID> selected = Optional.ofNullable(getSelectedOrNull()).map(r -> r.route.id());
            clearEntries();
            for (Route r : routes) {
                Row row = new Row(r, active.filter(r.id()::equals).isPresent());
                addEntry(row);
                if (selected.filter(r.id()::equals).isPresent()) setSelected(row);
            }
        }

        private final class Row extends AlwaysSelectedEntryListWidget.Entry<Row> {
            final Route route;
            private final boolean active;

            Row(Route route, boolean active) {
                this.route = route;
                this.active = active;
            }

            @Override
            public void render(MatrixStack matrices, int index, int y, int x, int entryWidth, int entryHeight,
                               int mouseX, int mouseY, boolean hovered, float tickDelta) {
                String mark = active ? "★ " : "";
                textRenderer.drawWithShadow(matrices, mark + route.name(), x + 4, y + 2, active ? 0x55FF55 : 0xFFFFFF);
                textRenderer.drawWithShadow(matrices, Text.translatable(Msg.GUI_SEGMENTS, route.segments().size()),
                        x + 4, y + 11, 0x909090);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                setSelected(this);
                return true;
            }

            @Override
            public Text getNarration() {
                return Text.literal(route.name());
            }
        }
    }
}
