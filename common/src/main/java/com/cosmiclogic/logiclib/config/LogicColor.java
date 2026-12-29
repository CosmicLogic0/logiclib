package com.cosmiclogic.logiclib.config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A color you can change by hue, saturation and brightness (0.4.0), what the color picker works with. Plain Java: it
 * doesn't use java.awt, which can freeze the game on macOS. Every #RRGGBB color stays exactly the same until a part of it
 * is changed, and gray keeps the hue it had, so moving a slider back brings the old color back.
 */
public final class LogicColor {

    /** The three parts, each from 0 to 1. */
    public static final int HUE = 0, SATURATION = 1, BRIGHTNESS = 2;

    /** Minecraft's 16 dye colors, from light to dark and then around the color wheel. */
    public static final List<String> DYES = Collections.unmodifiableList(Arrays.asList(
            "#F9FFFE", "#9D9D97", "#474F52", "#1D1D21", "#835432", "#B02E26", "#F9801D", "#FED83D",
            "#80C71F", "#5E7C16", "#169C9C", "#3AB3DA", "#3C44AA", "#8932B8", "#C74EBD", "#F38BAA"));

    private final double[] parts = new double[3];
    private int rgb;

    /** @param color #RRGGBB; anything else starts as white */
    public LogicColor(String color) {
        rgb = SettingsForm.rgb(color);
        split(rgb, parts);
    }

    /** The color as #RRGGBB. */
    public String hex() {
        return hex(rgb);
    }

    /** The color as 0xRRGGBB. */
    public int rgb() {
        return rgb;
    }

    /** Takes a #RRGGBB color; returns false and changes nothing if the text isn't one. */
    public boolean set(String color) {
        String c = SettingsForm.color(color);
        if (c == null) {
            return false;
        }
        if (SettingsForm.rgb(c) != rgb) {
            rgb = SettingsForm.rgb(c);
            split(rgb, parts);
        }
        return true;
    }

    /** {@link #HUE}, {@link #SATURATION} or {@link #BRIGHTNESS} from 0 to 1. */
    public double get(int part) {
        return parts[part];
    }

    public void set(int part, double value) {
        parts[part] = Math.max(0, Math.min(1, value));
        rgb = join(parts[0], parts[1], parts[2]);
    }

    /** What the color would be with this part changed, as 0xRRGGBB (to draw a slider's colors). */
    public int with(int part, double value) {
        double[] p = parts.clone();
        p[part] = value;
        return part == HUE ? join(value, 1, 1) : join(p[0], p[1], p[2]);
    }

    /** The part as a player reads it: 0-360 for the hue, 0-100 for the others. */
    public int shown(int part) {
        return (int) Math.round(parts[part] * (part == HUE ? 360 : 100));
    }

    public static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    /** Hue, saturation and brightness (0 to 1) to 0xRRGGBB. */
    public static int join(double hue, double saturation, double brightness) {
        double h = (hue - Math.floor(hue)) * 6;
        int side = (int) h;
        double f = h - side;
        double p = brightness * (1 - saturation), q = brightness * (1 - saturation * f), t = brightness * (1 - saturation * (1 - f));
        double r, g, b;
        switch (side) {
            case 0: r = brightness; g = t; b = p; break;
            case 1: r = q; g = brightness; b = p; break;
            case 2: r = p; g = brightness; b = t; break;
            case 3: r = p; g = q; b = brightness; break;
            case 4: r = t; g = p; b = brightness; break;
            default: r = brightness; g = p; b = q;
        }
        return (int) Math.round(r * 255) << 16 | (int) Math.round(g * 255) << 8 | (int) Math.round(b * 255);
    }

    /** The other way around. A gray leaves the hue as it was, and black leaves the saturation too. */
    private static void split(int rgb, double[] out) {
        double r = (rgb >> 16 & 255) / 255.0, g = (rgb >> 8 & 255) / 255.0, b = (rgb & 255) / 255.0;
        double max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), range = max - min;
        out[2] = max;
        if (max == 0) {
            return;
        }
        out[1] = range / max;
        if (range == 0) {
            return;
        }
        double h = max == r ? (g - b) / range : max == g ? 2 + (b - r) / range : 4 + (r - g) / range;
        out[0] = (h < 0 ? h + 6 : h) / 6;
    }
}
