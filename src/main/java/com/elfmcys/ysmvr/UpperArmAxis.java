package com.elfmcys.ysmvr;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Shoulder-to-elbow direction expressed in the elbow tracker's own axes during a T pose. */
final class UpperArmAxis {
    private final Vector3f sum = new Vector3f();
    private int count;

    static Vector3f sample(Quaternionfc sensor, Vector3f outward) {
        if (!usable(sensor) || !outward.isFinite() || outward.lengthSquared() < 1e-8f) return null;
        return new Quaternionf(sensor).normalize().transformInverse(new Vector3f(outward).normalize());
    }

    void add(Vector3f sample) {
        if (sample == null) return;
        sum.add(sample);
        count++;
    }

    Vector3f fitted(int required) {
        // In a still T pose these unit vectors should agree despite opposite quaternion signs.
        return count >= required && sum.length() >= 0.98f * count ? new Vector3f(sum).normalize() : null;
    }

    static Vector3f worldDirection(Quaternionfc sensor, Vector3fc axis) {
        return axis == null || !usable(sensor) ? null
                : new Quaternionf(sensor).normalize().transform(new Vector3f(axis));
    }

    private static boolean usable(Quaternionfc q) {
        if (q == null) return false;
        float n = q.lengthSquared();
        return Float.isFinite(n) && n > 1e-8f;
    }
}
