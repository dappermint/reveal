package com.hilight.core;

import io.github.dappermint.reveal.sdk.Effect;
import io.github.dappermint.reveal.sdk.Frame;
import org.json.JSONArray;
import org.json.JSONObject;

/** Validate once, before a bridge document can acquire the array. Never restart on replay. */
final class SdkTimeline {
    final long start;
    final Effect effect;
    boolean attemptedAnimation;

    private SdkTimeline(long start, Effect effect) {
        this.start = start;
        this.effect = effect;
    }

    static SdkTimeline read(JSONObject alert, long now, int channels) {
        if (channels != Frame.CHANNELS || !"sdk".equals(alert.optString("source"))
                || !"sequence".equals(alert.optString("pattern"))) return null;
        long start = alert.optLong("startedAt", -1);
        if (start < 0 || start > now || now - start >= Effect.MAX_DURATION_MS) return null;
        JSONArray data = alert.optJSONArray("sequence");
        if (data == null || data.length() > Effect.MAX_WORDS) return null;
        int[] words = new int[data.length()];
        for (int i = 0; i < words.length; i++) {
            Object word = data.opt(i);
            if (!(word instanceof Integer)) return null;
            words[i] = (Integer) word;
        }
        try {
            Effect effect = Effect.decode(words);
            if (now - start >= effect.durationMs()) return null;
            return new SdkTimeline(start, effect);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    /**
     * Sample on the hardware clock. Keep black gaps in software so Android gets the light
     * session back between pulses. Round the last point down so the array never overruns.
     */
    int[][] animation(long now) {
        long remaining = remainingMs(now);
        if (remaining < 500 || remaining > SafetyGuard.TAPER_AFTER_MS) return null;
        int ticks = (int) (remaining / Engine.FRAME_MS);
        int[][] frames = new int[ticks + 1][];
        for (int i = 0; i < ticks; i++) {
            frames[i] = frame(now + i * Engine.FRAME_MS);
            if (!FrameVisibility.isVisible(frames[i])) return null;
        }
        frames[ticks] = new int[Frame.CHANNELS];
        return frames;
    }

    long remainingMs(long now) {
        return effect.durationMs() - (now - start);
    }

    int[] frame(long now) {
        int[] colors = effect.sample(now - start).colors();
        for (int i = 0; i < colors.length; i++) colors[i] |= 0xff000000;
        return colors;
    }
}
