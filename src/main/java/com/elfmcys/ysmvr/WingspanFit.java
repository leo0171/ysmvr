package com.elfmcys.ysmvr;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** One T-pose capture. All controller distances are measured in unscaled room metres. */
final class WingspanFit {
    private String modelKey;
    private int samples;
    private final int required;
    private final UpperArmAxis leftArm = new UpperArmAxis(), rightArm = new UpperArmAxis();
    private final UpperArmAxis leftSole = new UpperArmAxis(), rightSole = new UpperArmAxis();
    private double modelTotal, roomTotal;
    private double minRatio = Double.POSITIVE_INFINITY, maxRatio;

    WingspanFit(int frames) {
        required = (3 * frames + 3) / 4;
    }

    static double roomSpan(Vec3 head, Vec3 facing, Vec3 waist, Vec3 a, Vec3 b) {
        if (head == null || facing == null || waist == null || a == null || b == null) return Double.NaN;
        if (!Double.isFinite(head.lengthSqr() + facing.lengthSqr() + waist.lengthSqr())) return Double.NaN;
        Vec3 torso = head.subtract(waist);
        if (torso.y < 0.23 || torso.y < 0.85 * torso.length()) return Double.NaN;
        Vec3 across = new Vec3(facing.z, 0, -facing.x).normalize();
        Vec3 line = a.subtract(b);
        double span = line.length();
        if (!Double.isFinite(span) || span < 0.45 || Math.abs(line.dot(across)) < 0.93 * span) return Double.NaN;
        Vec3 inPlaneNormal = new Vec3(-across.z, 0, across.x);
        Vec3 deltaA = a.subtract(head), deltaB = b.subtract(head);
        if (Math.max(Math.abs(deltaA.dot(inPlaneNormal)), Math.abs(deltaB.dot(inPlaneNormal))) > 0.20 * span) {
            return Double.NaN;
        }
        double sideA = deltaA.dot(across), sideB = deltaB.dot(across);
        if (sideA * sideB >= 0 || Math.abs(sideA + sideB) > 0.18 * span) return Double.NaN;
        double drop = head.y - (a.y + b.y) * 0.5;
        if (drop < -0.08 || drop > 0.65 * torso.y || Math.abs(a.y - b.y) > 0.12 * span) return Double.NaN;
        return span;
    }

    void add(String key, double modelSpan, double roomSpan) {
        add(key, modelSpan, roomSpan, null, null);
    }

    void add(String key, double modelSpan, double roomSpan, Vector3f leftAxis, Vector3f rightAxis) {
        add(key, modelSpan, roomSpan, leftAxis, rightAxis, null, null);
    }

    void add(String key, double modelSpan, double roomSpan, Vector3f leftAxis, Vector3f rightAxis,
             Vector3f leftUp, Vector3f rightUp) {
        double ratio = modelSpan / roomSpan;
        if (!Double.isFinite(ratio) || roomSpan <= 0 || ratio < VrBodyConfig.PLAYER_SIZE_MIN
                || ratio > VrBodyConfig.PLAYER_SIZE_MAX || key == null) return;
        if (modelKey == null) modelKey = key;
        if (!modelKey.equals(key)) {
            modelKey = ""; // Discard a capture spanning two models.
            return;
        }
        minRatio = Math.min(minRatio, ratio);
        maxRatio = Math.max(maxRatio, ratio);
        modelTotal += modelSpan;
        roomTotal += roomSpan;
        leftArm.add(leftAxis);
        rightArm.add(rightAxis);
        leftSole.add(leftUp);
        rightSole.add(rightUp);
        samples++;
    }

    Vector3f armAxis(boolean left) { return (left ? leftArm : rightArm).fitted(required); }
    Vector3f soleAxis(boolean left) { return (left ? leftSole : rightSole).fitted(required); }

    float playerSize(String key) {
        if (samples < required || key == null || !key.equals(modelKey) || maxRatio > minRatio * 1.04) return Float.NaN;
        return (float) (modelTotal / roomTotal);
    }

    double modelSpan() { return modelTotal / samples; }
    double roomSpan() { return roomTotal / samples; }
}
