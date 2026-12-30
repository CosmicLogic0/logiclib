package com.cosmiclogic.logiclib.client;

import com.cosmiclogic.logiclib.LogicLib;
import com.cosmiclogic.logiclib.config.HudSpot;
import com.cosmiclogic.logiclib.config.LogicColor;
import com.cosmiclogic.logiclib.config.LogicConfig;
import com.cosmiclogic.logiclib.config.PresetPage;
import com.cosmiclogic.logiclib.config.Presets;
import com.cosmiclogic.logiclib.config.SettingsForm;
import com.cosmiclogic.logiclib.config.SettingsText;
import com.cosmiclogic.logiclib.platform.Services;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The automatic test of {@link LogicConfigScreen} inside the real game (0.3.0). Only runs if
 * {@code config/logiclib-selftest} exists, which only the build server creates. Once a world is open it opens a settings
 * screen the way the Mods list does, clicks and types in it, saves and resets, and logs PASS or FAIL.
 */
public final class ScreenSelfTest {

    public enum Style { DOTS, THICK_LINES }

    public static class Hud {
        public boolean on = false;
        public double scale = 1.5;
    }

    public static class Sample {
        public boolean sounds = true;
        @LogicConfig.Range(min = 1, max = 64)
        public int range = 16;
        public int limited = 5;
        public String name = "chest";
        public String color = "#FFAA00";
        public Style style = Style.DOTS;
        public float volume = 0.5f;
        public long seconds = 30;
        public Hud hud = new Hud();
        public List<String> favorites = new ArrayList<>(Arrays.asList("a", "b"));
        int hidden = 3;
    }

    private static LogicConfig<Sample> config;
    private static LogicConfigScreen base;
    private static int step, waited, checks, previews;
    private static volatile boolean done;

    private ScreenSelfTest() {
    }

    /** Called once on the client; does nothing in a normal game. */
    public static void startIfAsked() {
        if (!Files.exists(Services.PLATFORM.getConfigDir().resolve("logiclib-selftest"))) {
            return;
        }
        config = LogicConfig.create("logiclib-selftest-screen", Sample.class, Sample::new);
        LogicConfigScreen.register(LogicLib.MOD_ID, config, Collections.singletonMap("limited", new int[]{1, 10}));
        Thread t = new Thread(() -> {
            try {
                while (!done) {
                    Thread.sleep(50L);
                    Minecraft mc = Minecraft.getMinecraft();
                    if (mc != null && mc.player != null) {
                        CountDownLatch ran = new CountDownLatch(1);
                        mc.addScheduledTask(() -> {
                            tick(mc);
                            ran.countDown();
                        });
                        ran.await(30, TimeUnit.SECONDS);
                    }
                }
            } catch (Throwable e) {
                LogicLib.LOG.error("LogicLib screen selftest FAIL: {}", e.toString());
            }
        }, "LogicLib screen selftest");
        t.setDaemon(true);
        t.start();
    }

    private static void tick(Minecraft mc) {
        if (done || mc.player == null || step == 0 && mc.player.ticksExisted < 20) {
            return;
        }
        try {
            run(mc);
            if (done) {
                LogicLib.LOG.info("LogicLib screen selftest PASS ({} checks)", checks);
                Files.deleteIfExists(config.getFile());
                LogicConfigScreen.open(mc, null);
            }
        } catch (Throwable t) {
            done = true;
            LogicLib.LOG.error("LogicLib screen selftest FAIL: step {}: {}", step, t.toString());
            LogicConfigScreen.open(mc, null);
        }
    }

    private static void run(Minecraft mc) throws Exception {
        if (step == 0) {
            formChecks();
            // The screen to come back to has a preview, and stays open so the test of the whole game waits for this one.
            base = LogicConfigScreen.create(null, new SettingsForm("logiclib").page("example", SettingsForm.color("color", "#00FF88")))
                    .preview((d, s, x0, y0, x1, y1) -> {
                        d.frame(x0, y0, x1, y1, 0xFF000000 | SettingsForm.rgb(s.form().shown("color")));
                        d.push(x0 + 4, y0 + 4, 1.5f);
                        d.text(d.fit("LogicLib settings screen", 40), 0, 0, 0xFFFFFF, true);
                        d.pop();
                        previews++;
                    });
            LogicConfigScreen.open(mc, base);
            step = 1;
            return;
        }
        GuiScreen now = LogicConfigScreen.current(mc);
        if (step >= 11 && step <= 13) {
            colorSteps(mc, now);
            return;
        }
        if (now instanceof LogicPresetScreen) {
            presetSteps((LogicPresetScreen) now);
            return;
        }
        if (now instanceof LogicHudScreen) {
            hudSteps((LogicHudScreen) now);
            return;
        }
        check(now instanceof LogicConfigScreen, "a settings screen stays open, not " + now);
        LogicConfigScreen s = (LogicConfigScreen) now;
        if (s.frames() == 0) {   // every step waits until the screen has really been drawn
            check(++waited < 600, "the screen was never drawn");
            return;
        }
        waited = 0;
        SettingsForm f = s.form();
        switch (step) {
            case 1: {
                check(previews > 0, "the preview was drawn");
                GuiScreen fromList = ConfigScreens.open(LogicLib.MOD_ID, base);
                check(fromList instanceof LogicConfigScreen, "the Mods list's Config button opens the screen, not " + fromList);
                LogicConfigScreen.open(mc, fromList);
                break;
            }
            case 2:
                check(f.pages().size() == 3 && s.page() == 0 && f.pages().get(0).rows.size() == SettingsForm.ROWS, "three pages: " + f.pages().size());
                check(s.use("range", "999") && s.use("name", "my chest") && s.use("color", "00ff88"), "the first page has its boxes");
                check(s.use("sounds", null) && s.use("style", null), "the first page has its buttons");
                s.go(1);
                break;
            case 3:
                check(s.page() == 1 && s.use("seconds", "45"), "the second page has the rest");
                s.go(s.page() + 1);
                break;
            case 4:
                check(s.page() == 2 && s.use("hud.on", null) && s.use("hud.scale", "2,25"), "a group gets its own page");
                s.pressSave();
                break;
            case 5:
                check(s.page() == 0 && s.message() != null && s.message().contains("999") && s.message().contains("64"),
                        "Save names the bad value and shows its page: " + s.message());
                check(config.get().range == 16 && config.get().name.equals("chest") && config.get().sounds, "nothing was saved");
                check(s.use("range", "20"), "the range can be corrected");
                s.pressSave();
                break;
            case 6: {
                check(s == base, "Save goes back to the screen before");
                for (int i = 0; i < 2; i++) {
                    Sample v = config.get();
                    check(!v.sounds && v.range == 20 && v.name.equals("my chest") && v.color.equals("#00FF88") && v.style == Style.THICK_LINES
                            && v.seconds == 45 && v.hud.on && v.hud.scale == 2.25, "the new values are used");
                    check(v.limited == 5 && v.volume == 0.5f && v.favorites.size() == 2 && v.hidden == 3, "everything else is as it was");
                    config.load();   // and once more from the file
                }
                check(config.problems().isEmpty(), "the saved file is fine: " + config.problems());
                LogicConfigScreen.open(mc, ConfigScreens.open(LogicLib.MOD_ID, base));
                break;
            }
            case 7:
                check(f.get("range").equals("20") && f.get("style").equals("THICK_LINES"), "the screen shows the saved values");
                s.pressReset();
                break;
            case 8:
                check(f.get("range").equals("16") && f.get("sounds").equals("true") && s.message() != null, "Reset shows the defaults");
                check(config.get().range == 20, "Reset writes nothing before Save");
                s.pressSave();
                break;
            case 9:
                check(s == base && config.get().range == 16 && config.get().sounds && !config.get().hud.on
                        && new String(Files.readAllBytes(config.getFile()), StandardCharsets.UTF_8).contains("\"range\": 16"), "the defaults are saved");
                LogicConfigScreen.open(mc, ConfigScreens.open(LogicLib.MOD_ID, base));
                break;
            case 10:
                check(s.use("range", "33"), "the range can be typed");
                s.onClose();
                check(LogicConfigScreen.current(mc) == s && s.message() != null && s.message().contains("1 change"), "Cancel asks first: " + s.message());
                s.onClose();
                check(LogicConfigScreen.current(mc) == base && config.get().range == 16, "Cancel changes nothing");
                check(base.use("color", null), "a color has a button for the color picker");
                previews = 0;
                break;
            case 14:
                // the picker is closed with Cancel, so the base screen shows its first color again
                check(f.get("color").equals("#00FF88"), "Cancel in the color picker brings the color back: " + f.get("color"));
                LogicConfigScreen.open(mc, ConfigScreens.open(LogicLib.MOD_ID, base));
                break;
            default:
                searchSteps(mc, s, f);
                step++;
                return;
        }
        step++;
    }

    /** The search box, the "changed" list and its marks (0.5.0). */
    private static void searchSteps(Minecraft mc, LogicConfigScreen s, SettingsForm f) {
        switch (step) {
            case 15:
                check(f.changed() == 0 && s.query() == null, "nothing is changed yet: " + f.changed());
                s.go(1);
                break;
            case 16:
                s.toggleSearch();
                break;
            case 17:
                check("".equals(s.query()) && s.rows().size() == SettingsForm.ROWS, "an empty search box shows every setting");
                s.find("scal");
                break;
            case 18:
                check(keys(s).equals("hud.scale"), "a search finds a setting on another page: " + keys(s));
                check(s.use("hud.scale", "3"), "a found setting can be changed right there");
                s.find("HUD");
                break;
            case 19:
                check(keys(s).equals("hud.on hud.scale") && f.get("hud.scale").equals("3"), "a search looks at page names too: " + keys(s));
                s.find("thick");
                break;
            case 20:
                check(keys(s).equals("style"), "a search looks at the choices: " + keys(s));
                s.find("no such setting");
                break;
            case 21:
                check(s.rows().isEmpty(), "nothing found shows nothing");
                s.toggleSearch();
                break;
            case 22:
                check(s.query() == null && s.page() == 1, "closing the search goes back to the page: " + s.page());
                check(f.changed() == 1 && f.changed("hud.scale") && !f.changed("range"), "one setting is changed: " + f.changed());
                s.toggleChanged();
                break;
            case 23:
                check(keys(s).equals("hud.scale"), "the list of changed settings: " + keys(s));
                check(s.use("hud.scale", "1.50") && f.changed() == 0, "back on its default");
                s.toggleChanged();
                break;
            case 24:
                check(s.page() == 1 && config.get().hud.scale == 1.5, "the normal pages are back and nothing was saved");
                s.go(0);
                break;
            case 25:
                check(s.slide("range", 1) && f.get("range").equals("64") && s.slide("range", 0) && f.get("range").equals("1"), "the slider goes from 1 to 64: " + f.get("range"));
                check(s.slide("range", 0.5) && f.get("range").equals("33"), "the middle of the slider: " + f.get("range"));
                check(s.wheelOver("range", 1) && f.get("range").equals("34") && s.wheelOver("range", -1) && f.get("range").equals("33"), "the wheel over a slider: " + f.get("range"));
                check(s.slide("limited", 1) && s.wheelOver("limited", 1) && f.get("limited").equals("10"), "the wheel stops at the limit: " + f.get("limited"));
                check(s.wheelOver("style", -1) && f.get("style").equals("THICK_LINES") && s.wheelOver("style", 1) && f.get("style").equals("DOTS"), "the wheel over a choice");
                check(!s.wheelOver("name", 1) && f.get("name").equals("chest"), "the wheel leaves text alone");
                check(s.wheelOver("volume", 1) && f.get("volume").equals("0.6") && !s.slide("volume", 1), "a number without limits has a box, and the wheel changes it: " + f.get("volume"));
                s.pressTyping("range");
                break;
            case 26:
                check(!s.slide("range", 1) && s.use("range", "12") && f.get("range").equals("12"), "the # button switches to typing");
                s.pressTyping("range");
                break;
            case 27:
                check(s.slide("range", 0) && config.get().range == 16, "and back to the slider; nothing was saved");
                f.remember();
                check(f.unsaved() == 0 && s.saveText().equals("Save"), "nothing to save: " + s.saveText());
                check(s.slide("range", 1) && s.use("sounds", null) && f.unsaved() == 2 && s.saveText().equals("Save (2)"), "two changes: " + s.saveText());
                check(s.rightClick("range") && f.get("range").equals("16"), "a right-click puts one setting back: " + f.get("range"));
                break;
            case 28:
                check(s.message() != null && !s.rightClick("range"), "and says so; it's on its default now");
                s.pressUndo();
                break;
            case 29:
                check(f.get("range").equals("64") && s.message() != null, "Undo: " + f.get("range"));
                s.go(1);
                break;
            case 30:
                s.pressUndo();
                break;
            case 31:
                check(s.page() == 0 && f.get("sounds").equals("true") && f.unsaved() == 1, "Undo goes to the page of the setting: " + s.page());
                s.pressRedo();
                break;
            case 32:
                check(f.get("sounds").equals("false") && f.canRedo(), "Redo");
                s.pressReset();
                break;
            case 33:
                check(f.changed() == 0 && !f.canRedo(), "Reset to defaults after an undo");
                s.pressUndo();
                break;
            case 34:
                check(f.get("sounds").equals("false") && f.get("range").equals("64") && f.canRedo(), "Reset to defaults is one step to undo");
                check(config.get().range == 16 && config.get().sounds, "nothing was saved");
                f.remember();
                try {   // 0.8.0: somebody edits the file: one setting that isn't touched here, and one that is
                    f.set("limited", "7");
                    Files.write(config.getFile(), "{\"seconds\": 50, \"limited\": 3, \"favorites\": [\"edited\"]}".getBytes(StandardCharsets.UTF_8));
                } catch (java.io.IOException e) {
                    throw new IllegalStateException(e);
                }
                break;
            case 35:
                if (!f.get("seconds").equals("50") && ++edits < 600) {
                    step--;   // the screen looks once a second
                    return;
                }
                check(f.get("seconds").equals("50") && s.message() != null, "an edit of the file shows up on the screen: " + f.get("seconds"));
                check(f.get("limited").equals("7") && f.saved("limited").equals("3"), "what was changed here stays: " + f.get("limited"));
                check(f.save() == null && config.get().seconds == 50 && config.get().limited == 7 && config.get().favorites.size() == 1
                        && !config.editedOnDisk(), "Save keeps both, and the edited list");
                hud = new SettingsForm("logiclib").page("hud", SettingsForm.onOff("hudEnabled", false),
                        SettingsForm.choice("hudCorner", "TOP_LEFT", "TOP_LEFT", "TOP_RIGHT", "BOTTOM_LEFT", "BOTTOM_RIGHT"),
                        SettingsForm.number("hudOffsetX", 4, 0, 2000, true), SettingsForm.number("hudOffsetY", 4, 0, 2000, true),
                        SettingsForm.number("hudScale", 100, 50, 300, true).step(10));
                LogicConfigScreen.open(mc, LogicConfigScreen.create(null, hud).hud(new LogicHudScreen.Example() {
                    @Override
                    public int width(LogicDraw d) {
                        return 60;
                    }

                    @Override
                    public int height(LogicDraw d) {
                        return 20;
                    }

                    @Override
                    public void draw(LogicDraw d) {
                        d.fill(0, 0, 60, 20, 0x80000000);
                        examples++;
                    }
                }));
                break;
            case 36:
                check(!s.pressPlace("hudEnabled") && s.pressPlace("hudCorner"), "a HUD's corner has a button to drag it");
                break;
            case 38:   // 37 is in hudSteps
                check(f == hud && f.get("hudCorner").equals("BOTTOM_RIGHT") && f.unsaved() >= 3, "Done keeps the place: " + f.get("hudCorner"));
                check(f.undo().size() >= 3 && f.get("hudCorner").equals("TOP_LEFT") && f.get("hudOffsetX").equals("4") && f.get("hudScale").equals("100")
                        && !f.canUndo(), "however far it was dragged, it is one step to undo");
                check(s.pressPlace("hudCorner"), "the HUD can be dragged again");
                break;
            case 40:   // 39 is in hudSteps
                check(f.unsaved() == 0 && !f.canUndo() && f.get("hudOffsetY").equals("4"), "Cancel puts it back: " + f.get("hudOffsetY"));
                LogicConfigScreen.open(mc, ConfigScreens.open(LogicLib.MOD_ID, base));
                break;
            case 41:
                check(s.slide("range", 1) && s.use("name", "for big chests"), "two settings for a preset");
                s.pressPresets();
                break;
            case 44:   // 42 and 43 are in presetSteps
                check(f.get("range").equals("64") && f.unsaved() == 2 && config.get().range != 64, "saving a preset saves nothing else");
                check(s.slide("range", 0) && s.use("name", "x"), "other settings now");
                s.pressPresets();
                break;
            case 47:
                check(f.get("range").equals("64") && f.get("name").equals("for big chests") && s.message() != null && s.message().contains("Big chests"),
                        "the preset is filled in: " + s.message());
                check(config.get().range != 64, "but not saved");
                s.pressUndo();
                break;
            case 48:
                check(f.get("range").equals("1") && f.get("name").equals("x"), "and it's one step to undo: " + f.get("range"));
                s.pressPresets();
                break;
            case 53:
                check(f.get("range").equals("1") && f.get("name").equals("x"), "Back changes nothing");
                s.pressCopy();
                check(!s.messageIsProblem() && LogicConfigScreen.pasted().contains("range = 1\n") && LogicConfigScreen.pasted().contains("name = x")
                        && LogicConfigScreen.pasted().startsWith("[logiclib settings, the rest is default]"), "the settings are on the clipboard: " + LogicConfigScreen.pasted());
                LogicConfigScreen.copy("have a look:\n```\n[logiclib settings, the rest is default]\nrange = 9\nhud.scale = 2\n```");
                s.pressPaste();
                break;
            case 55:   // 54 is in presetSteps
                check(f.get("range").equals("9") && f.get("name").equals("chest") && f.get("hud.scale").equals("2") && config.get().range != 9, "pasted settings are filled in, not saved");
                s.pressUndo();
                break;
            case 56:
                check(f.get("range").equals("1") && f.get("name").equals("x"), "pasting is one step to undo");
                LogicConfigScreen.copy("nothing of use");
                s.pressPaste();
                check(LogicConfigScreen.current(mc) == s && s.message() != null, "no settings on the clipboard: " + s.message());
                done = true;
                break;
            default:
                throw new IllegalStateException("no step " + step);
        }
    }

    private static int edits, examples;
    private static SettingsForm hud;

    /** Drags a HUD around (0.9.0): snapping, the other corner, its size, the arrow keys, Default, Done and Cancel. */
    private static void hudSteps(LogicHudScreen h) {
        if (h.frames() == 0) {
            check(++waited < 600, "the HUD screen was never drawn");
            return;
        }
        waited = 0;
        int w = h.width, t = h.height;
        check(examples > 0, "the mod's HUD is drawn");
        check(h.left() == 4 && h.top() == 4 && !h.grab(80, 10) && h.grab(10, 10), "the HUD is at the top left and can be grabbed: " + h.left());
        h.drag(10 + 4, 10 + 40, 0);
        check(h.left() == 4 && h.top() == 44 && hud.get("hudOffsetY").equals("44"), "it snaps to the edge: " + h.left() + ", " + h.top());
        h.drag(10 + 4, 10 + 40, 1);
        check(h.left() == 8 && hud.get("hudOffsetX").equals("8"), "the right button doesn't snap: " + h.left());
        h.drag(w * 2, t * 2, 0);
        check(h.left() == w - 64 && h.top() == t - 24 && hud.get("hudCorner").equals("BOTTOM_RIGHT") && hud.get("hudOffsetX").equals("4"),
                "it stays on the screen, in the corner that is nearest: " + hud.get("hudCorner") + " " + h.left());
        check(h.drop() && !h.drag(20, 20, 0) && h.left() == w - 64, "letting go");
        if (step == 39) {
            h.onClose();
            step++;
            return;
        }
        check(h.wheel(1) && hud.get("hudScale").equals("110") && h.left() == w - 66 - 4 && h.top() == t - 22 - 4, "the wheel changes the size, and it stays at the edge: "
                + hud.get("hudScale") + ", " + h.left());
        h.arrow(-10, 0);
        h.arrow(0, -1);
        check(hud.get("hudOffsetX").equals("14") && hud.get("hudOffsetY").equals("5"), "the arrow keys: " + hud.get("hudOffsetX"));
        h.pressDefault();
        check(h.left() == 4 && h.top() == 4 && hud.get("hudScale").equals("100") && hud.unsaved() == 0, "the Default button");
        h.arrow(w, t);
        check(h.spot().corner.equals("bottom_right") && h.left() == w - 60 && hud.get("hudOffsetX").equals("0"), "never off the screen: " + h.left());
        h.pressDone();
        step++;
    }


    /** Presets (0.10.0): save one, use it, rename and delete it. */
    private static void presetSteps(LogicPresetScreen p) {
        if (p.frames() == 0) {
            check(++waited < 600, "the presets were never drawn");
            return;
        }
        waited = 0;
        PresetPage page = p.page();
        List<Presets.Preset> rows = page.rows();
        Presets.Preset first = rows.isEmpty() ? null : rows.get(0);
        switch (step) {
            case 42:
                check(rows.size() == 1 && first.kind == Presets.Kind.LAST && page.selected() == null, "what was there before the last Save is kept: " + rows.size());
                p.type("Big chests");
                p.pressSave();
                break;
            case 43:
                check(rows.size() == 2 && page.selected() == first && first.name.equals("Big chests") && page.inUse(first) && !page.isProblem(), "saved as a preset: " + page.message());
                check(page.about(9).size() == 2, "nothing to change");
                p.onClose();
                break;
            case 45:
                check(!page.inUse(first), "it isn't in use now");
                p.pressRow(first);
                break;
            case 46:
                check(page.about(9).size() == 4 && page.about(9).get(2).contains("1 > 64"), "what it changes: " + page.about(9));
                p.pressUse();
                break;
            case 49:
                p.pressRow(first);
                break;
            case 50:
                p.type("Wide");
                p.pressRename();
                break;
            case 51:
                check(rows.size() == 2 && first.name.equals("Wide") && page.selected() == first, "it has another name: " + page.message());
                p.pressDelete();
                check(page.rows().size() == 2 && page.isProblem(), "Delete asks first: " + page.message());
                break;
            case 52:
                if (rows.size() == 2) {
                    p.pressDelete();
                    return;
                }
                check(rows.size() == 1 && first.kind == Presets.Kind.LAST, "deleted: " + page.message());
                p.onClose();
                break;
            case 54:
                check(first != null && first.kind == Presets.Kind.PASTED && page.selected() == first && page.about(9).size() >= 5, "what the pasted settings change: " + page.about(9));
                p.pressUse();
                break;
            default:
                throw new IllegalStateException("presets in step " + step);
        }
        step++;
    }

    private static String keys(LogicConfigScreen s) {
        StringBuilder sb = new StringBuilder();
        for (SettingsForm.Row r : s.rows()) {
            sb.append(sb.length() > 0 ? " " : "").append(r.key);
        }
        return sb.toString();
    }

    /** The color picker (0.4.0), opened from the base screen: Done keeps the color, Cancel brings the old one back. */
    private static void colorSteps(Minecraft mc, GuiScreen now) {
        if (step == 12) {
            check(now instanceof LogicConfigScreen && now != base, "Done goes back to the settings, not " + now);
            LogicConfigScreen s = (LogicConfigScreen) now;
            check(s.form().get("color").equals("#3C44AA"), "Done keeps the color: " + s.form().get("color"));
            s.form().set("color", "#00FF88");
            check(s.use("color", null), "the color picker opens again");
            step++;
            return;
        }
        check(now instanceof LogicColorScreen, "the color picker stays open, not " + now);
        LogicColorScreen c = (LogicColorScreen) now;
        if (c.frames() == 0) {
            check(++waited < 600, "the color picker was never drawn");
            return;
        }
        waited = 0;
        SettingsForm f = base.form();
        check(c.color().equals("#00FF88"), "the color picker starts with the color: " + c.color());
        c.slide(LogicColor.HUE, 0);
        check(c.color().equals("#FF0000") && f.get("color").equals("#FF0000"), "the hue slider: " + c.color());
        c.slide(LogicColor.SATURATION, 0);
        c.slide(LogicColor.BRIGHTNESS, 0.5);
        check(f.get("color").equals("#808080"), "the saturation and brightness sliders: " + f.get("color"));
        c.type("#12");
        check(c.color().equals("#808080"), "half a color code changes nothing");
        c.type("336699");
        check(f.get("color").equals("#336699"), "the color code can be typed: " + f.get("color"));
        c.pick(LogicColor.DYES.get(12));
        check(f.get("color").equals("#3C44AA"), "a ready-made color: " + f.get("color"));
        check(previews > 0, "the preview is drawn next to the color picker");
        if (step == 11) {
            c.pressDone();
        } else {
            c.onClose();
        }
        step++;
    }

    /** The rules of {@link SettingsForm} and {@link LogicColor} that don't need a screen. */
    private static void formChecks() {
        SettingsForm.Row n = SettingsForm.number("n", 1.5, 0, 10, false), w = SettingsForm.number("w", 5, 1, 10, true);
        check("2.5".equals(n.check(" 2,50 ")) && n.check("11") == null && n.check("-1") == null && n.check("x") == null && n.check("") == null, "numbers");
        check("7".equals(w.check("7.0")) && w.check("7.5") == null && w.check("0") == null && w.wanted().equals("a whole number from 1 to 10"), "whole numbers");
        SettingsForm.Row c = SettingsForm.color("c", "#112233");
        check("#ABCDEF".equals(c.check("abcdef")) && c.check("#12345") == null && c.check("red") == null, "colors");
        int wrong = 0;
        for (int rgb = 0; rgb <= 0xFFFFFF; rgb += 4099) {
            LogicColor one = new LogicColor(LogicColor.hex(rgb));
            wrong += one.rgb() == rgb && LogicColor.join(one.get(0), one.get(1), one.get(2)) == rgb ? 0 : 1;
        }
        check(wrong == 0, "every color comes back the same, not for " + wrong);
        LogicColor gray = new LogicColor("#3366CC");
        gray.set(LogicColor.SATURATION, 0);
        check(gray.set("#777777") && gray.shown(LogicColor.HUE) == 220 && !gray.set("red") && gray.hex().equals("#777777"), "gray keeps its hue");
        check(LogicColor.DYES.size() == 16, "16 dyes");
        SettingsForm.Row o = SettingsForm.choice("o", "a", "a", "b").orEmpty("options.off"), b = SettingsForm.onOff("b", true);
        check("a".equals(o.next("")) && "b".equals(o.next("A")) && "".equals(o.next("b")) && "false".equals(b.next("true")) && "true".equals(b.next("false")), "buttons go around");
        check(SettingsForm.words("maxRange").equals("Max range") && SettingsForm.words("hud.THICK_LINES").equals("Thick lines"), "readable names");
        int[] saved = new int[1], pressed = new int[1];
        SettingsForm f = new SettingsForm("x").page("p", n, w, c, o, SettingsForm.button("go", form -> "options.on", form -> pressed[0]++))
                .onSave(v -> v.get("w").equals("9") ? "nine isn't allowed" : null).afterSave(() -> saved[0]++);
        check(f.get("o").isEmpty() && f.shown("o").equals("a") && f.set("c", "zz").shown("c").equals("#112233"), "a preview always has a valid value");
        check(f.firstProblem() == c && f.save().contains("zz") && saved[0] == 0, "a bad value isn't saved");
        check(f.set("c", "#445566").set("w", "9").save().startsWith("nine") && saved[0] == 0, "the mod can refuse to save");
        check(f.set("w", "8").save() == null && saved[0] == 1, "saved");
        f.row("go").press(f);
        check(f.changed("w") && f.changed("c") && !f.changed("n") && !f.changed("o") && !f.changed("go") && f.changed() == 2, "changed settings: " + f.changed());
        check(!f.set("n", "1.50").changed("n") && f.set("n", "x").changed("n") && f.set("o", "a").changed("o"), "what counts as changed");
        List<SettingsForm.Row> hits = f.find(" C  o", row -> row.key.equals("c") ? "Color" : "Old color " + row.key, row -> "");
        check(hits.size() == 5 && hits.get(0) == n && f.find("color", row -> row.key.equals("c") ? "Color" : "Old color", row -> "").get(0) == c
                && f.find("zzz", row -> "", row -> "").isEmpty() && f.find("", row -> "", row -> "").size() == 5
                && f.find("deep", row -> "", row -> row == w ? "Deeper" : "").equals(Collections.singletonList(w)), "the search");
        check(w.limits()[0].equals("1") && w.limits()[1].equals("10") && c.limits() == null
                && SettingsForm.number("x", 0, Double.NEGATIVE_INFINITY, 5, false).limits() == null, "limits");
        check(n.step() == 0.1 && w.step() == 1 && SettingsForm.number("x", 1, 0.25, 4, false).step() == 0.01
                && SettingsForm.number("x", 1, 0, 50, false).step() == 0.5, "steps: " + n.step());
        check(n.nudge("1.5", 3).equals("1.8") && n.nudge("0.05", -1).equals("0") && n.nudge("x", 1).equals("1.6") && w.nudge("9", 5).equals("10"), "steps up and down");
        check(n.at(0.333).equals("3.3") && n.at(2).equals("10") && n.at(-1).equals("0") && n.position("2.5") == 0.25 && n.position("x") == 0, "places on the slider");
        SettingsForm.Row five = SettingsForm.number("x", 10, 3, 20, true).step(5);
        check(five.at(0.3).equals("8") && five.at(1).equals("20") && five.nudge("18", 1).equals("20"), "a step of 5");
        check(n.slides() && w.slides() && !c.slides() && !SettingsForm.number("x", 0, 0, 5000, true).slides()
                && SettingsForm.number("x", 0, 0, 5000, true).step(10).slides(), "which numbers slide");
        undoChecks();
        hudChecks();
        presetChecks();
        textChecks();
        f.reset();
        check(f.changed() == 0 && pressed[0] == 1 && f.get("w").equals("5") && f.get("c").equals("#112233") && f.get("o").isEmpty(), "reset");
    }

    /** Finding a HUD's settings and the math of dragging it (0.9.0). */
    private static void hudChecks() {
        SettingsForm.Row corner = SettingsForm.choice("hud.corner", "top_right", "top_left", "top_right", "bottom_left", "bottom_right"),
                three = SettingsForm.choice("bar.corner", "top_left", "top_left", "top_right", "top"), alone = SettingsForm.choice("menuCorner", "top_left",
                "top_left", "top_right", "bottom_left", "bottom_right"), odd = SettingsForm.choice("spot", "top_left", "top_left", "top_right", "bottom_left", "bottom_right");
        SettingsForm f = new SettingsForm("x").page("hud", corner, SettingsForm.number("hud.x", 4, 0, 500, true), SettingsForm.number("hud.y", 8, 0, 500, true),
                SettingsForm.number("hud.size", 1, 0.5, 3, false), SettingsForm.onOff("hud.on", true)).page("more", three, alone, odd,
                SettingsForm.number("across", 0, 0, 50, true), SettingsForm.number("down", 0, 0, 50, true));
        HudSpot.Keys k = f.hud(corner);
        check(k != null && k.x.equals("hud.x") && k.y.equals("hud.y") && k.scale.equals("hud.size") && k.on.equals("hud.on"), "a HUD's settings are found by their names");
        check(f.hud(three) == null && f.hud(alone) == null && f.hud(odd) == null && f.hud("spot", "across", "down", null, null).hud(odd).scale == null, "others only when the mod says so");
        HudSpot s = f.hudSpot(k, false);
        check(s.right() && !s.bottom() && s.left(400, 100) == 296 && s.top(300, 40) == 8 && s.resizes(), "a HUD at the top right");
        int[] lines = s.move(152, 128, 400, 300, 100, 40, true);
        check(lines[0] == 200 && lines[1] == 150 && s.left(400, 100) == 150 && s.top(300, 40) == 130, "it snaps to the middle: " + s.left(400, 100));
        lines = s.move(158, 120, 400, 300, 100, 40, true);
        check(lines[0] == -1 && lines[1] == -1 && s.corner.equals("top_right") && s.x == 142 && s.y == 120, "not from far away: " + s.corner + " " + s.x);
        s.move(20, 290, 400, 300, 100, 40, false);
        check(s.corner.equals("bottom_left") && s.x == 20 && s.y == 0 && s.left(60, 100) == 0, "never off the screen: " + s.corner + " " + s.y);
        check(s.resize(-100) && s.scale == 0.5 && !s.resize(-1) && s.resize(1) && s.scale == 0.55, "sizes: " + s.scale);
        f.moveHud(k, s);
        check(f.get("hud.corner").equals("bottom_left") && f.get("hud.x").equals("20") && f.get("hud.y").equals("0") && f.get("hud.size").equals("0.55"), "written: " + f.get("hud.size"));
        check(f.hudSpot(k, true).same(new HudSpot("TOP-RIGHT", 4, 8, 1)) && f.hudSpot(k, false).same(s) && s.same(s.copy().limit(1, 1)), "read back");
        HudSpot far = f.hudSpot(f.hud(odd), false);
        far.move(100, 0, 400, 300, 40, 40, false);
        check(far.x == 50, "within the setting's limits: " + far.x);
    }

    /** Presets on disk and what the list of them does (0.10.0). */
    private static void presetChecks() {
        java.nio.file.Path dir = config.getFile().resolveSibling("logiclib-selftest-presets");
        SettingsForm f = new SettingsForm("My Mod").page("p", SettingsForm.number("range", 16, 1, 64, true), SettingsForm.onOff("sound", true),
                SettingsForm.color("color", "#FFAA00"), SettingsForm.text("text", "a"), SettingsForm.button("go", form -> "options.on", form -> { }))
                .preset("quietMode", "sound", "false").presetsIn(dir);
        f.remember();
        Presets all = f.presets();
        try {
            for (Presets.Preset old : all.list()) {
                all.delete(old);
            }
            PresetPage page = new PresetPage(f, (key, text, args) -> text, row -> row.key, (row, v) -> v);
            check(page.rows().size() == 1 && page.name(page.rows().get(0)).equals("Quiet mode") && page.suggest().equals("Preset 1"), "a preset of the mod");
            page.select(page.rows().get(0));
            check(page.about(9).equals(Arrays.asList("Comes with the mod", "Changes 1 setting:", "sound: true > false")), "about it: " + page.about(9));
            check(page.use().startsWith("Quiet mode") && f.get("sound").equals("false") && page.inUse(page.selected()) && !page.delete() && !page.rename("x"), "used, and it can't be deleted");
            f.set("range", "40").set("color", "00ff00").set("text", "a \"b\" \u00e9");
            check(page.save("  \u00a7cFar:  away/.. ") && page.selected().name.equals("Far: away/..") && Files.exists(all.folder().resolve("far-away.json"))
                    && all.folder().equals(dir.resolve("my_mod")), "saved under any name: " + page.message());
            f.reset();
            check(f.changed() == 0 && !page.inUse(page.selected()) && page.about(9).size() == 6 && page.about(4).size() == 4 && page.about(4).get(3).equals("and 3 more"), "it changes four: " + page.about(4));
            check(page.use() != null && f.get("range").equals("40") && f.get("color").equals("#00FF00") && f.get("text").equals("a \"b\" \u00e9") && f.undo().size() == 4, "used: " + f.get("text"));
            check(!page.save("far: AWAY/..") && page.isProblem() && page.save("far: AWAY/..") && all.list().size() == 2 && page.inUse(page.selected()), "replacing asks first: " + page.message());
            check(page.save("far away") && all.list().size() == 3 && Files.exists(all.folder().resolve("far-away-2.json")), "a name that would be the same file");
            check(!page.rename("FAR: away/..") && !page.rename(" ") && page.rename("Con") && page.selected().name.equals("Con") && !page.save("\u00a7a"), "renaming: " + page.message());
            check(page.save("CON.") && Files.exists(all.folder().resolve("preset-con.json")), "a name Windows doesn't allow");
            f.set("range", "x");
            check(!page.save("bad") && page.message().contains("range") && all.find("bad") == null, "a bad value isn't saved in a preset: " + page.message());
            f.set("range", "50");
            check(f.save() == null && all.list().get(all.list().size() - 1).kind == Presets.Kind.LAST
                    && "16".equals(all.list().get(all.list().size() - 1).values.get("range")), "what was there before Save is kept");
            check(f.save() == null && "16".equals(all.list().get(all.list().size() - 1).values.get("range")), "but not when nothing changed");
            // a file from another version, and broken ones
            Files.write(all.folder().resolve("old.json"), "{\"settings\": {\"range\": 7, \"sound\": true, \"color\": \"red\", \"gone\": 1, \"go\": \"x\", \"list\": [1]}}".getBytes(StandardCharsets.UTF_8));
            Files.write(all.folder().resolve("broken.json"), "{\"settings\": ".getBytes(StandardCharsets.UTF_8));
            Files.write(all.folder().resolve("empty.json"), "".getBytes(StandardCharsets.UTF_8));
            Presets.Preset old = all.find("old");
            check(old != null && f.leftOut(old.values) == 3 && f.fill(old.values).size() == 1 && f.get("range").equals("7") && f.get("color").equals("#FFAA00"), "only what this version knows is used");
            check(all.find("broken") == null && all.find("empty") == null && all.list().size() == 6, "broken files don't hide the others: " + all.list().size());
            for (int i = 0; i < 9; i++) {
                all.save("many " + i);
            }
            page = new PresetPage(f, (key, text, args) -> text, row -> row.key, (row, v) -> v);
            page.go(-1);
            check(page.pages() == 3 && page.page() == 2 && page.rows().size() == 1, "pages: " + page.pages() + " " + page.rows().size());
            page.select(all.find("old"));
            check(!page.delete() && page.delete() && all.find("old") == null && page.selected() == null, "deleting asks first");
            check(new SettingsForm("x").page("p", SettingsForm.onOff("a", true)).withoutPresets().presetsIn(dir).presets() == null, "a mod can leave them out");
            boolean refused = false;
            try {
                f.preset("wrong", "range", "900");
            } catch (IllegalArgumentException e) {
                refused = true;
            }
            check(refused, "a preset of the mod with a bad value is noticed right away");
            for (Presets.Preset p : all.list()) {
                all.delete(p);
            }
            Files.deleteIfExists(all.folder().resolve("broken.json"));
            Files.deleteIfExists(all.folder().resolve("empty.json"));
            Files.delete(all.folder());   // fails if anything is left
            Files.delete(dir);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Settings as text and back (0.11.0). */
    private static void textChecks() {
        java.nio.file.Path dir = config.getFile().resolveSibling("logiclib-selftest-pasted");
        SettingsForm f = new SettingsForm("mymod").page("p", SettingsForm.number("range", 16, 1, 64, true), SettingsForm.onOff("hud.on", true),
                SettingsForm.text("note", "a"), SettingsForm.text("token", "secret").keepPrivate(), SettingsForm.choice("look", "dots", "dots", "lines"),
                SettingsForm.button("go", form -> "options.on", form -> { })).presetsIn(dir);
        String head = "[mymod settings, the rest is default]";
        check(f.copy().equals(head), "nothing changed, nothing written: " + f.copy());
        f.set("range", "48.0").set("note", " a = \"b\"\n\\n: ").set("token", "hidden").set("look", "LINES");
        String text = f.copy();
        check(text.equals(head + "\nrange = 48\nnote = \" a = \"b\"\\n\\\\n: \"\nlook = lines") && !text.contains("hidden"), "only changed settings, and no private ones: " + text);
        SettingsText.Read r = SettingsText.read(f, "Try mine:\r\nrange = 3\r\n> ```\r\n> " + text.replace("\n", "\r\n> ") + "\r\n> ```");
        check("mymod".equals(r.mod) && f.changesTo(r.values).isEmpty() && f.leftOut(r.values) == 0 && r.values.size() == 4 && !r.values.containsKey("token"), "the same comes back from a chat: " + r.values);
        f.reset();
        check(f.fill(r.values).size() == 3 && f.get("note").equals(" a = \"b\"\n\\n: ") && f.get("token").equals("secret"), "filled in: " + f.get("note"));
        check(f.fill(SettingsText.read(f, head).values).size() == 3 && f.changed() == 0, "an empty list means all defaults");
        r = SettingsText.read(f, "[Other settings, the rest is default]\nrange = 5");
        check("Other".equals(r.mod) && r.values.isEmpty(), "settings of another mod");
        r = SettingsText.read(f, "[other settings]\nrange = 5\n[MyMod settings]\nRANGE: 6\nnew.thing = 1\nlook = squares\ntoken = x");
        check(r.values.size() == 3 && f.fill(r.values).size() == 1 && f.get("range").equals("6") && f.leftOut(r.values) == 2 && f.get("token").equals("secret"), "two mods in one text: " + r.values);
        r = SettingsText.read(f, "my file: {\"range\": 20, \"hud\": {\"on\": false}, \"list\": [1], \"note\": \"x\"} ok?");
        check(r.mod == null && r.values.size() == 3 && f.fill(r.values).size() == 3 && f.get("hud.on").equals("false"), "a config file: " + r.values);
        r = SettingsText.read(f, "{\"name\": \"n\", \"mod\": \"other\", \"time\": 1, \"settings\": {\"range\": 20}}");
        check("other".equals(r.mod) && r.values.isEmpty() && SettingsText.read(f, "{\"mod\": \"mymod\", \"settings\": {\"range\": 21}}").values.toString().equals("{range=21}"), "a preset file");
        for (String nothing : new String[]{null, "", "hello", "{", "{}", "a = b", "http://x.y", "[mymod settings]", "}{", "{\"a\": {\"b\": 1}}"}) {
            check(SettingsText.read(f, nothing).values.isEmpty(), "nothing in it: " + nothing);
        }
        try {
            f.remember();
            PresetPage page = new PresetPage(f, (key, t, args) -> t, row -> row.key, (row, v) -> v);
            check(!page.paste("range") && page.isProblem() && !page.paste("[stash_radar settings]\nrange = 1") && page.message().contains("Stash radar"), "not for this mod: " + page.message());
            check(page.paste("range = 33\nzoom = 2") && page.selected().kind == Presets.Kind.PASTED && page.about(9).get(3).startsWith("1 left out"), "pasted: " + page.about(9));
            check(page.save("From a friend") && page.selected().values.get("range").equals("33") && page.selected().values.size() == 5 && page.rows().size() == 1 && f.get("range").equals("20"), "saved as a preset right away: " + page.message());
            check(page.copy().contains("range = 33") && !page.copy().contains("secret") && page.message() != null, "a preset can be copied: " + page.copy());
            check(page.paste(page.copy()) && page.about(9).contains("range: 20 > 33") && !page.rename("x") && page.delete() && page.rows().size() == 1, "the pasted one can be taken away: " + page.message());
            page.select(null);
            f.set("range", "x");
            check(page.copy() == null && page.isProblem() && f.copy() == null, "a bad value isn't copied");
            for (Presets.Preset p : f.presets().list()) {
                f.presets().delete(p);
            }
            Files.delete(f.presets().folder());
            Files.delete(dir);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Undo, redo and what isn't saved yet (0.7.0). */
    private static void undoChecks() {
        SettingsForm.Row a = SettingsForm.number("a", 1, 0, 100, true), b = SettingsForm.text("b", "x"), c = SettingsForm.onOff("c", false);
        SettingsForm f = new SettingsForm("x").page("p", a, b, c);
        f.set("a", "7").remember();
        check(!f.canUndo() && f.unsaved() == 0 && f.undo().isEmpty() && f.redo().isEmpty() && f.saved("a").equals("7"), "a fresh form has nothing to undo");
        f.set("a", "8").set("a", "80").set("b", "xy").set("a", "8");
        check(f.unsaved() == 2 && f.unsaved("a") && !f.unsaved("c"), "two aren't saved: " + f.unsaved());
        check(f.undo().equals(Collections.singletonList(a)) && f.get("a").equals("80"), "undo the last one: " + f.get("a"));
        check(f.undo().equals(Collections.singletonList(b)) && f.undo().equals(Collections.singletonList(a)) && f.get("a").equals("7") && !f.canUndo(), "typing is one step: " + f.get("a"));
        check(f.redo().equals(Collections.singletonList(a)) && f.get("a").equals("80") && f.canRedo(), "redo");
        f.set("c", "true");
        check(!f.canRedo() && f.set("c", "false").canUndo() && f.undo().equals(Collections.singletonList(a)), "a change that was taken back by hand is no step");
        f.begin();
        f.set("a", "1").set("b", "zz").set("a", "2");
        f.end();
        check(f.undo().size() == 2 && f.get("a").equals("7") && f.get("b").equals("x"), "one step for several settings");
        f.begin();
        f.set("a", "9").set("a", "7");
        f.end();
        check(!f.canUndo(), "trying and going back is no step");
        check(f.reset("a") && !f.reset("a") && f.get("a").equals("1") && f.unsaved("a") && f.undo().size() == 1 && f.get("a").equals("7"), "one setting to its default");
        f.set("a", "7.0");
        check(!f.unsaved("a") && f.set("a", "x").unsaved("a"), "the same number written differently isn't a change");
        f.set("a", "9");
        check(f.save() == null && f.unsaved() == 0 && !f.canUndo() && f.saved("a").equals("9"), "after saving");
        for (int i = 0; i < 300; i++) {
            f.set(i % 2 == 0 ? "a" : "b", String.valueOf(i % 100));
        }
        int steps = 0;
        while (f.canUndo()) {
            f.undo();
            steps++;
        }
        check(steps == 100 && f.asksBeforeClosing() && !f.askBeforeClosing(false).asksBeforeClosing(), "a hundred steps: " + steps);
    }

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            throw new IllegalStateException(what);
        }
    }
}
