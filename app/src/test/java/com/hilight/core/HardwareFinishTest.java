package com.hilight.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class HardwareFinishTest {
    @Test
    public void pixel11ProHardwareBundlesUseRetailFinishNames() {
        assertTrue(HardwareFinish.supported("Pixel 11 Pro XL"));
        assertTrue(HardwareFinish.supported("Pixel 11 Pro"));
        assertEquals("CANYON", HardwareFinish.fromCode("BEG"));
        assertEquals("OLIVE", HardwareFinish.fromCode("GRY"));
        assertEquals("FOG", HardwareFinish.fromCode("SLV"));
        assertEquals("OBSIDIAN", HardwareFinish.fromCode("BLK"));
    }

    @Test
    public void unsupportedModelsAndUnrecognizedPropertyValuesDoNotGuessAFinish() {
        assertFalse(HardwareFinish.supported("Pixel 11"));
        assertFalse(HardwareFinish.supported("Pixel 11 Pro Fold"));
        assertFalse(HardwareFinish.supported("Pixel 10 Pro XL"));
        assertFalse(HardwareFinish.supported(null));
        assertNull(HardwareFinish.fromCode(null));
        assertNull(HardwareFinish.fromCode(""));
        assertNull(HardwareFinish.fromCode("GRN"));
        assertNull(HardwareFinish.fromCode("BEG00"));
    }
}
