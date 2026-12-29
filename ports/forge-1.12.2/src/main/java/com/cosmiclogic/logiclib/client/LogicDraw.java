package com.cosmiclogic.logiclib.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;

/** One small drawing API (0.3.0), the same as on every other version. Colors are ARGB; text without an alpha byte gets full alpha. */
public final class LogicDraw {

    public FontRenderer font() {
        return Minecraft.getMinecraft().fontRenderer;
    }

    public int width(String s) {
        return font().getStringWidth(s);
    }

    public void fill(int x0, int y0, int x1, int y1, int argb) {
        if (x1 <= x0 || y1 <= y0 || (argb >>> 24) == 0) {
            return;
        }
        Gui.drawRect(x0, y0, x1, y1, argb);
    }

    public void text(String s, int x, int y, int rgb, boolean shadow) {
        font().drawString(s, x, y, (rgb >>> 24) == 0 ? 0xFF000000 | rgb : rgb, shadow);
    }

    /** Moves to (x, y) and scales; undo with {@link #pop()}. */
    public void push(float x, float y, float scale) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(scale, scale, 1);
    }

    public void pop() {
        GlStateManager.popMatrix();
    }

    /** A 1-pixel frame. */
    public void frame(int x0, int y0, int x1, int y1, int argb) {
        fill(x0, y0, x1, y0 + 1, argb);
        fill(x0, y1 - 1, x1, y1, argb);
        fill(x0, y0, x0 + 1, y1, argb);
        fill(x1 - 1, y0, x1, y1, argb);
    }

    /** Text centered on x. */
    public void centered(String s, int x, int y, int rgb) {
        text(s, x - width(s) / 2, y, rgb, true);
    }

    /** The text, cut with "..." if it is wider than {@code max}. */
    public String fit(String s, int max) {
        if (width(s) <= max) {
            return s;
        }
        int n = s.length();
        while (n > 0 && width(s.substring(0, n) + "...") > max) {
            n--;
        }
        return s.substring(0, n) + "...";
    }

    /** The text in lines of at most {@code max} wide, split between words. At most {@code lines} lines. */
    public java.util.List<String> wrap(String s, int max, int lines) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String rest = s.trim();
        while (!rest.isEmpty() && out.size() < lines) {
            if (width(rest) <= max || out.size() == lines - 1) {
                out.add(fit(rest, max));
                break;
            }
            int cut = -1;
            for (int i = rest.indexOf(' '); i > 0 && width(rest.substring(0, i)) <= max; i = rest.indexOf(' ', i + 1)) {
                cut = i;
            }
            if (cut < 0) {
                out.add(fit(rest, max));
                break;
            }
            out.add(rest.substring(0, cut));
            rest = rest.substring(cut + 1).trim();
        }
        return out;
    }
}
