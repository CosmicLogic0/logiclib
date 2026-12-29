package com.cosmiclogic.logiclib.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
//#if MC >= 26.1
import net.minecraft.client.gui.GuiGraphicsExtractor;
//#elif MC >= 1.20
import net.minecraft.client.gui.GuiGraphics;
//#else
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
//#endif

/**
 * One small drawing API for every version (0.3.0): text, boxes and scaling, written once against this instead of the
 * four things Minecraft has called it. Colors are ARGB; text without an alpha byte gets full alpha.
 */
public final class LogicDraw {

    //#if MC >= 26.1
    public final GuiGraphicsExtractor g;

    public LogicDraw(GuiGraphicsExtractor g) {
    //#elif MC >= 1.20
    public final GuiGraphics g;

    public LogicDraw(GuiGraphics g) {
    //#else
    public final PoseStack g;

    public LogicDraw(PoseStack g) {
    //#endif
        this.g = g;
    }

    public Font font() {
        return Minecraft.getInstance().font;
    }

    public int width(String s) {
        return font().width(s);
    }

    public void fill(int x0, int y0, int x1, int y1, int argb) {
        if (x1 <= x0 || y1 <= y0 || (argb >>> 24) == 0) {
            return;
        }
        //#if MC >= 1.20
        g.fill(x0, y0, x1, y1, argb);
        //#else
        GuiComponent.fill(g, x0, y0, x1, y1, argb);
        //#endif
    }

    public void text(String s, int x, int y, int rgb, boolean shadow) {
        int argb = (rgb >>> 24) == 0 ? 0xFF000000 | rgb : rgb;
        //#if MC >= 26.1
        g.text(font(), s, x, y, argb, shadow);
        //#elif MC >= 1.20
        g.drawString(font(), s, x, y, argb, shadow);
        //#else
        if (shadow) {
            font().drawShadow(g, s, x, y, argb);
        } else {
            font().draw(g, s, x, y, argb);
        }
        //#endif
    }

    /** Moves to (x, y) and scales; undo with {@link #pop()}. */
    public void push(float x, float y, float scale) {
        //#if MC >= 1.21.6
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        //#elif MC >= 1.20
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        //#else
        g.pushPose();
        g.translate(x, y, 0);
        g.scale(scale, scale, 1);
        //#endif
    }

    public void pop() {
        //#if MC >= 1.21.6
        g.pose().popMatrix();
        //#elif MC >= 1.20
        g.pose().popPose();
        //#else
        g.popPose();
        //#endif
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
