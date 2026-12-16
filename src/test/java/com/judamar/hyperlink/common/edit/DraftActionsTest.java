package com.judamar.hyperlink.common.edit;

import static com.judamar.hyperlink.TestRoutes.*;
import static org.junit.jupiter.api.Assertions.*;

import com.judamar.hyperlink.common.model.Dimension;
import com.judamar.hyperlink.common.model.Route;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DraftActionsTest {
    @Test
    void no_draft_only_start() {
        assertEquals(new DraftActions(true, false, false, false, false, false), DraftActions.of(Optional.empty()));
    }

    @Test
    void fresh_draft() {
        Route d = route("d", Route.Status.DRAFT, seg(Dimension.OVERWORLD));
        assertEquals(new DraftActions(false, true, false, false, false, true), DraftActions.of(Optional.of(d)));
    }

    @Test
    void two_points_can_close_segment_and_finish() {
        Route d = route("d", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 2));
        assertEquals(new DraftActions(false, true, true, true, true, true), DraftActions.of(Optional.of(d)));
    }

    @Test
    void empty_trailing_segment_can_undo_but_not_finish() {
        Route d = route("d", Route.Status.DRAFT, segOf(Dimension.OVERWORLD, 2), seg(Dimension.NETHER));
        assertEquals(new DraftActions(false, true, false, true, false, true), DraftActions.of(Optional.of(d)));
    }
}
