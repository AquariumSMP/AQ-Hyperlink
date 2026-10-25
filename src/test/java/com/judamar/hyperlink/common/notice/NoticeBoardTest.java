package com.judamar.hyperlink.common.notice;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NoticeBoardTest {
    private static final Notice A = Notice.destination("A");
    private static final Notice B = Notice.destination("B");

    @Test
    void showsForExactlyTheDuration() {
        NoticeBoard board = new NoticeBoard(10_000, 1_000);
        assertTrue(board.current(0).isEmpty());
        board.show(A, 1_000);
        assertEquals(A, board.current(1_000).orElseThrow());
        assertEquals(A, board.current(10_999).orElseThrow());
        assertTrue(board.current(11_000).isEmpty());
    }

    @Test
    void aNewerNoticeReplacesAndRestartsTheTime() {
        NoticeBoard board = new NoticeBoard(10_000, 1_000);
        board.show(A, 0);
        board.show(B, 5_000);
        assertEquals(B, board.current(14_999).orElseThrow());
        assertTrue(board.current(15_000).isEmpty());
    }

    @Test
    void fadesLinearlyDuringTheLastPart() {
        NoticeBoard board = new NoticeBoard(10_000, 1_000);
        assertEquals(0f, board.alpha(0));
        board.show(A, 0);
        assertEquals(1f, board.alpha(5_000));
        assertEquals(1f, board.alpha(9_000));
        assertEquals(0.5f, board.alpha(9_500), 1e-6);
        assertEquals(0f, board.alpha(10_000));
    }

    @Test
    void clearEmptiesIt() {
        NoticeBoard board = new NoticeBoard(10_000, 1_000);
        board.show(A, 0);
        board.clear();
        assertTrue(board.current(1).isEmpty());
        assertEquals(0f, board.alpha(1));
    }
}
