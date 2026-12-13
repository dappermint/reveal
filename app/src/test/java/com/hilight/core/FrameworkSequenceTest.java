package com.hilight.core;

import android.hardware.lights.ColorSequence;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 37)
public final class FrameworkSequenceTest {
    @Test
    public void compactedSequencesUseRelativeDelaysAndFinishTogether() {
        int[][] frames = {{0xff112233, 0}, {0xff112233, 0}, {0xff334455, 0}, {0, 0}};
        ColorSequence a = LightsBackend.sequence(frames, 0);
        ColorSequence b = LightsBackend.sequence(frames, 1);
        assertArrayEquals(new long[]{0, 66, 33}, a.getDelaysMillis());
        assertArrayEquals(new int[]{0xff112233, 0xff334455, 0}, a.getColors());
        assertEquals(ColorSequence.INTERPOLATION_MODE_NONE, a.getInterpolationMode());
        assertEquals(99, a.getDurationMillis());
        assertEquals(a.getDurationMillis(), b.getDurationMillis());
    }
}
