package com.cosmiclogic.logiclib.config;

import com.cosmiclogic.logiclib.LogicLib;
import com.cosmiclogic.logiclib.platform.Services;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The automatic test of {@link LogicConfig} inside the real game (each Minecraft version brings its own Gson). Only runs
 * if {@code config/logiclib-selftest} exists, which only the build server creates. Logs PASS or FAIL.
 */
public final class ConfigSelfTest {

    enum Corner { TOP_LEFT, BOTTOM_RIGHT }

    static class Hud {
        boolean on = false;
        @LogicConfig.Range(min = 50, max = 300)
        int scale = 100;
    }

    static class Sample {
        boolean sounds = true;
        @LogicConfig.Range(min = 1, max = 64)
        int range = 16;
        double speed = 1.5;
        String name = "chest";
        Corner corner = Corner.TOP_LEFT;
        List<String> favorites = new ArrayList<>(Arrays.asList("a", "b"));
        Hud hud = new Hud();
        String note;
    }

    private ConfigSelfTest() {
    }

    public static void runIfAsked() {
        Path dir = Services.PLATFORM.getConfigDir();
        if (!Files.exists(dir.resolve("logiclib-selftest"))) {
            return;
        }
        try {
            int checks = run(dir.resolve("logiclib-selftest-config"));
            LogicLib.LOG.info("LogicLib config selftest PASS ({} checks)", checks);
        } catch (Throwable t) {
            LogicLib.LOG.error("LogicLib config selftest FAIL: {}", t.toString());
        }
    }

    private static int checks;

    static int run(Path dir) throws Exception {
        checks = 0;
        Path file = dir.resolve("selftest-sample.json");
        Files.createDirectories(dir);
        Files.deleteIfExists(file);

        LogicConfig<Sample> c = LogicConfig.at(file, Sample.class, Sample::new);
        check(c.get().range == 16 && c.problems().isEmpty() && text(file).contains("\"favorites\""), "a new file has the defaults");

        // One bad value each: only that setting goes back to its default, everything else is kept.
        String[] bad = {"\"sounds\": \"maybe\"", "\"range\": \"abc\"", "\"range\": 20.5", "\"range\": 99999999999", "\"range\": 65", "\"range\": 0",
                "\"range\": null", "\"range\": true", "\"speed\": \"fast\"", "\"name\": [1]", "\"corner\": \"MIDDLE\"", "\"favorites\": 7",
                "\"hud\": 3", "\"hud\": {\"on\": true, \"scale\": 9000}"};
        for (String b : bad) {
            boolean isRange = b.startsWith("\"range\"");
            write(file, "{" + (isRange ? "\"speed\": 4.0" : "\"range\": 40") + ", " + b + "}");
            c.load();
            check(c.problems().size() == 1, b + ": one problem, not " + c.problems());
            check(isRange ? c.get().range == 16 && c.get().speed == 4.0 : c.get().range == 40, b + ": the other settings are kept");
            check(c.problems().get(0).contains(b.substring(1, b.indexOf('"', 1))), b + ": the warning names it");
            check(c.get().hud.scale == 100 && c.get().corner == Corner.TOP_LEFT && c.get().sounds && c.get().speed >= 1.5
                    && c.get().favorites.size() == 2 && c.get().name.equals("chest"), b + ": the default is used");
            check(!Files.exists(dir.resolve("selftest-sample.json.broken")), b + ": the file isn't thrown away");
            c.load();
            check(c.problems().isEmpty(), b + ": the file was fixed");
        }
        check(c.get().hud.on, "a good value next to a bad one in a group is kept");

        // Text that means the right thing.
        write(file, "{\"sounds\": \"off\", \"range\": \"20\", \"speed\": \"2\", \"name\": 5, \"corner\": \"bottom_right\", \"favorites\": [], \"hud\": {\"on\": \"yes\"}, \"note\": \"hi\", \"old\": 1}");
        c.load();
        Sample v = c.get();
        check(c.problems().isEmpty(), "no problems: " + c.problems());
        check(!v.sounds && v.range == 20 && v.speed == 2 && v.name.equals("5") && v.corner == Corner.BOTTOM_RIGHT && v.favorites.isEmpty()
                && v.hud.on && v.hud.scale == 100, "text that means the right thing is accepted");
        check("hi".equals(v.note) && !text(file).contains("\"old\""), "a setting without a default is kept, an unknown one is not");

        // Changing and saving.
        v.range = 33;
        c.save();
        check(LogicConfig.at(file, Sample.class, Sample::new).get().range == 33, "saved values come back");

        editChecks(file);

        // Not JSON at all: defaults, and the old file is kept.
        write(file, "{\"range\": 40,,,");
        c.load();
        check(c.get().range == 16 && c.problems().size() == 1, "a broken file gives the defaults");
        check(text(dir.resolve("selftest-sample.json.broken")).contains(",,,"), "a broken file is kept");
        Files.delete(dir.resolve("selftest-sample.json.broken"));
        Files.delete(file);
        Files.delete(dir);
        return checks;
    }

    /** Edits while the game runs (0.8.0), with the real watcher. */
    private static void editChecks(Path file) throws Exception {
        write(file, "{\"range\": 20}");
        int[] told = new int[1];
        LogicConfig<Sample> c = LogicConfig.at(file, Sample.class, Sample::new).watch(v -> v.name = v.name.equals("bad") ? "checked" : v.name)
                .onChange(v -> told[0]++);
        check(!c.editedOnDisk() && !Files.exists(file.resolveSibling(file.getFileName() + ".tmp")), "our own file isn't an edit");
        c.get().range = 21;
        c.save();
        Thread.sleep(ConfigWatcher.EVERY_MILLIS * 2 + 500);
        check(told[0] == 0 && c.get().range == 21, "saving isn't an edit");
        String edit = "{\"range\": 22, \"name\": \"bad\", \"hud\": {\"scale\": 9999}}";
        write(file, edit);
        check(c.editedOnDisk() && c.peek().range == 22 && c.get().range == 21, "looking at the file without using it");
        for (int i = 0; i < 100 && told[0] == 0; i++) {
            Thread.sleep(100L);
        }
        check(told[0] == 1 && c.get().range == 22 && c.get().hud.scale == 100 && c.problems().size() == 1, "an edit loads by itself: " + c.get().range);
        check(c.get().name.equals("checked") && text(file).equals(edit), "the mod checks it first, and the open file is left alone");
        write(file, "{\n  \"range\": 23,\n  \"name\": \"x\" \"speed\": 2\n}");
        for (int i = 0; i < 100 && !c.problems().toString().contains("typo"); i++) {
            Thread.sleep(100L);
        }
        check(c.problems().toString().contains("line 3") && c.get().range == 22 && c.peek() == null, "a typo changes nothing and says where: " + c.problems());
        check(!Files.exists(file.resolveSibling(file.getFileName() + ".broken")), "the file with the typo is left alone");
        write(file, "{\"range\": 24}");
        for (int i = 0; i < 100 && told[0] == 1; i++) {
            Thread.sleep(100L);
        }
        check(told[0] == 2 && c.get().range == 24 && c.problems().isEmpty(), "and loads once it's fixed");
    }

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) {
            throw new IllegalStateException(what);
        }
    }

    private static void write(Path file, String text) throws Exception {
        Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    private static String text(Path file) throws Exception {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
