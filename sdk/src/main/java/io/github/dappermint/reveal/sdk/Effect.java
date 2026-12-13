package io.github.dappermint.reveal.sdk;

import java.util.Arrays;

/**
 * A finite timeline. Each step holds its first frame or interpolates linearly to its target.
 * All timing and interpolation run locally, with identical results in previews and the host.
 */
public final class Effect {
    public static final int MIN_STEP_MS = 34;
    public static final int MAX_DURATION_MS = 60_000;
    public static final int MAX_STEPS = 128;
    private static final int STRIDE = 1 + Frame.CHANNELS * 2;
    public static final int MAX_WORDS = 1 + STRIDE * MAX_STEPS;

    // Stable wire format v1: cycles followed by [milliseconds, eight start RGBs, eight end RGBs].
    private final int[] words;
    private final int period;

    private Effect(int[] data) {
        if (data.length < 1 + STRIDE || data.length > MAX_WORDS || (data.length - 1) % STRIDE != 0)
            throw new IllegalArgumentException("Invalid step count");
        if (data[0] < 1) throw new IllegalArgumentException("Cycles must be positive");
        int ms = 0;
        for (int i = 1; i < data.length; i += STRIDE) {
            checkDuration(data[i]);
            ms += data[i];
            for (int j = i + 1; j < i + STRIDE; j++) {
                if ((data[j] & 0xff000000) != 0) throw new IllegalArgumentException("Expected RGB");
            }
        }
        if ((long) ms * data[0] > MAX_DURATION_MS)
            throw new IllegalArgumentException("Total duration exceeds 60 seconds");
        words = data;
        period = ms;
    }

    public int durationMs() { return period * words[0]; }
    public int cycles() { return words[0]; }
    public int stepCount() { return (words.length - 1) / STRIDE; }
    public int[] encode() { return words.clone(); }

    /** Scales a complete composition without changing its timing. */
    public Effect dim(double scale) {
        if (!(scale >= 0 && scale <= 1)) throw new IllegalArgumentException("Brightness outside 0–1");
        int[] copy = encode();
        for (int i = 1; i < copy.length; i += STRIDE) {
            for (int j = i + 1; j < i + STRIDE; j++) copy[j] = Frame.mix(0, copy[j], scale);
        }
        return new Effect(copy);
    }

    /** Validates untrusted input using the same rules as the builder. */
    public static Effect decode(int[] data) {
        if (data == null || data.length > MAX_WORDS) throw new IllegalArgumentException("Invalid sequence");
        return new Effect(data.clone());
    }

    /** Returns black before the first and after the final frame. */
    public Frame sample(long elapsedMs) {
        if (elapsedMs < 0 || elapsedMs >= durationMs()) return Frame.BLACK;
        int t = (int) (elapsedMs % period);
        int start = 1;
        while (t >= words[start]) {
            t -= words[start];
            start += STRIDE;
        }
        double f = (double) t / words[start];
        int[] colors = new int[Frame.CHANNELS];
        for (int i = 0; i < colors.length; i++) {
            int offset = start + 1 + i;
            colors[i] = Frame.mix(words[offset], words[offset + Frame.CHANNELS], f);
        }
        return Frame.of(colors);
    }

    public static Effect hold(Frame frame, int ms) {
        return new Builder().hold(frame, ms).build();
    }

    public static Effect blink(Frame frame, int onMs, int offMs, int cycles) {
        return new Builder().hold(frame, onMs).hold(Frame.BLACK, offMs).repeat(cycles).build();
    }

    public static Effect breathe(Frame frame, int periodMs, int gapMs, int cycles) {
        checkDuration(periodMs);
        Builder b = new Builder().fade(Frame.BLACK, frame, periodMs / 2)
                .fade(frame, Frame.BLACK, periodMs - periodMs / 2);
        if (gapMs != 0) b.hold(Frame.BLACK, gapMs);
        return b.repeat(cycles).build();
    }

    /** Moves any arrangement of colors around the ring, one LED per step. */
    public static Effect rotate(Frame frame, int stepMs, boolean reverse, int cycles) {
        Builder b = new Builder();
        for (int i = 0; i < Frame.CHANNELS; i++) b.hold(frame.rotate(reverse ? -i : i), stepMs);
        return b.repeat(cycles).build();
    }

    public static Effect countdown(int color, int stepMs, boolean reverse) {
        Builder b = new Builder();
        for (int i = Frame.CHANNELS; i > 0; i--) {
            b.fade(Frame.progress(100.0 * i / Frame.CHANNELS, color, reverse),
                    Frame.progress(100.0 * (i - 1) / Frame.CHANNELS, color, reverse), stepMs);
        }
        return b.build();
    }

    private static void checkDuration(int ms) {
        if (ms < MIN_STEP_MS || ms > MAX_DURATION_MS)
            throw new IllegalArgumentException("Step must last 34–60000 ms");
    }

    public static final class Builder {
        private int[] data = {1};
        private int size = 1;

        public Builder hold(Frame frame, int ms) { return fade(frame, frame, ms); }

        public Builder fade(Frame from, Frame to, int ms) {
            checkDuration(ms);
            if (size + STRIDE > MAX_WORDS) throw new IllegalArgumentException("Too many steps");
            if (data.length < size + STRIDE)
                data = Arrays.copyOf(data, Math.min(MAX_WORDS, size * 2 + STRIDE));
            data[size++] = ms;
            for (int i = 0; i < Frame.CHANNELS; i++) data[size++] = from.color(i);
            for (int i = 0; i < Frame.CHANNELS; i++) data[size++] = to.color(i);
            return this;
        }

        /** Total number of cycles, including the first. */
        public Builder repeat(int cycles) {
            data[0] = cycles;
            return this;
        }

        public Effect build() { return new Effect(Arrays.copyOf(data, size)); }
    }
}
