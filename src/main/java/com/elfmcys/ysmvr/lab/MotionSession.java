package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static com.elfmcys.ysmvr.lab.Motion.*;

/** Editor state belongs to the open window. Nothing in here mutates game configuration. */
final class MotionSession {
    static final double[] SPEEDS = {.25, .5, 1, 1.5, 2};
    static final String[] FAULTS = {"ysmvr.main.none", "ysmvr.lab.jitter", "ysmvr.lab.drift", "ysmvr.lab.dropouts"};
    static final int[] PROFILES = {3, 6, 8, 10};
    private final V[] offsets = new V[JOINTS.length], turns = new V[JOINTS.length];
    private final int[] faults = new int[JOINTS.length];
    private int mask;
    int profile, selected = Joint.RIGHT_FOOT.ordinal(), speed = 2, index;
    boolean playing = true, loop = true, leftHanded;
    Clip clip;
    MotionLibrary preset;
    private double remainder;
    private List<Frame> recorded;
    private long recordStart;
    private boolean recordedLeft;

    MotionSession() { preset(MotionLibrary.STEPS); }
    void preset(MotionLibrary motion) {
        load(motion.build());
        preset = motion;
    }
    void load(Clip value) {
        clip = value;
        preset = null;
        index = 0;
        remainder = 0;
        playing = true;
        leftHanded = recorded == null ? value.leftHanded() : recordedLeft;
        resetEdits();
    }
    void resetEdits() {
        mask = ALL;
        profile = PROFILES.length - 1;
        Arrays.fill(offsets, V.ZERO);
        Arrays.fill(turns, V.ZERO);
        Arrays.fill(faults, 0);
    }
    void resetPoint() {
        mask |= 1 << selected;
        offsets[selected] = turns[selected] = V.ZERO;
        faults[selected] = 0;
    }
    void cycleProfile() {
        profile = (profile+1) % PROFILES.length;
        mask = (1 << PROFILES[profile]) - 1;
    }
    int pointCount() { return Integer.bitCount(mask); }
    int enabledMask() { return mask; }
    void toggle(int i) { mask ^= 1 << i; }
    boolean enabled(int i) { return (mask & (1<<i)) != 0; }
    void fault() { faults[selected] = (faults[selected]+1)%FAULTS.length; }
    int faultIndex() { return faults[selected]; }
    V offset() { return offsets[selected]; }
    V turns() { return turns[selected]; }
    void edit(int channel, double delta) {
        if (channel < 3) offsets[selected] = offset().with(channel, clamp(delta,-1,1));
        else turns[selected] = turns().with(channel-3,clamp(delta,-180,180));
    }
    static double clamp(double v, double min, double max) { return Math.min(max,Math.max(min,v)); }
    void seek(int frame) {
        playing = false;
        remainder = 0;
        index = Math.max(0, Math.min(clip.size()-1,frame));
    }
    void playPause() {
        if (!playing && index == clip.size()-1) seek(0);
        playing = !playing;
    }
    void advance(double seconds) {
        if (!playing || seconds <= 0) return;
        remainder += seconds * FPS * SPEEDS[speed];
        int delta = (int)remainder;
        remainder -= delta;
        if (!loop && index+delta >= clip.size()) seek(clip.size()-1);
        else index = (index+delta)%clip.size();
    }

    Frame current() { return frame(index); }
    Frame frame(int i) {
        Frame base = clip.frames().get(i);
        int visible = mask & base.mask();
        var points = new ArrayList<Point>(JOINTS.length);
        for (int j = 0; j < JOINTS.length; j++) {
            Point pt = base.points().get(j);
            V pos = pt.pos().add(offsets[j]);
            double t = i/(double)FPS;
            switch (faults[j]) {
                case 1 -> pos = pos.add(new V(Math.sin(87*t+j), Math.cos(64*t), Math.sin(51*t-j)).mul(.016));
                case 2 -> pos = pos.add(new V(.09,.045,0).mul(i/(double)Math.max(1,clip.size()-1)));
                case 3 -> { if (i % FPS >= 30) visible &= ~(1<<j); }
            }
            points.add(new Point(pos, pt.rotation().add(turns[j])));
        }
        return new Frame(visible, points);
    }

    Clip exportClip() {
        var frames = new ArrayList<Frame>(clip.size());
        for (int i=0;i<clip.size();i++) frames.add(frame(i));
        return new Clip(clip.name(),leftHanded,frames);
    }
    boolean recording() { return recorded != null; }
    int count() { return recording() ? recorded.size() : 0; }
    void start(long nanos) {
        if (recording()) return;
        recordedLeft = leftHanded;
        recorded = new ArrayList<>();
        recorded.add(current());
        recordStart = nanos;
    }

    // Sample at 50 Hz independently of UI refresh. If a render stalls retain the last observed pose.
    boolean capture(long now) {
        if (!recording()) return false;
        int wanted = (int)Math.min(LIMIT, 1 + Math.max(0, now-recordStart)/(1_000_000_000L/FPS));
        if (wanted > count()) {
            while (count()+1 < wanted) recorded.add(recorded.get(count()-1));
            recorded.add(current());
        }
        return count() == LIMIT;
    }
    Clip stop(long nanos) {
        capture(nanos);
        var result = new Clip(tr("ysmvr.lab.manual_recording"),recordedLeft,recorded);
        recorded = null;
        return result;
    }
}
