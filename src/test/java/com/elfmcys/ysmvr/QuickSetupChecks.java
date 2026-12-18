package com.elfmcys.ysmvr;

import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

public final class QuickSetupChecks {
    private static int checks;

    public static void main(String[] args) throws Exception {
        firstRun();
        choices();
        layout();
        artwork();
        System.out.println("QuickSetupChecks: " + checks + " checks passed");
    }

    private static void firstRun() throws Exception {
        Path dir = Files.createTempDirectory("ysmvr-quick");
        try {
            require(QuickSetupState.pending(dir), "fresh install");
            Files.writeString(dir.resolve("ysmvr-bindings.json"), "{}");
            require(QuickSetupState.pending(dir), "auto-created bindings do not suppress a later VR start");
            QuickSetupState.complete(dir);
            require(!QuickSetupState.pending(dir), "confirmed once for this install");
            Files.delete(dir.resolve("ysmvr-quick-setup.txt"));
            require(!QuickSetupState.pending(dir), "keep legacy bindings");
            Files.delete(dir.resolve("ysmvr-bindings.json"));
            Files.writeString(dir.resolve("ysmvr-body.json"), "{\"trackingMode\":5}");
            require(!QuickSetupState.pending(dir), "do not prompt a returning mode 5 player");
            Files.delete(dir.resolve("ysmvr-body.json"));
            Files.createDirectory(dir.resolve("ysmvr-models"));
            Files.writeString(dir.resolve("ysmvr-models/default.json"), "{}");
            require(!QuickSetupState.pending(dir), "recognize an existing per-avatar profile");
        } finally {
            try (var paths = Files.walk(dir)) {
                for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }

        var first = new QuickSetupState.FirstRun();
        for (int i = 0; i < 45; i++) require(!first.tick(true, false), "desktop never triggers");
        for (int i = 0; i < 22; i++) require(!first.tick(true, true), "wait for VR startup");
        require(!first.tick(false, true), "do not interrupt other screens");
        for (int i = 0; i < 29; i++) require(!first.tick(true, true), "delay starts over");
        require(first.tick(true, true), "ready");
        first.dismiss();
        first.resetDelay();
        for (int i = 0; i < 45; i++) require(!first.tick(true, true), "later stays dismissed this session");
    }

    private static void choices() {
        require(QuickSetupState.recommend(false, true, true, true) == -1, "incomplete head/hands");
        require(QuickSetupState.recommend(true, false, true, true) == 0, "no waist or feet");
        require(QuickSetupState.recommend(true, true, false, true) == 1, "needs both knees");
        require(QuickSetupState.recommend(true, true, true, false) == 2, "knee tracking without elbows");
        require(QuickSetupState.recommend(true, true, true, true) == 3, "all joints");
        var fresh = new QuickSetupState(1, false, 3, true);
        require(fresh.selected == 3 && !fresh.detached, "fresh install follows recommendation");
        fresh.choose(1);
        fresh.update(0);
        require(fresh.selected == 1 && fresh.recommendation == 0, "never replace manual selection");
        for (int m = 0; m <= 5; m++) {
            require(DetachedHands.supportsMode(m) == (m != 4), "only ordinary presets plus existing mode 5");
            var old = new QuickSetupState(m, true, 0, false);
            old.detached = false;
            old.update(3);
            require(old.selected == m, "opening the wizard or changing arms cannot change tracking");
            for (int id = 0; id < 4; id++) {
                require(QuickSetupView.selected(id, old) == (id == m), "no false selection for special modes");
            }
            for (int id = 0; id < 4; id++) {
                old.choose(id);
                require(old.selected == id && old.originalMode == m, "draft not applied");
            }
        }
    }

    private static void layout() {
        for (int[] size : new int[][]{{320,240},{427,240},{640,360},{768,768},{960,540},{1920,1080},{3840,1080}}) {
            var fit = QuickSetupView.Fit.forSize(size[0], size[1]);
            for (int i = 0; i < QuickSetupView.BUTTONS.length; i++) {
                var a = fit.project(QuickSetupView.BUTTONS[i]);
                require(a.x() > 0 && a.y() > 0 && a.x() + a.w() < size[0] && a.y() + a.h() < size[1]
                        && a.h() >= 16, "all targets fit");
                for (int j = 0; j < i; j++) {
                    var b = fit.project(QuickSetupView.BUTTONS[j]);
                    require(a.x() >= b.x() + b.w() || b.x() >= a.x() + a.w()
                            || a.y() >= b.y() + b.h() || b.y() >= a.y() + a.h(), "click targets do not overlap");
                }
            }
        }
    }

    private static void artwork() throws Exception {
        try (var input = QuickSetupChecks.class.getResourceAsStream("/assets/ysmvr/textures/gui/quick_setup.png")) {
            require(input != null, "quick setup atlas packaged");
            var atlas = ImageIO.read(input);
            require(atlas.getWidth() == 1024 && atlas.getHeight() == 512, "atlas resolution");
            int[][] points = {{0,11,0},{-41,58,0},{41,58,0},{0,58,1},{-16,113,1},{16,113,1},
                    {-11,85,2},{11,85,2},{-26,43,3},{26,43,3}};
            for (int mode = 0; mode < 4; mode++) {
                for (int[] p : points) {
                    int rgb = atlas.getRGB(2 * (mode * 128 + 56 + p[0]), 2 * p[1]);
                    require((rgb == (p[2] == 0 ? 0xffffcb31 : 0xff50f4c3)) == (mode >= p[2]),
                            "correct marker on each depicted joint");
                }
            }
        }
    }

    private static void require(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
