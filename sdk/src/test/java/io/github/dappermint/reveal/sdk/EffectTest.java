package io.github.dappermint.reveal.sdk;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.Random;

public final class EffectTest {
    @Test public void progressComposesAndWraps() {
        Frame signal = Frame.BLACK.with(3, 0xffaa00bb).progress(6, 4, 37.5, 0xffffff, true);
        assertArrayEquals(new int[]{0x808080,0xffffff,0,0xaa00bb,0,0,0,0}, signal.colors());
        assertEquals(signal, signal.rotate(3).rotate(-3));
        assertEquals(Frame.fill(7), Frame.progress(100, 7, false));
        assertEquals(Frame.BLACK, Frame.progress(0, 7, true));
        assertEquals(Frame.BLACK.arc(7, 2, 0xff), Frame.BLACK.with(7, 0xff).with(0, 0xff));
    }

    @Test public void exactStepAndLoopBoundaries() {
        Frame white = Frame.fill(-1);
        Effect e = new Effect.Builder().fade(Frame.BLACK, white, 200)
                .hold(white, 300).repeat(2).build();
        assertEquals(Frame.BLACK, e.sample(-1));
        assertEquals(white.dim(0.5), e.sample(100));
        assertEquals(white, e.sample(200));
        assertEquals(Frame.BLACK, e.sample(500));
        assertEquals(white, e.sample(999));
        assertEquals(Frame.BLACK, e.sample(1000));
        assertEquals(Frame.BLACK, e.sample(Long.MAX_VALUE));
        assertEquals(Frame.BLACK, Effect.breathe(white, 700, 200, 3).sample(710));
        assertEquals(white, Effect.countdown(-1, 100, false).sample(0));
        assertEquals(0x123456, Effect.rotate(Frame.BLACK.with(0, 0x123456), 130, true, 2).sample(130).color(7));
    }

    @Test public void roundtripIsImmutable() {
        int[] input = {1,2,3,4,5,6,7,8};
        Frame f = Frame.of(input);
        input[0] = 255;
        f.colors()[0] = 42;
        int[] wire = Effect.blink(f, 200, 200, 2).encode();
        Effect copy = Effect.decode(wire);
        wire[0] = -1;
        copy.encode()[1] = 0;
        assertEquals(1, copy.sample(400).color(0));
        assertEquals(800, copy.durationMs());
    }

    @Test public void rejectsOversizedAndHostileInputs() {
        assertThrows(IllegalArgumentException.class, () -> Frame.progress(Double.NaN, 1, true));
        assertThrows(IllegalArgumentException.class, () -> Frame.fill(1).with(8, 1));
        assertThrows(IllegalArgumentException.class, () -> Frame.BLACK.dim(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> Effect.hold(Frame.BLACK, 33));
        assertThrows(IllegalArgumentException.class, () -> new Effect.Builder().build());
        assertThrows(IllegalArgumentException.class, () -> Effect.decode(null));
        assertThrows(IllegalArgumentException.class, () -> Effect.decode(new int[Effect.MAX_WORDS + 1]));
        int[] data = Effect.hold(Frame.BLACK, 60000).encode();
        data[0] = Integer.MAX_VALUE;
        assertThrows(IllegalArgumentException.class, () -> Effect.decode(data));
        data[0] = 1;
        data[5] = -1;
        assertThrows(IllegalArgumentException.class, () -> Effect.decode(data));
        Random rng = new Random(1);
        for (int i = 0; i < 500; i++) {
            int[] words = new int[rng.nextInt(Effect.MAX_WORDS + 2)];
            for (int j = 0; j < words.length; j++) words[j] = rng.nextInt();
            assertThrows(IllegalArgumentException.class, () -> Effect.decode(words));
        }
    }
}
