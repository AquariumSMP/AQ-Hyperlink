package com.judamar.hyperlink.common.notice;

import java.util.Optional;

/** The one notice on screen: shown for a fixed time, fading out at the end. */
public final class NoticeBoard {
    private final long durationMillis;
    private final long fadeMillis;
    private Notice notice;
    private long shownAt;

    public NoticeBoard(long durationMillis, long fadeMillis) {
        this.durationMillis = durationMillis;
        this.fadeMillis = fadeMillis;
    }

    /** Replaces any notice on screen and restarts the time. */
    public void show(Notice n, long nowMillis) {
        notice = n;
        shownAt = nowMillis;
    }

    public Optional<Notice> current(long nowMillis) {
        return remaining(nowMillis) > 0 ? Optional.of(notice) : Optional.empty();
    }

    /** 1 while fully shown, down to 0 over the last {@code fadeMillis}; 0 when nothing is shown. */
    public float alpha(long nowMillis) {
        long left = remaining(nowMillis);
        if (left <= 0) return 0f;
        return left >= fadeMillis ? 1f : (float) left / fadeMillis;
    }

    public void clear() {
        notice = null;
    }

    private long remaining(long nowMillis) {
        return notice == null ? 0 : shownAt + durationMillis - nowMillis;
    }
}
