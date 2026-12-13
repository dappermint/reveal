package com.hilight.core;

import android.os.Build;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** A best-effort cosmetic hint. Never pass arbitrary system properties to a client. */
final class HardwareFinish {
    private HardwareFinish() {}

    static boolean supported(String model) {
        return "Pixel 11 Pro".equals(model) || "Pixel 11 Pro XL".equals(model);
    }

    // PixelThemesStub2026's hardware bundles call Canyon "Dune" and Olive "Pine".
    // GRN is the base phone's Moss. Codes are generation-specific.
    static String fromCode(String code) {
        if (code == null) return null;
        return switch (code) {
            case "BEG" -> "CANYON";
            case "GRY" -> "OLIVE";
            case "SLV" -> "FOG";
            case "BLK" -> "OBSIDIAN";
            default -> null;
        };
    }

    static String detect() {
        if (!supported(Build.MODEL)) return null;
        try {
            Process process = new ProcessBuilder("/system/bin/getprop", "ro.boot.hardware.color").start();
            try (BufferedReader output = new BufferedReader(new InputStreamReader(
                    process.getInputStream(), StandardCharsets.US_ASCII))) {
                if (!process.waitFor(500, TimeUnit.MILLISECONDS) || process.exitValue() != 0) return null;
                return fromCode(output.readLine());
            } finally {
                if (process.isAlive()) process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ignored) {
            // Access can be unavailable on other system images.
        }
        return null;
    }
}
