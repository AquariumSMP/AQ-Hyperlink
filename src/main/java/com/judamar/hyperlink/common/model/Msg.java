package com.judamar.hyperlink.common.model;

/** Translation keys (assets/hyperlink/lang/es_es.json) for the success replies of the commands. */
public final class Msg {
    private Msg() {}

    public static final String DRAFT_STARTED = "hyperlink.msg.draft_started";
    public static final String POINT_ADDED = "hyperlink.msg.point_added";
    public static final String SEGMENT_CLOSED = "hyperlink.msg.segment_closed";
    public static final String UNDONE = "hyperlink.msg.undone";
    public static final String ROUTE_FINISHED = "hyperlink.msg.route_finished";
    public static final String DRAFT_CANCELLED = "hyperlink.msg.draft_cancelled";
    public static final String CONFIRM_REQUIRED = "hyperlink.msg.confirm_required";
    public static final String POINT_EDITED = "hyperlink.msg.point_edited";
    public static final String POINT_DELETED = "hyperlink.msg.point_deleted";
    public static final String POINT_INSERTED = "hyperlink.msg.point_inserted";
    public static final String SEGMENT_DELETED = "hyperlink.msg.segment_deleted";
    public static final String ROUTE_RENAMED = "hyperlink.msg.route_renamed";
    public static final String ROUTE_DELETED = "hyperlink.msg.route_deleted";
    public static final String LIST_HEADER = "hyperlink.msg.list_header";
    public static final String LIST_ENTRY = "hyperlink.msg.list_entry";
    public static final String LIST_EMPTY = "hyperlink.msg.list_empty";
    public static final String SEARCH_EMPTY = "hyperlink.msg.search_empty";
    public static final String ACTIVATED = "hyperlink.msg.activated";
    public static final String DEACTIVATED = "hyperlink.msg.deactivated";
    public static final String NOTHING_ACTIVE = "hyperlink.msg.nothing_active";
    public static final String EXPORTED = "hyperlink.msg.exported";
    public static final String IMPORTED = "hyperlink.msg.imported";
    public static final String GUI_TITLE = "hyperlink.msg.gui_title";
    public static final String GUI_SEARCH_HINT = "hyperlink.msg.gui_search_hint";
    public static final String GUI_ACTIVATE = "hyperlink.msg.gui_activate";
    public static final String GUI_DEACTIVATE = "hyperlink.msg.gui_deactivate";
    public static final String GUI_SEGMENTS = "hyperlink.msg.gui_segments";
    public static final String GUI_CLOSE = "hyperlink.msg.gui_close";
    public static final String GUI_NO_ROUTES = "hyperlink.msg.gui_no_routes";
    public static final String GUI_NO_SERVER_MOD = "hyperlink.msg.gui_no_server_mod";
    public static final String SYNC_INCOMPATIBLE = "hyperlink.msg.sync_incompatible";
    public static final String NOTICE_SEGMENT_END = "hyperlink.msg.notice_segment_end";
    public static final String NOTICE_DESTINATION = "hyperlink.msg.notice_destination";
    public static final String DIM_OVERWORLD = "hyperlink.msg.dim_overworld";
    public static final String DIM_NETHER = "hyperlink.msg.dim_nether";
    public static final String DIM_END = "hyperlink.msg.dim_end";

    /** The translation key for a dimension's name, with its article ("el Nether"). */
    public static String dimension(Dimension dim) {
        return switch (dim) {
            case OVERWORLD -> DIM_OVERWORLD;
            case NETHER -> DIM_NETHER;
            case END -> DIM_END;
        };
    }
}
