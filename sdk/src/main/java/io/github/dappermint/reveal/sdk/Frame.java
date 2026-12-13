package io.github.dappermint.reveal.sdk;

import java.util.Arrays;

/** An immutable frame in hardware ordinal order. Colors are RGB integers. Alpha is ignored. */
public final class Frame {
    public static final int CHANNELS = 8;
    public static final Frame BLACK = fill(0);
    private final int[] rgb;

    private Frame(int[] values) {
        rgb = values;
    }

    public static Frame of(int... colors) {
        if (colors.length != CHANNELS) throw new IllegalArgumentException("Expected eight colors");
        int[] values = colors.clone();
        for (int i = 0; i < CHANNELS; i++) values[i] &= 0xffffff;
        return new Frame(values);
    }

    public static Frame fill(int color) {
        int[] values = new int[CHANNELS];
        Arrays.fill(values, color & 0xffffff);
        return new Frame(values);
    }

    public int color(int channel) {
        checkChannel(channel);
        return rgb[channel];
    }

    public int[] colors() { return rgb.clone(); }

    public Frame with(int channel, int color) {
        return arc(channel, 1, color);
    }

    /** Sets count consecutive LEDs, wrapping through zero. */
    public Frame arc(int start, int count, int color) {
        return progress(start, count, 100, color, false);
    }

    /** Fills part of an arc, clears its remainder and leaves every other channel intact. */
    public Frame progress(int start, int count, double percent, int color, boolean reverse) {
        checkChannel(start);
        if (count < 1 || count > CHANNELS || !(percent >= 0 && percent <= 100))
            throw new IllegalArgumentException("Expected 1–8 LEDs and 0–100 percent");
        int[] values = colors();
        for (int i = 0; i < count; i++) {
            int index = (start + (reverse ? count - 1 - i : i)) % CHANNELS;
            values[index] = mix(0, color, Math.min(1, Math.max(0, percent * count / 100 - i)));
        }
        return new Frame(values);
    }

    public static Frame progress(double percent, int color, boolean reverse) {
        return BLACK.progress(0, CHANNELS, percent, color, reverse);
    }

    public Frame rotate(int steps) {
        int[] values = new int[CHANNELS];
        int shift = Math.floorMod(steps, CHANNELS);
        for (int i = 0; i < CHANNELS; i++) values[(i + shift) % CHANNELS] = rgb[i];
        return new Frame(values);
    }

    /** Scales all RGB channels by a value in 0..1. */
    public Frame dim(double scale) {
        if (!(scale >= 0 && scale <= 1)) throw new IllegalArgumentException("Brightness outside 0–1");
        int[] values = colors();
        for (int i = 0; i < CHANNELS; i++) values[i] = mix(0, values[i], scale);
        return new Frame(values);
    }

    static int mix(int a, int b, double fraction) {
        int result = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = (a >> shift) & 255, to = (b >> shift) & 255;
            result |= (int) Math.round(from + (to - from) * fraction) << shift;
        }
        return result;
    }

    private static void checkChannel(int channel) {
        if (channel < 0 || channel >= CHANNELS) throw new IllegalArgumentException("Channel outside 0–7");
    }

    @Override public boolean equals(Object other) {
        return other instanceof Frame && Arrays.equals(rgb, ((Frame) other).rgb);
    }

    @Override public int hashCode() { return Arrays.hashCode(rgb); }
}
