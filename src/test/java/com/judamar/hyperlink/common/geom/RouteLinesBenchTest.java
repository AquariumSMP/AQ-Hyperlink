package com.judamar.hyperlink.common.geom;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** A smoke bench for the CPU half of RNF-006 (1 ms per frame for 5,000 points); the GL half is measured in game. */
class RouteLinesBenchTest {
    private static Polyline zigZag(int n) {
        int[] xs = new int[n];
        int[] zs = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = i * 3;
            zs[i] = (i % 2) * 40;
        }
        return new Polyline(xs, zs);
    }

    private static double meanMicros(Polyline line) {
        float[] out = new float[RouteLines.maxFloats(line)];
        for (int i = 0; i < 2_000; i++) RouteLines.lineQuads(line, 7.5, 3.5, 0.5, -1e9, -1e9, 1e9, 1e9, out, 0);
        long start = System.nanoTime();
        int runs = 2_000;
        for (int i = 0; i < runs; i++) RouteLines.lineQuads(line, 7.5, 3.5, 0.5, -1e9, -1e9, 1e9, 1e9, out, 0);
        return (System.nanoTime() - start) / 1_000.0 / runs;
    }

    @Test
    void fiveThousandPointsBuildInUnderAMillisecond() {
        double micros = meanMicros(zigZag(5_000));
        System.out.printf("lineQuads, 5,000 points: %.1f us%n", micros);
        assertTrue(micros < 1_000, "mean " + micros + " us");
    }

    @Test
    void tenThousandPointsBuildInUnderTwoMilliseconds() {
        double micros = meanMicros(zigZag(10_000));
        System.out.printf("lineQuads, 10,000 points: %.1f us%n", micros);
        assertTrue(micros < 2_000, "mean " + micros + " us");
    }
}
