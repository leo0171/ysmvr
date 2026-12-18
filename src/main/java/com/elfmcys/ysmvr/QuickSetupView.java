package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

/** Logical coordinates shared by Minecraft's real buttons and the offline layout check. */
final class QuickSetupView {
    static final int WIDTH = 508, HEIGHT = 356;
    static final int SETTINGS = 6, LATER = 7, APPLY = 8;
    static final String[] LABELS = {"ysmvr.quick.simple", "ysmvr.quick.basic", "ysmvr.quick.full_legs", "ysmvr.quick.vivecraft_fbt",
            "ysmvr.quick.attached_arms", "ysmvr.quick.free_forearms", "ysmvr.quick.settings", "ysmvr.quick.set_up_later", "ysmvr.quick.apply"};
    private static final String[] NOTES = {"ysmvr.quick.hmd_controllers", "ysmvr.quick.add_waist_and_feet", "ysmvr.quick.add_knees", "ysmvr.quick.add_elbows"};
    private static final String[] STATUS = {"ysmvr.quick.hmd_and_controllers_found", "ysmvr.quick.waist_and_feet_found", "ysmvr.quick.knees_found", "ysmvr.quick.full_tracking_detected"};
    private static final int WHITE = 0xfff4f7ff, DIM = 0xffb9c8df, MINT = 0xff54f3c5, INK = 0xff102436;
    private static final int EDGE = 0xff62748f, PANEL = 0xfd152136, TILE = 0xff1c293f;
    record Box(int x, int y, int w, int h) {}
    static final Box[] BUTTONS = {
            new Box(13, 62, 116, 151), new Box(135, 62, 116, 151),
            new Box(257, 62, 116, 151), new Box(379, 62, 116, 151),
            new Box(13, 247, 238, 54), new Box(257, 247, 238, 54),
            new Box(13, 315, 102, 29), new Box(257, 315, 102, 29), new Box(368, 315, 127, 29)
    };

    record Fit(float scale, float left, float top) {
        static Fit forSize(int width, int height) {
            float scale = Math.min(width / (WIDTH + 16f), height / (HEIGHT + 16f));
            return new Fit(scale, (width - scale * WIDTH) / 2, (height - scale * HEIGHT) / 2);
        }

        Box project(Box b) {
            int x = Math.round(left + b.x * scale), y = Math.round(top + b.y * scale);
            return new Box(x, y, Math.round(left + (b.x + b.w) * scale) - x,
                    Math.round(top + (b.y + b.h) * scale) - y);
        }
    }

    interface Canvas {
        void rect(int x, int y, int w, int h, int color);
        void image(int x, int y, int w, int h, int u, int v, int sw, int sh);
        void text(String label, int x, int cy, int maxWidth, float scale, int color, boolean center);
    }

    private static void cut(Canvas g, int x, int y, int w, int h, int color) {
        g.rect(x + 3, y, w - 6, 1, color);
        g.rect(x + 1, y + 1, w - 2, 2, color);
        g.rect(x, y + 3, w, h - 6, color);
        g.rect(x + 1, y + h - 3, w - 2, 2, color);
        g.rect(x + 3, y + h - 1, w - 6, 1, color);
    }

    private static void frame(Canvas g, Box b, int edge, int background, int border) {
        cut(g, b.x, b.y, b.w, b.h, edge);
        cut(g, b.x + border, b.y + border, b.w - 2 * border, b.h - 2 * border, background);
    }

    static boolean selected(int id, QuickSetupState state) {
        return id < 4 ? state.selected == id : id == 4 ? !state.detached : id == 5 && state.detached;
    }

    static void panel(Canvas g, QuickSetupState state) {
        cut(g, 0, 3, WIDTH, HEIGHT, 0x88060c17);
        frame(g, new Box(0,0,WIDTH,HEIGHT), EDGE, PANEL, 2);
        g.image(12, 7, 32, 24, 128, 128, 32, 24);
        g.text(tr("ysmvr.quick.ysmvr_quick_setup"), 50, 19, 213, 1.76f, WHITE, false);
        boolean ready = state.recommendation >= 0;
        String status = ready ? tr(STATUS[state.recommendation])
                : state.recommendation == QuickSetupState.NO_VR ? tr("ysmvr.quick.vr_off_choose_manually") : tr("ysmvr.quick.waiting_for_hmd_and_hands");
        g.image(333, 14, 10, 10, ready ? 240 : 224, 128, 12, 12);
        g.text(status, 349, 19, 145, 1.18f, ready ? WHITE : DIM, false);
        for (int y : new int[]{37, 222, 308}) g.rect(13, y, 482, 1, 0xff526985);
        g.text(tr("ysmvr.quick.tracking_mode"), 14, 50, 106, 1.36f, WHITE, false);
        g.image(310, 45, 10, 10, 224, 128, 12, 12);
        g.text(tr("ysmvr.quick.hmd_hands"), 324, 50, 76, 1.12f, WHITE, false);
        g.image(411, 45, 10, 10, 240, 128, 12, 12);
        g.text(tr("ysmvr.quick.trackers"), 425, 50, 70, 1.12f, WHITE, false);
        g.text(tr("ysmvr.quick.first_person_arms"), 14, 235, 154, 1.36f, WHITE, false);
        g.text(tr("ysmvr.quick.third_person_shows_full_body"), 352, 235, 144, 1.12f, DIM, false);
        if (state.originalMode >= 4) {
            String notice = state.selected == state.originalMode ? tr("ysmvr.quick.keep_mode") + state.originalMode
                    : tr("ysmvr.quick.mode") + state.originalMode + tr("ysmvr.quick.suffix") + state.selected;
            g.text(notice, 186, 330, 132, 1.04f, state.selected == state.originalMode ? DIM : 0xffffcf68, true);
        }
    }

    static void button(Canvas g, QuickSetupState state, int id, boolean hover, boolean armsAvailable) {
        Box b = BUTTONS[id];
        int x = b.x, y = b.y;
        boolean on = selected(id, state);
        if (id < SETTINGS) {
            frame(g, b, hover ? WHITE : on ? MINT : EDGE,
                    on ? 0xff123d43 : hover ? 0xff293b56 : TILE, on || hover ? 2 : 1);
            g.image(x + 6, y + 6, 13, 13, on ? 208 : 192, 128, 14, 14);
            if (id < 4) {
                boolean recommend = id == state.recommendation;
                g.text(tr(LABELS[id]), x + 22, y + 13, recommend ? 60 : 89, 1.16f, WHITE, false);
                if (recommend) {
                    cut(g, x + 85, y + 6, 26, 14, MINT);
                    g.text(tr("ysmvr.quick.best"), x + 98, y + 13, 22, 1f, INK, true);
                }
                g.image(x + 10, y + 23, 96, 103, id * 128, 0, 112, 120);
                g.text(tr(NOTES[id]), x + 58, y + 137, 108, 1.12f, WHITE, true);
            } else {
                g.image(x + 21, y + 6, 64, 42, id == 4 ? 0 : 64, 128, 64, 42);
                g.text(tr(LABELS[id]), x + 88, y + 18, 143, 1.32f, WHITE, false);
                String note = id == 4 ? tr("ysmvr.quick.show_torso_and_full_arms")
                        : armsAvailable ? tr("ysmvr.quick.hands_and_forearms_follow_grips") : tr("ysmvr.quick.full_body_if_unsupported");
                g.text(note, x + 88, y + 37, 143, 1.02f, DIM, false);
            }
        } else {
            boolean primary = id == APPLY;
            frame(g, b, hover ? WHITE : primary ? MINT : 0xff8195b4,
                    primary ? (hover ? 0xff94ffdf : MINT) : hover ? 0xff3c4e67 : 0xff293850, hover ? 2 : 1);
            if (id == SETTINGS) g.image(x + 10, y + 6, 17, 17, 160, 128, 24, 24);
            g.text(tr(LABELS[id]), x + b.w / 2 + (id == SETTINGS ? 10 : 0), y + 15, b.w - 18,
                    1.3f, primary ? INK : WHITE, true);
        }
    }
}
