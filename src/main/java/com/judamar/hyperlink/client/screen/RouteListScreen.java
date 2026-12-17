package com.judamar.hyperlink.client.screen;

import com.judamar.hyperlink.client.state.ClientState;
import com.judamar.hyperlink.common.catalog.Catalog;
import com.judamar.hyperlink.common.edit.DraftActions;
import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.InvalidRouteException;
import com.judamar.hyperlink.common.model.Msg;
import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.net.ClientMode;
import com.judamar.hyperlink.common.query.PanelCommands;
import com.judamar.hyperlink.common.query.RouteQuery;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.AlwaysSelectedEntryListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

/** The route panel: the catalog on the left and a button for everything {@code /hyperlink} does (RF-017). */
public final class RouteListScreen extends Screen {
    private static final int LIST_TOP = 40;

    private final Catalog catalog = ClientState.catalog();
    private TextFieldWidget search;
    private RouteList list;
    private String query = "";
    private UUID selectedId;
    private int shownRevision = -1;
    private int left; // the panel is 2 * half wide, centred
    private int half;
    private int listBottom;
    private ButtonWidget activate;
    private ButtonWidget deactivate;
    private ButtonWidget newRoute;
    private ButtonWidget importRoute;
    private ButtonWidget edit;
    private ButtonWidget rename;
    private ButtonWidget export;
    private ButtonWidget delete;
    private ButtonWidget[] creation;
    private RouteMapWidget map;
    private Dimension dimension; // null until the first init, then the one the player chose
    private final ButtonWidget[] dimensions = new ButtonWidget[Dimension.values().length];

    public RouteListScreen() {
        super(Text.translatable(Msg.GUI_TITLE));
    }

    @Override
    protected void init() {
        half = Math.min(width / 2 - 6, 200);
        left = width / 2 - half;
        listBottom = height - 112;
        int w = (2 * half - 12) / 4;

        search = new TextFieldWidget(textRenderer, left + 1, 17, half - 4, 18, Text.translatable(Msg.GUI_SEARCH_HINT));
        search.setPlaceholder(Text.translatable(Msg.GUI_SEARCH_HINT));
        search.setMaxLength(Route.MAX_NAME);
        search.setText(query);
        search.setChangedListener(text -> {
            query = text;
            rebuild();
        });
        addDrawableChild(search);
        setInitialFocus(search);
        newRoute = button(Msg.GUI_NEW, column(2, w), 16, w, () -> prompt(Msg.GUI_PROMPT_NAME, "", Route.MAX_NAME,
                PanelCommands::nueva));
        importRoute = button(Msg.GUI_IMPORT, column(3, w), 16, w, () -> prompt(Msg.GUI_PROMPT_FILE, "", 255,
                file -> PanelCommands.importar(file, Optional.empty())));

        list = new RouteList(client, half - 2, height, LIST_TOP, listBottom);
        list.setLeftPos(left);
        list.setRenderBackground(false);
        list.setRenderHorizontalShadows(false);
        addSelectableChild(list);

        if (dimension == null) {
            dimension = client.player == null ? Dimension.OVERWORLD
                    : Dimension.fromWorldId(client.player.getWorld().getRegistryKey().getValue().toString()).orElse(Dimension.OVERWORLD);
        }
        int mapX = left + half + 2;
        int third = (half - 2) / 3;
        for (Dimension d : Dimension.values()) {
            dimensions[d.ordinal()] = addDrawableChild(ButtonWidget.builder(dimensionLabel(d), b -> dimension = d)
                    .dimensions(mapX + d.ordinal() * third, LIST_TOP, third - 1, 16).build());
        }
        map = new RouteMapWidget(mapX, LIST_TOP + 18, half - 2, listBottom - LIST_TOP - 18);

        activate = button(Msg.GUI_ACTIVATE, column(0, w), height - 108, w, this::activateSelected);
        deactivate = button(Msg.GUI_DEACTIVATE, column(1, w), height - 108, w, catalog::deactivate);
        edit = button(Msg.GUI_EDIT, column(2, w), height - 108, w, () -> editTarget().ifPresent(r ->
                client.setScreen(new EditRouteScreen(this, r.id()))));
        rename = button(Msg.GUI_RENAME, column(3, w), height - 108, w, () -> selected().ifPresent(r ->
                prompt(Msg.GUI_PROMPT_NAME, r.name(), Route.MAX_NAME, name -> PanelCommands.renombrar(r.name(), name))));
        export = button(Msg.GUI_EXPORT, column(0, w), height - 86, w, () -> selected().ifPresent(r ->
                PanelActions.send(client, PanelCommands.exportar(r.name()))));
        button(Msg.GUI_MINIMAP, column(2, w), height - 86, w, () -> client.setScreen(new MinimapSettingsScreen(this)));
        delete = button(Msg.GUI_DELETE, column(1, w), height - 86, w, () -> selected().ifPresent(r ->
                PanelActions.confirm(client, this, Text.translatable(Msg.GUI_CONFIRM_DELETE, r.name()),
                        () -> PanelActions.send(client, PanelCommands.borrar(r.name())))));

        creation = new ButtonWidget[] {
                button(Msg.GUI_POINT_HERE, column(0, w), height - 54, w, () -> sendAndClose(PanelCommands.punto())),
                button(Msg.GUI_SEGMENT, column(1, w), height - 54, w, () -> sendAndClose(PanelCommands.tramo())),
                button(Msg.GUI_UNDO, column(2, w), height - 54, w, () -> PanelActions.send(client, PanelCommands.deshacer())),
                button(Msg.GUI_FINISH, column(3, w), height - 54, w, () -> PanelActions.send(client, PanelCommands.terminar())),
                button(Msg.GUI_CANCEL, column(0, w), height - 22, w, () -> PanelActions.confirm(client, this,
                        Text.translatable(Msg.GUI_CONFIRM_CANCEL),
                        () -> PanelActions.send(client, PanelCommands.cancelar())))};
        button(Msg.GUI_CLOSE, column(3, w), height - 22, w, this::close);

        rebuild();
        updateButtons();
    }

    private int column(int i, int buttonWidth) {
        return left + i * (buttonWidth + 4);
    }

    private ButtonWidget button(String key, int x, int y, int w, Runnable action) {
        return addDrawableChild(ButtonWidget.builder(Text.translatable(key), b -> action.run())
                .dimensions(x, y, w, 20).build());
    }

    /** The chosen dimension is bracketed, so it does not rest on colour. */
    private Text dimensionLabel(Dimension d) {
        Text name = Text.translatable(switch (d) {
            case OVERWORLD -> Msg.GUI_DIM_OVERWORLD_SHORT;
            case NETHER -> Msg.GUI_DIM_NETHER_SHORT;
            case END -> Msg.GUI_DIM_END_SHORT;
        });
        return d == dimension ? Text.literal("[").append(name).append("]") : name;
    }

    private boolean draftShown() {
        return ClientState.draft().isPresent()
                && (ClientState.draftFocus() || selected().or(catalog::active).isEmpty());
    }

    private Optional<Route> shownRoute() {
        return draftShown() ? ClientState.draft() : selected().or(catalog::active);
    }

    private Optional<Route> editTarget() {
        return draftShown() ? ClientState.draft() : selected().or(ClientState::draft);
    }

    private void prompt(String titleKey, String initial, int maxLength, Function<String, Optional<String>> command) {
        client.setScreen(new TextPromptScreen(this, Text.translatable(titleKey), initial, maxLength,
                text -> PanelActions.send(client, command.apply(text))));
    }

    private void sendAndClose(Optional<String> command) {
        if (PanelActions.send(client, command)) close();
    }

    Optional<Route> selected() {
        return Optional.ofNullable(list.getSelectedOrNull()).map(row -> row.route);
    }

    private void activateSelected() {
        selected().ifPresent(r -> {
            try {
                catalog.activate(r.name());
            } catch (InvalidRouteException e) {
                // the route vanished between the click and now; the rebuild drops it
            }
            rebuild();
        });
    }

    private void rebuild() {
        list.show(RouteQuery.search(catalog.all(), query), catalog.active().map(Route::id));
        shownRevision = catalog.revision();
    }

    private void updateButtons() {
        boolean modify = ClientState.canModify();
        boolean selected = list.getSelectedOrNull() != null;
        activate.active = selected;
        deactivate.active = catalog.active().isPresent();
        DraftActions actions = DraftActions.of(ClientState.draft());
        newRoute.active = modify && actions.start();
        importRoute.active = modify;
        edit.active = modify && editTarget().isPresent();
        rename.active = modify && selected;
        export.active = modify && selected;
        delete.active = modify && selected;
        boolean[] applies = {actions.point(), actions.segment(), actions.undo(), actions.finish(), actions.cancel()};
        for (int i = 0; i < creation.length; i++) creation[i].active = modify && applies[i];
        for (Dimension d : Dimension.values()) dimensions[d.ordinal()].setMessage(dimensionLabel(d));
    }

    @Override
    public void tick() {
        search.tick();
        if (catalog.revision() != shownRevision) rebuild();
        updateButtons();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        // the list draws rows that are only partly inside it
        context.enableScissor(left, LIST_TOP, left + half - 2, listBottom);
        list.render(context, mouseX, mouseY, delta);
        context.disableScissor();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 4, 0xFFFFFF);
        Text status = ClientState.draft().map(d -> {
            var last = d.segments().get(d.segments().size() - 1);
            return Text.translatable(Msg.GUI_DRAFT_STATUS, d.name(), d.segments().size(), last.points().size());
        }).orElseGet(() -> Text.translatable(Msg.GUI_NO_DRAFT));
        context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(
                Text.translatable(Msg.GUI_CREATION).getString() + " " + status.getString(), 2 * half),
                left, height - 64, 0xAAAAAA);
        PanelActions.drawReply(context, textRenderer, left, height - 32, 2 * half);
        if (list.isEmpty()) {
            boolean local = ClientState.mode() == ClientMode.LOCAL_NO_SERVER_MOD || ClientState.mode() == ClientMode.LOCAL_INCOMPATIBLE;
            int y = LIST_TOP + 4;
            for (var line : textRenderer.wrapLines(Text.translatable(local ? Msg.GUI_NO_SERVER_MOD : Msg.GUI_NO_ROUTES), half - 8)) {
                context.drawTextWithShadow(textRenderer, line, left + 4, y, 0xAAAAAA);
                y += 10;
            }
        }
        map.show(shownRoute(), dimension);
        map.render(context, textRenderer, delta);
        super.render(context, mouseX, mouseY, delta);
    }

    private final class RouteList extends AlwaysSelectedEntryListWidget<RouteList.Row> {
        RouteList(MinecraftClient client, int width, int height, int top, int bottom) {
            super(client, width, height, top, bottom, 20);
        }

        boolean isEmpty() {
            return children().isEmpty();
        }

        @Override
        public int getRowWidth() {
            return width - 12;
        }

        @Override
        protected int getScrollbarPositionX() {
            return right - 6;
        }

        @Override
        public void setSelected(Row row) {
            super.setSelected(row);
            if (row != null) selectedId = row.route.id();
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            boolean handled = super.keyPressed(keyCode, scanCode, modifiers);
            if (handled) ClientState.setDraftFocus(false);
            return handled;
        }

        /** Replaces the rows, keeping the selection when that route is still listed. */
        void show(List<Route> routes, Optional<UUID> active) {
            Optional<UUID> selected = Optional.ofNullable(selectedId);
            setSelected(null);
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
            public void render(DrawContext context, int index, int y, int x, int entryWidth, int entryHeight,
                               int mouseX, int mouseY, boolean hovered, float tickDelta) {
                String mark = active ? "★ " : "";
                context.drawTextWithShadow(textRenderer, textRenderer.trimToWidth(mark + route.name(), entryWidth - 6),
                        x + 2, y, active ? 0x55FF55 : 0xFFFFFF);
                context.drawTextWithShadow(textRenderer, Text.translatable(Msg.GUI_SEGMENTS, route.segments().size()),
                        x + 2, y + 9, 0x909090);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                ClientState.setDraftFocus(false);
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
