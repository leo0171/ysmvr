package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.List;

/** Metres in a right-handed room. At rest the subject faces +Z, with their right at -X. */
public final class Motion {
    private Motion() {}

    public enum Joint {
        HEAD("ysmvr.joint.hmd"), LEFT_HAND("ysmvr.joint.l_hand"), RIGHT_HAND("ysmvr.joint.r_hand"), WAIST("ysmvr.joint.waist"),
        LEFT_FOOT("ysmvr.joint.l_foot"), RIGHT_FOOT("ysmvr.joint.r_foot"), LEFT_KNEE("ysmvr.joint.l_knee"), RIGHT_KNEE("ysmvr.joint.r_knee"),
        LEFT_ELBOW("ysmvr.joint.l_elbow"), RIGHT_ELBOW("ysmvr.joint.r_elbow");

        private final String label;
        public String label() {return tr(label);}
        Joint(String label) { this.label = label; }
        public int bit() { return 1 << ordinal(); }
    }
    static final Joint[] JOINTS = Joint.values();
    static final int ALL = (1 << JOINTS.length) - 1;
    public static final int FPS = 50, LIMIT = 300 * FPS;

    public record V(double x, double y, double z) {
        public static final V ZERO = new V(0, 0, 0);
        static final V X = new V(1, 0, 0), Y = new V(0, 1, 0), Z = new V(0, 0, 1);
        public V add(V b) { return new V(x+b.x, y+b.y, z+b.z); }
        V sub(V b) { return new V(x-b.x, y-b.y, z-b.z); }
        V mul(double k) { return new V(x*k, y*k, z*k); }
        double dot(V b) { return x*b.x + y*b.y + z*b.z; }
        V cross(V b) { return new V(y*b.z-z*b.y, z*b.x-x*b.z, x*b.y-y*b.x); }
        double length() { return Math.sqrt(dot(this)); }
        V unit() { double n = length(); return n < 1e-8 ? ZERO : mul(1/n); }
        double at(int n) { return n == 0 ? x : n == 1 ? y : z; }
        V with(int n, double v) { return new V(n == 0 ? v : x, n == 1 ? v : y, n == 2 ? v : z); }

        // Intrinsic yaw (-Y), pitch (+X), roll (+Z). Angles use degrees in the editor and on disk.
        V rotate(V angles) {
            double a = Math.toRadians(angles.z), b = Math.toRadians(angles.x), c = Math.toRadians(-angles.y);
            double u = x*Math.cos(a) - y*Math.sin(a), v = x*Math.sin(a) + y*Math.cos(a);
            double h = v*Math.cos(b) - z*Math.sin(b), d = v*Math.sin(b) + z*Math.cos(b);
            return new V(u*Math.cos(c) + d*Math.sin(c), h, -u*Math.sin(c) + d*Math.cos(c));
        }
    }

    public record Point(V pos, V rotation) {}
    public record Frame(int mask, List<Point> points) {
        public Frame {
            points = List.copyOf(points);
            if (points.size() != JOINTS.length || (mask & ~ALL) != 0) throw new IllegalArgumentException("invalid frame");
        }
        public Point point(Joint joint) { return points.get(joint.ordinal()); }
        public boolean has(Joint joint) { return (mask & joint.bit()) != 0; }
    }
    public record Clip(String name, boolean leftHanded, List<Frame> frames) {
        public Clip {
            frames = List.copyOf(frames);
            if (frames.isEmpty() || frames.size() > LIMIT) throw new IllegalArgumentException("invalid duration");
        }
        int size() { return frames.size(); }
    }
}
