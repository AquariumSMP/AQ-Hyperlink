package com.judamar.hyperlink.common.model;

/** Translation keys (assets/hyperlink/lang/es_es.json) for every reason a route can be rejected. */
public final class Errors {
    private Errors() {}

    public static final String NAME_EMPTY = "hyperlink.error.name_empty";
    public static final String NAME_TOO_LONG = "hyperlink.error.name_too_long";
    public static final String NAME_TAKEN = "hyperlink.error.name_taken";
    public static final String POINT_OUT_OF_RANGE = "hyperlink.error.point_out_of_range";
    public static final String POINT_MALFORMED = "hyperlink.error.point_malformed";
    public static final String SEGMENT_TOO_SHORT = "hyperlink.error.segment_too_short";
    public static final String SEGMENT_SAME_DIMENSION = "hyperlink.error.segment_same_dimension";
    public static final String ROUTE_EMPTY = "hyperlink.error.route_empty";
    public static final String TOO_MANY_POINTS = "hyperlink.error.too_many_points";
    public static final String VERSION_INVALID = "hyperlink.error.version_invalid";
    public static final String DIMENSION_UNKNOWN = "hyperlink.error.dimension_unknown";
    public static final String JSON_MALFORMED = "hyperlink.error.json_malformed";
    public static final String JSON_MISSING_FIELD = "hyperlink.error.json_missing_field";
    public static final String SCHEMA_NEWER = "hyperlink.error.schema_newer";
    public static final String NO_DRAFT = "hyperlink.error.no_draft";
    public static final String DRAFT_OPEN = "hyperlink.error.draft_open";
    public static final String POINT_WRONG_DIMENSION = "hyperlink.error.point_wrong_dimension";
    public static final String POINT_DUPLICATE = "hyperlink.error.point_duplicate";
    public static final String NOTHING_TO_UNDO = "hyperlink.error.nothing_to_undo";
    /** Args: min, max. */
    public static final String POINT_INDEX_INVALID = "hyperlink.error.point_index_invalid";
    /** Args: min, max. */
    public static final String SEGMENT_INDEX_INVALID = "hyperlink.error.segment_index_invalid";
    public static final String ROUTE_NOT_FOUND = "hyperlink.error.route_not_found";
    public static final String PLAYER_ONLY = "hyperlink.error.player_only";
    public static final String DIMENSION_UNSUPPORTED = "hyperlink.error.dimension_unsupported";
    public static final String IO_ERROR = "hyperlink.error.io_error";
    /** Args: min, max. */
    public static final String PAGE_INVALID = "hyperlink.error.page_invalid";
    public static final String FILE_NAME_INVALID = "hyperlink.error.file_name_invalid";
    public static final String FILE_NOT_FOUND = "hyperlink.error.file_not_found";
    public static final String FILE_TOO_BIG = "hyperlink.error.file_too_big";
}
