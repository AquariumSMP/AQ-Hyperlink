package com.judamar.hyperlink.common.edit;

import com.judamar.hyperlink.common.model.Route;
import com.judamar.hyperlink.common.model.Segment;
import java.util.Optional;

/** Which creation commands {@link RouteService} would accept for this draft, to grey out the others. */
public record DraftActions(boolean start, boolean point, boolean segment, boolean undo, boolean finish, boolean cancel) {
    public static DraftActions of(Optional<Route> draft) {
        if (draft.isEmpty()) return new DraftActions(true, false, false, false, false, false);
        var segments = draft.get().segments();
        Segment last = segments.get(segments.size() - 1);
        return new DraftActions(false, true,
                last.points().size() >= Route.MIN_POINTS_PER_CLOSED_SEGMENT,
                !last.points().isEmpty() || segments.size() > 1,
                segments.stream().allMatch(s -> s.points().size() >= Route.MIN_POINTS_PER_CLOSED_SEGMENT),
                true);
    }
}
