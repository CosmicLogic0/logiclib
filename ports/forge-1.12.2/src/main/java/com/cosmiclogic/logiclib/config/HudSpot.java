package com.cosmiclogic.logiclib.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Where a HUD is on the screen (0.9.0): a corner, how far it is from there, and its size. This does the math for
 * {@code client.LogicHudScreen}, where the player drags it. Plain Java, the same on every version.
 *
 * <p>{@link #x} is the distance to the side of the {@link #corner} and {@link #y} to its top or bottom, in pixels of the
 * scaled screen. A mod draws its HUD at {@link #left} and {@link #top}, which never put it off the screen.
 */
public final class HudSpot {

    public static final int SNAP = 5;
    /** The distance to the edge that dragging snaps to. */
    public static final int EDGE = 4;

    /** top_left, top_right, bottom_left or bottom_right. */
    public String corner;
    public int x, y;
    /** 1 = normal size. */
    public double scale;
    private int maxX = 100000, maxY = 100000;
    private double minScale, maxScale, scaleStep;

    public HudSpot(String corner, int x, int y, double scale) {
        this.corner = name(corner) == null ? "top_left" : name(corner);
        this.x = Math.max(0, x);
        this.y = Math.max(0, y);
        this.scale = minScale = maxScale = scale > 0 ? scale : 1;
    }

    /** The biggest distances the mod's settings allow. */
    public HudSpot limit(int maxX, int maxY) {
        this.maxX = Math.max(0, maxX);
        this.maxY = Math.max(0, maxY);
        return this;
    }

    /** Lets the mouse wheel change the size: smallest, biggest and one step. */
    public HudSpot sizes(double min, double max, double step) {
        if (!(min > 0) || !(max >= min) || !(step > 0)) {
            throw new IllegalArgumentException("sizes " + min + " to " + max + " by " + step);
        }
        minScale = min;
        maxScale = max;
        scaleStep = step;
        return this;
    }

    public boolean resizes() {
        return maxScale > minScale;
    }

    public HudSpot copy() {
        HudSpot s = new HudSpot(corner, x, y, scale).limit(maxX, maxY);
        s.minScale = minScale;
        s.maxScale = maxScale;
        s.scaleStep = scaleStep;
        return s;
    }

    public boolean same(HudSpot o) {
        return corner.equals(o.corner) && x == o.x && y == o.y && scale == o.scale;
    }

    /** Takes over the place and size of another one, not its limits. */
    public void set(HudSpot o) {
        corner = o.corner;
        x = o.x;
        y = o.y;
        scale = o.scale;
    }

    public boolean right() {
        return corner.endsWith("right");
    }

    public boolean bottom() {
        return corner.startsWith("bottom");
    }

    /** The left side of a HUD that is {@code w} wide (after scaling) on a screen that is {@code screen} wide. */
    public int left(int screen, int w) {
        return inside(right() ? screen - x - w : x, screen, w);
    }

    /** The top of a HUD that is {@code h} high (after scaling). */
    public int top(int screen, int h) {
        return inside(bottom() ? screen - y - h : y, screen, h);
    }

    private static int inside(int at, int screen, int size) {
        return Math.max(0, Math.min(screen - size, at));
    }

    /**
     * Puts the HUD's top left at this place. The corner that is nearest becomes its corner. With {@code snap} it jumps to
     * the middle of the screen and to {@link #EDGE} pixels from the edges when it is close to them.
     *
     * @return the lines it snapped to: x of an up-down line or -1, y of a left-right line or -1
     */
    public int[] move(double left, double top, int screenW, int screenH, int w, int h, boolean snap) {
        int l = inside((int) Math.round(left), screenW, w), t = inside((int) Math.round(top), screenH, h);
        int[] lines = {-1, -1};
        if (snap) {
            int sx = snap(l, screenW, w), sy = snap(t, screenH, h);
            if (sx >= 0) {
                l = sx;
                lines[0] = line(l, screenW, w);
            }
            if (sy >= 0) {
                t = sy;
                lines[1] = line(t, screenH, h);
            }
        }
        boolean right = l * 2 + w > screenW, bottom = t * 2 + h > screenH;
        corner = (bottom ? "bottom_" : "top_") + (right ? "right" : "left");
        x = Math.min(maxX, Math.max(0, right ? screenW - w - l : l));
        y = Math.min(maxY, Math.max(0, bottom ? screenH - h - t : t));
        return lines;
    }

    private static int snap(int at, int screen, int size) {
        int best = -1;
        for (int to : new int[]{EDGE, (screen - size) / 2, screen - size - EDGE}) {
            if (to >= 0 && Math.abs(at - to) <= SNAP && (best < 0 || Math.abs(at - to) < Math.abs(at - best))) {
                best = to;
            }
        }
        return best;
    }

    private static int line(int at, int screen, int size) {
        return at == (screen - size) / 2 ? screen / 2 : at == EDGE ? EDGE : screen - EDGE;
    }

    /** A few pixels to the side or up and down, without snapping. */
    public void nudge(int dx, int dy, int screenW, int screenH, int w, int h) {
        move(left(screenW, w) + dx, top(screenH, h) + dy, screenW, screenH, w, h, false);
    }

    /** Bigger or smaller by so many steps. False if it can't. */
    public boolean resize(int steps) {
        double to = Math.max(minScale, Math.min(maxScale, Math.round((scale + steps * scaleStep) * 1000) / 1000.0));
        if (!resizes() || to == scale) {
            return false;
        }
        scale = to;
        return true;
    }

    // ---- in a settings form ----

    /** The settings of a form that say where a HUD is. */
    public static final class Keys {
        public final String corner, x, y;
        /** Null if the mod has no such setting. */
        public final String scale, on;

        public Keys(String corner, String x, String y, String scale, String on) {
            this.corner = corner;
            this.x = x;
            this.y = y;
            this.scale = scale;
            this.on = on;
        }
    }

    /**
     * Finds them by their names: a choice of the four corners called like hudCorner or hud.corner, with numbers called
     * hudOffsetX or hudX next to it. Null if this setting isn't such a corner.
     */
    static Keys find(SettingsForm form, SettingsForm.Row row) {
        if (row.kind != SettingsForm.Kind.CHOICE || row.emptyKey() != null || names(row.choices).size() != 4) {
            return null;
        }
        String start = null;
        for (String end : new String[]{"corner", "position", "anchor", "place"}) {
            if (row.key.toLowerCase(Locale.ROOT).endsWith(end)) {
                start = row.key.substring(0, row.key.length() - end.length());
            }
        }
        if (start == null) {
            return null;
        }
        String x = first(form, start, SettingsForm.Kind.NUMBER, "OffsetX", "X"), y = first(form, start, SettingsForm.Kind.NUMBER, "OffsetY", "Y");
        return x == null || y == null ? null : new Keys(row.key, x, y, first(form, start, SettingsForm.Kind.NUMBER, "Scale", "Size"),
                first(form, start, SettingsForm.Kind.ON_OFF, "Enabled", "On", "Show"));
    }

    private static String first(SettingsForm form, String start, SettingsForm.Kind kind, String... ends) {
        for (String end : ends) {
            for (String key : new String[]{start + end, start + Character.toLowerCase(end.charAt(0)) + end.substring(1), start + end.toLowerCase(Locale.ROOT)}) {
                SettingsForm.Row r = form.row(key);
                if (r != null && r.kind == kind && r.emptyKey() == null) {
                    return key;
                }
            }
        }
        return null;
    }

    /** "TOP_LEFT", "top-left" and "topLeft" are all top_left; null for anything else. */
    static String name(String choice) {
        String s = choice == null ? "" : choice.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        for (String corner : new String[]{"top_left", "top_right", "bottom_left", "bottom_right"}) {
            if (s.equals(corner.replace("_", ""))) {
                return corner;
            }
        }
        return null;
    }

    private static List<String> names(List<String> choices) {
        List<String> out = new ArrayList<>();
        for (String c : choices) {
            String n = name(c);
            if (n == null || out.contains(n)) {
                return new ArrayList<>();   // more places than the four corners
            }
            out.add(n);
        }
        return out;
    }

    /** The place as it is set in the form now, or its default. */
    static HudSpot read(SettingsForm form, Keys k, boolean def) {
        SettingsForm.Row x = form.row(k.x), y = form.row(k.y), s = k.scale == null ? null : form.row(k.scale);
        double unit = s == null ? 1 : unit(s);
        HudSpot spot = new HudSpot(def ? form.row(k.corner).def : form.shown(k.corner), number(def ? x.def : form.shown(k.x)),
                number(def ? y.def : form.shown(k.y)), s == null ? 1 : Double.parseDouble(def ? s.def : form.shown(k.scale)) / unit);
        spot.limit((int) Math.min(100000, x.max), (int) Math.min(100000, y.max));
        if (s != null && s.limits() != null && s.min > 0) {
            // The wheel goes in steps you can see, also when the setting has finer ones.
            spot.sizes(s.min / unit, s.max / unit, Math.max(s.step() / unit, 0.05));
        }
        return spot;
    }

    private static int number(String s) {
        return (int) Math.round(Double.parseDouble(s));
    }

    /** What the setting's normal size is: 100 for percent, 1 for a factor. */
    private static double unit(SettingsForm.Row scale) {
        return scale.max > 20 ? 100 : 1;
    }

    /** Writes the place into the form, in the words and numbers of its settings. */
    static void write(SettingsForm form, Keys k, HudSpot spot) {
        for (String c : form.row(k.corner).choices) {
            if (spot.corner.equals(name(c))) {
                form.set(k.corner, c);
            }
        }
        put(form, k.x, spot.x);
        put(form, k.y, spot.y);
        if (k.scale != null) {
            put(form, k.scale, Math.round(spot.scale * unit(form.row(k.scale)) * 1000) / 1000.0);
        }
    }

    /** A number, within the limits; nothing if it is the same (so 4.0 doesn't become a change of 4). */
    private static void put(SettingsForm form, String key, double value) {
        SettingsForm.Row r = form.row(key);
        double v = Math.max(r.min, Math.min(r.max, value));
        String text = r.check(java.math.BigDecimal.valueOf(r.whole ? Math.rint(v) : v).toPlainString()), now = r.check(form.get(key));
        if (text != null && !text.equals(now)) {
            form.set(key, text);
        }
    }
}
