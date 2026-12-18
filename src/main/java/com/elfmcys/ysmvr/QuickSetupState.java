package com.elfmcys.ysmvr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Choices are a draft until Apply. Old experimental modes never map to an ordinary preset. */
final class QuickSetupState {
    static final int NO_VR = -2, WAITING = -1;
    private static final String MARKER = "ysmvr-quick-setup.txt";
    private static final String PENDING = "pending";
    final int originalMode;
    int selected, recommendation;
    boolean detached;
    private boolean followRecommendation;

    QuickSetupState(int current, boolean detached, int detected, boolean firstRun) {
        originalMode = current;
        this.detached = detached;
        selected = current;
        followRecommendation = firstRun && current < 4;
        update(detected);
    }

    void update(int detected) {
        recommendation = detected;
        if (followRecommendation && detected >= 0) selected = detected;
    }

    void choose(int mode) {
        if (mode < 0 || mode > 3) throw new IllegalArgumentException("Invalid quick preset");
        followRecommendation = false;
        selected = mode;
    }

    static int recommend(boolean headAndHands, boolean waistAndFeet, boolean knees, boolean elbows) {
        return !headAndHands ? WAITING : !waistAndFeet ? 0 : !knees ? 1 : !elbows ? 2 : 3;
    }

    // Probe before the tracker creates default bindings and the model store auto-saves.
    // Explicit pending survives a desktop-only launch and "later" across game restarts.
    static boolean pending(Path config) throws IOException {
        Path marker = config.resolve(MARKER);
        if (Files.exists(marker)) return PENDING.equals(Files.readString(marker).trim());
        for (String name : new String[]{"ysmvr-body.json", "ysmvr-view.json", "ysmvr-bindings.json",
                "ysmvr-model-profiles.json"}) {
            if (Files.exists(config.resolve(name))) return false;
        }
        Path profiles = config.resolve("ysmvr-models");
        if (Files.isDirectory(profiles)) {
            try (var files = Files.list(profiles)) {
                if (files.anyMatch(p -> p.getFileName().toString().endsWith(".json"))) return false;
            }
        }
        Files.createDirectories(config);
        Files.writeString(marker, PENDING);
        return true;
    }

    static void complete(Path config) throws IOException {
        Files.writeString(config.resolve(MARKER), "complete");
    }

    static final class FirstRun {
        private int readyTicks;
        private boolean offered;
        boolean offered() { return offered; }
        void dismiss() { offered = true; }
        void resetDelay() { readyTicks = 0; }

        boolean tick(boolean free, boolean activeHeadset) {
            if (offered || !free || !activeHeadset) {
                resetDelay();
                return false;
            }
            return ++readyTicks >= 30;
        }
    }
}
