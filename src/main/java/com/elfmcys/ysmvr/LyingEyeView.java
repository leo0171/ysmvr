package com.elfmcys.ysmvr;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.vivecraft.client_vr.VRData;

/** Read-only sample of the native stereo pose and the corresponding solved model point. */
final class LyingEyeView {
    private record Sample(String eyeBone, Vec3 entity, Vec3 nativeEye, float depth) {}
    private static volatile Sample sample;

    static void clear() { sample = null; }
    static boolean active() { return sample != null; }

    static Vec3 nativeCenter(Object renderData) {
        if (!(renderData instanceof VRData frame) || frame.eye0 == null || frame.eye1 == null) return null;
        Vec3 left = frame.eye0.getPosition(), right = frame.eye1.getPosition();
        if (left == null || right == null) return null;
        var center = left.add(right.subtract(left).scale(0.5));
        return Double.isFinite(center.lengthSqr()) ? center : null;
    }

    static void record(String eyeBone, Vec3 entity, Vec3 nativeEye, float depth) {
        sample = new Sample(eyeBone, entity, nativeEye, depth);
    }

    static void logVerification(LocalPlayer player, Bridge bridge, VrBodyFrame.Snapshot frame, float sxz, float sy) {
        var view = sample;
        if (view == null) {
            YsmVrMod.LOGGER.info("[ysmvr][verify] lyingEyes active=false enabled={}", VrViewConfig.lyingEyesEnabled);
            return;
        }
        float[] pos = view.eyeBone == null ? null : bridge.getEyeViewPosition(player, view.eyeBone, view.depth);
        if (pos == null) {
            YsmVrMod.LOGGER.info("[ysmvr][verify] lyingEyes nativeView=true anchor=headPivot nativeTarget={}", view.nativeEye);
            return;
        }
        Vec3 modelEye = view.entity.add(new Vec3(frame.toEntity(VrBodyFrame.scaledPivot(pos, sxz, sy))));
        YsmVrMod.LOGGER.info("[ysmvr][verify] lyingEyes nativeView=true depth={} modelEye={} nativeTarget={} eyeErrorM={}",
                view.depth, modelEye, view.nativeEye, modelEye.distanceTo(view.nativeEye));
    }
}
