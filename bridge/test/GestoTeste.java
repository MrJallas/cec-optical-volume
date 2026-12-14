package tv.sony;

import static tv.sony.Buttons.*;
import static tv.sony.Ports.*;

/** Independent event sequences with a simulated monotonic clock. */
public final class GestoTeste {
    private static int checks;

    private static void expect(Taps t, long now, int expected, String step) {
        int got = t.take(now);
        if (got != expected) throw new AssertionError(step + " at " + now
                + " ms, expected " + expected + ", got " + got);
        checks++;
    }

    private static void release(int source, int key, int ms, int expected) {
        Taps t = new Taps();
        String id = "port " + source + ", key " + key + ", duration " + ms;
        t.accept(source, key, 100);
        expect(t, 101, 0, id);
        for (int elapsed = 200; elapsed < ms; elapsed += 200) {
            t.accept(source, key, 100 + elapsed);
            expect(t, 100 + elapsed, 0, id);
        }
        t.accept(source, -key, 100 + ms);
        expect(t, 101 + ms, expected, id);
        t.accept(source, -key, 102 + ms);
        expect(t, 103 + ms, 0, id);
    }

    private static void handover(int first, int other) {
        Taps t = new Taps();
        t.accept(first, DOWN, 100);
        t.accept(other, DOWN, 154);
        t.accept(other, -DOWN, 228);
        expect(t, 230, 0, "duplicate release");
        t.detach(other);
        t.accept(first, -DOWN, 2100);
        expect(t, 2101, RETURN_TV, "origin still held");
        expect(t, 2102, 0, "single request");

        t.accept(first, DOWN, 3000);
        t.detach(first);
        t.accept(first, -DOWN, 5000);
        expect(t, 5001, 0, "lost origin");
        t.accept(other, DOWN, 5500);
        t.accept(other, -DOWN, 5590);
        expect(t, 5591, DOWN, "first tap after reconnect");

        t.accept(first, DOWN, 6200);
        t.clear();
        t.accept(first, -DOWN, 8400);
        expect(t, 8401, 0, "release after standby");
        t.accept(first, UP, 8700);
        expect(t, 8701, UP, "immediate VOL+");
        t.accept(first, -UP, 8800);
        expect(t, 8801, 0, "VOL+ release");
    }

    public static void main(String[] args) {
        for (int source : new int[]{BT, IR}) {
            for (int ms : new int[]{90, 1499}) release(source, DOWN, ms, DOWN);
            for (int ms : new int[]{1500, 2000, 10000}) release(source, DOWN, ms, RETURN_TV);
            release(source, DOWN, 10001, 0);
            release(source, MUTE, 90, MUTE);
            release(source, MUTE, 2000, 0);
            handover(source, source == BT ? IR : BT);
        }
        System.out.println("Gesture checks passed: " + checks);
    }
}
