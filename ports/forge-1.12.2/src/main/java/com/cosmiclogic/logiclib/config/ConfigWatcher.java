package com.cosmiclogic.logiclib.config;

import com.cosmiclogic.logiclib.LogicLib;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Looks once a second whether a watched file was edited (0.8.0). One quiet thread for all mods, started with the first
 * file. A file counts as edited when it has stayed the same for one look, so a half-written file isn't read.
 */
final class ConfigWatcher {

    static final long EVERY_MILLIS = 1000L;

    private static final class Watched {
        final Path file;
        final Runnable edited;
        /** What the file looked like when it was last read, and one look ago. */
        String known;
        String before;

        Watched(Path file, Runnable edited) {
            this.file = file;
            this.edited = edited;
            this.known = this.before = stamp(file);
        }
    }

    private static final List<Watched> FILES = new CopyOnWriteArrayList<>();
    private static Thread thread;

    private ConfigWatcher() {
    }

    static synchronized void add(Path file, Runnable edited) {
        FILES.add(new Watched(file, edited));
        if (thread == null) {
            thread = new Thread(ConfigWatcher::run, "LogicLib config watcher");
            thread.setDaemon(true);
            thread.start();
        }
    }

    /** Time and size of the file, or "" when there is none. */
    static String stamp(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis() + "/" + Files.size(file);
        } catch (Exception gone) {
            return "";
        }
    }

    private static void run() {
        while (true) {
            try {
                Thread.sleep(EVERY_MILLIS);
            } catch (InterruptedException stop) {
                return;
            }
            look();
        }
    }

    /** One look at every file. */
    static void look() {
        for (Watched w : FILES) {
            String now = stamp(w.file);
            boolean calm = now.equals(w.before);
            w.before = now;
            if (!calm || now.isEmpty() || now.equals(w.known)) {
                continue;
            }
            w.known = now;
            try {
                w.edited.run();
            } catch (Throwable t) {
                LogicLib.LOG.warn("Couldn't load the changed {}: {}", w.file.getFileName(), t.toString());
            }
        }
    }
}
