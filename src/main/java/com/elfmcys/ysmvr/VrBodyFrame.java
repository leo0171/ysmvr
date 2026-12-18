package com.elfmcys.ysmvr;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Rigid full-body pose, in metres relative to the interpolated entity position.
 * Store bone positions have mirrored X; all vectors in this class use render X.
 * One immutable snapshot is shared by setupRotations and coordinate verification.
 */
public final class VrBodyFrame {
    public static final float MODEL_LIFT = 0.01f; // GeoReplacedEntityRenderer, before model scale
    private static volatile Snapshot current;
    private static volatile int mode = 0;
    private static volatile boolean rollFlip;
    private static volatile boolean yawFlip;
    private static volatile float yOffset;

    private VrBodyFrame() { }

    public static final class Snapshot {
        private final Vector3f translation;
        private final Quaternionf rotation;

        private Snapshot(Vector3fc translation, Quaternionfc rotation) {
            this.translation = new Vector3f(translation);
            this.rotation = new Quaternionf(rotation);
        }

        public Vector3f translation() { return new Vector3f(translation); }
        public Quaternionf rotation() { return new Quaternionf(rotation); }

        /** Actual setupRotations matrix; rendering also updates normals with this rotation. */
        public Matrix4f setupMatrix() {
            return new Matrix4f().translation(translation).rotate(rotation);
        }

        /** Input is a scaled bone pivot in render metres, before YSM's model lift. */
        public Vector3f toEntity(Vector3fc scaledPivot) {
            return setupMatrix().translate(0f, MODEL_LIFT, 0f)
                    .transformPosition(new Vector3f(scaledPivot));
        }

        /** Undo entity-relative translation, rotation, model lift and external YSM scale. */
        Vector3f toModel(Vector3f entityRelative, float scaleXZ, float scaleY) {
            return rotation.transformInverse(new Vector3f(entityRelative).sub(translation))
                    .sub(0f, MODEL_LIFT, 0f).div(scaleXZ, scaleY, scaleXZ);
        }

        Vector3f toModelDirection(Vector3f worldDirection, float scaleXZ, float scaleY) {
            return rotation.transformInverse(new Vector3f(worldDirection)).div(scaleXZ, scaleY, scaleXZ).normalize();
        }
    }

    /** Inverse of render yaw, with no store-X reflection. */
    public static Vector3f worldToRender(Vector3fc direction, float bodyYaw) {
        return new Quaternionf().rotationY(bodyYaw - (float) Math.PI)
                .transform(new Vector3f(direction));
    }

    public static Vector3f scaledPivot(float[] storePosition, float scaleXZ, float scaleY) {
        return new Vector3f(-storePosition[0] * scaleXZ / 16f,
                storePosition[1] * scaleY / 16f, storePosition[2] * scaleXZ / 16f);
    }

    /** Match a flat mesh sole to the measured normal, retaining the shin's heading about that normal. */
    static Vector3f standingAnkle(Quaternionfc parent, float[] rest, Quaternionfc renderRotation,
                                  float sxz, float sy, Vector3f worldUp) {
        if (worldUp == null || !worldUp.isFinite() || !(sxz > 0) || !(sy > 0)) return null;
        // A world-space normal pulls back through the transpose of the model's linear transform.
        var target = new Quaternionf(renderRotation).transformInverse(new Vector3f(worldUp)).mul(sxz, sy, sxz);
        new Quaternionf(parent).normalize().transformInverse(target);
        if (!target.isFinite() || target.lengthSquared() < 1e-8f) return null;
        var neutral = new Quaternionf().rotationZYX(rest[2], rest[1], rest[0]);
        var up = neutral.transform(new Vector3f(0, 1, 0));
        return localAngles(new Quaternionf().rotationTo(up, target.normalize()).mul(neutral).normalize());
    }

    /** Lifting one ankle should not move the head-to-pelvis axis of a stationary torso. */
    static Vector3f lyingTorsoUp(Vector3f headFromWaist, Vector3f headFromFeet, float bodyYaw) {
        var axis = headFromWaist;
        if (axis == null || !axis.isFinite() || axis.lengthSquared() < 0.0025f) axis = headFromFeet;
        if (axis == null || !axis.isFinite() || axis.lengthSquared() < 0.0025f) return null;
        return worldToRender(axis, bodyYaw).normalize();
    }

    /** Orient model +Y toward the head and -Z toward the chest front. All inputs are yaw-relative. */
    static Quaternionf lyingOrientation(Vector3fc up, Vector3fc waistForward, Vector3fc rightToLeftFoot) {
        Vector3f front = new Vector3f();
        if (waistForward != null) front.set(waistForward).fma(-waistForward.dot(up), up);
        if ((!front.isFinite() || front.lengthSquared() < 0.01f) && rightToLeftFoot != null) {
            front.set(rightToLeftFoot).cross(up);
        }
        if (!front.isFinite() || front.lengthSquared() < 1e-6f) {
            // Supine default for a horizontal body with no usable transverse reference.
            front.set(0f, 1f, 0f).fma(-up.y(), up);
            if (front.lengthSquared() < 1e-6f) front.set(0f, 0f, -1f).fma(up.z(), up);
        }
        return new Quaternionf().lookAlong(front, up).conjugate();
    }

    /** Invert the renderer's body and parent rotations to obtain the local Head channels. */
    static Vector3f headAngles(Quaternionfc bodyWorld, Quaternionfc parent, Quaternionfc headset,
                               float offsetX, float offsetY, float offsetZ) {
        if (headset == null || headset.lengthSquared() < 1e-8f) return null;
        Quaternionf local = new Quaternionf(bodyWorld);
        if (parent != null) local.mul(parent);
        local.invert().mul(headset).normalize().rotateZYX(offsetZ, offsetY, offsetX);
        return localAngles(local);
    }

    static Vector3f localAngles(Quaternionfc rotation) {
        Matrix3f m = new Matrix3f().set(rotation);
        // At a 90-degree local yaw, X and Z are coupled. Choose X=0 and keep their net rotation.
        Vector3f angles = Math.hypot(m.m00(), m.m01()) < 1e-5
                ? new Vector3f(0f, Math.copySign((float) Math.PI / 2f, -m.m02()),
                        (float) Math.atan2(-m.m10(), m.m11()))
                : m.getEulerAnglesZYX(new Vector3f());
        return angles.isFinite() ? angles : null;
    }

    record PalmAngles(Vector3f forearm, Vector3f wrist) {}

    /** Put axial roll on the visible forearm, preserving the full orientation at the child grip. */
    static PalmAngles splitPalmRotation(Vector3f axis, Vector3f forearmAngles, Vector3f wristAngles, Quaternionfc restWrist) {
        if (!axis.isFinite() || axis.lengthSquared() < 1e-8f) return null;
        var wrist = new Quaternionf().rotationZYX(wristAngles.z, wristAngles.y, wristAngles.x);
        var residual = new Quaternionf(wrist).mul(new Quaternionf(restWrist).invert());
        Vector3f n = new Vector3f(axis).normalize();
        float along = n.x * residual.x() + n.y * residual.y() + n.z * residual.z();
        Quaternionf twist = new Quaternionf(n.x * along, n.y * along, n.z * along, residual.w());
        // A 180-degree bend perpendicular to the forearm has no defined axial roll.
        if (twist.lengthSquared() < 1e-8f) return null;
        twist.normalize();
        var forearm = localAngles(new Quaternionf().rotationZYX(forearmAngles.z, forearmAngles.y, forearmAngles.x).mul(twist));
        var remaining = localAngles(twist.invert().mul(wrist));
        return forearm == null || remaining == null ? null : new PalmAngles(forearm, remaining);
    }

    /** Translation in locator space placing the centre of a vanilla sword handle at the grip. */
    public static Vector3f swordGripOffset(Matrix4fc display) {
        // The centred 16x16 item sprite has its handle at texel (3.5, 3.5) from the bottom left.
        float grip = 3.5f / 16f - 0.5f;
        return new Matrix4f().translation(0f, -1f / 16f, -0.1f).rotateX((float) (-Math.PI / 2))
                .mul(display).transformPosition(new Vector3f(grip, grip, 0f)).negate();
    }

    /** Solve body * parent * wrist * locator * itemLayerTilt = controller. */
    static Vector3f wristAngles(Quaternionfc body, Quaternionfc parent, Quaternionfc controller,
                                Quaternionfc locator) {
        if (controller == null || !Float.isFinite(controller.lengthSquared())
                || controller.lengthSquared() < 1e-8f) return null;
        Quaternionf local = new Quaternionf(body).mul(parent).invert().mul(controller)
                .rotateX((float) (Math.PI / 2)); // CustomPlayerItemInHandLayer applies -90 degrees afterwards.
        if (locator != null) local.mul(new Quaternionf(locator).invert());
        return localAngles(local.normalize());
    }

    /**
     * Resolve every diagnostic pivot mode into the SAME matrix used for drawing.
     * Modes 0 and 1 both anchor the pivot; mode 1 uses the equivalent pivot-centred form.
     * target and orientation are yaw-relative; the resulting snapshot includes that yaw.
     */
    public static Snapshot solve(float bodyYaw, Quaternionfc orientation, Vector3fc scaledPivot,
                                 Vector3fc target, int testMode, float extraY) {
        Quaternionf local = new Quaternionf(orientation).normalize();
        Vector3f pivot = new Vector3f(scaledPivot).add(0f, MODEL_LIFT, 0f);
        Vector3f rotatedPivot = local.transform(new Vector3f(pivot));
        Vector3f translation;
        switch (testMode) {
            case 1 -> translation = new Vector3f(target).sub(pivot).add(pivot).sub(rotatedPivot);
            case 2 -> translation = new Vector3f(target);
            case 3 -> translation = new Vector3f(0f, 0.15f, 0f);
            default -> translation = new Vector3f(target).sub(rotatedPivot);
        }
        translation.y += extraY;
        Quaternionf yaw = new Quaternionf().rotationY((float) Math.PI - bodyYaw);
        yaw.transform(translation);
        Quaternionf rotation = yaw.mul(local).normalize();
        if (!translation.isFinite() || !Float.isFinite(rotation.x) || !Float.isFinite(rotation.y)
                || !Float.isFinite(rotation.z) || !Float.isFinite(rotation.w)) {
            return null;
        }
        return new Snapshot(translation, rotation);
    }

    public static void set(Snapshot snapshot) { current = snapshot; }
    public static Snapshot get() { return current; }
    public static void clear() { current = null; }
    public static int getMode() { return mode; }
    public static void setMode(int value) { mode = Math.max(0, Math.min(3, value)); }
    public static boolean isRollFlip() { return rollFlip; }
    public static void setRollFlip(boolean value) { rollFlip = value; }
    public static boolean isYawFlip() { return yawFlip; }
    public static void setYawFlip(boolean value) { yawFlip = value; }
    public static float getYOffset() { return yOffset; }
    public static void setYOffset(float value) { if (Float.isFinite(value)) yOffset = value; }
}
