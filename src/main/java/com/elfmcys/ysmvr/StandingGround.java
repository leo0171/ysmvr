package com.elfmcys.ysmvr;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Flat-ground support. All corrections use world metres and leave bone lengths intact. */
final class StandingGround {
    private static final float MAX_SINGLE_FOOT_SHIFT = .07f;
    private static LocalPlayer owner;
    private static String model;
    private static boolean active;
    private static final Matrix4f modelToEntity = new Matrix4f();
    private static long captured;
    private static float shift;
    private static float eyeLowering;
    private static double squatDrift;
    private static float leftSupport, rightSupport;
    static final FootPlant leftPlant = new FootPlant(), rightPlant = new FootPlant();
    private static double stanceDescent;

    private static float roomYaw, roomScale;

    /** Both horizontal positions use the tracking origin, independent of the avatar leaning or moving by joystick. */
    static final class FootPlant {
        private static final double JITTER_RADIUS = .03;
        private Vec3 tracker;
        private Vec3 horizontalTracker;
        private double ankleOffsetX, ankleOffsetZ;
        private float neutralHip;
        private boolean returningFromSquat;

        void clear() {
            tracker = null;
            horizontalTracker = null;
            returningFromSquat = false;
        }

        float stepLimit(double foot, double other, double waistDrop, float scale) {
            // In the recorded rise the waist reached standing before the two virtual feet
            // settled. Keep each shoe supported until it lands or leaves contact altogether.
            if (foot <= .010 * scale || !Double.isFinite(foot) || !Double.isFinite(other))
                returningFromSquat = false;
            else if (other > .010 * scale && waistDrop > .025 * scale)
                returningFromSquat = true;
            return returningFromSquat ? 1 : liftLimit(foot, other, waistDrop, scale);
        }

        float stability(Vec3 foot, float scale) {
            if (tracker == null || foot == null || !(scale > 0)) return 0;
            double distance = Math.hypot(foot.x - tracker.x, foot.z - tracker.z) / scale;
            return smooth((.095 - distance) / (.095 - JITTER_RADIUS));
        }

        void observe(Vec3 foot, Vector3f ankle, double waistDrop, float scale, float hipY, float soleY) {
            if (foot == null || !Double.isFinite(foot.x) || !Double.isFinite(foot.y) || !Double.isFinite(foot.z)
                    || !ankle.isFinite() || !Float.isFinite(scale) || scale <= 0) {
                clear();
                return;
            }
            if (stability(foot, scale) == 0) tracker = null;
            if (tracker == null && Math.abs(foot.y) < .025 * scale) {
                tracker = foot;
                neutralHip = Math.abs(waistDrop) < .035 * scale && Math.abs(soleY) < .05
                        ? hipY - soleY + (float)waistDrop : Float.NaN;
                if (horizontalTracker == null) {
                    horizontalTracker = foot;
                    ankleOffsetX = ankle.x - foot.x;
                    ankleOffsetZ = ankle.z - foot.z;
                }
            }
            if (horizontalTracker == null) return;
            // A low sliding foot can change the stance reference while still touching the floor.
            // Keep its landing offset and advance the ankle only by measured horizontal travel beyond the jitter radius.
            double dx = foot.x - horizontalTracker.x, dz = foot.z - horizontalTracker.z;
            double distance = Math.hypot(dx, dz);
            double radius = JITTER_RADIUS * scale;
            if (distance > radius) {
                double advance = 1 - radius / distance;
                horizontalTracker = horizontalTracker.add(dx * advance, 0, dz * advance);
            }
        }

        float referenceHip() { return tracker == null ? Float.NaN : neutralHip; }

        Vector3f horizontalOffset(Vector3f ankle, float weight) {
            return weight > 0 && horizontalTracker != null
                    ? new Vector3f((float)(horizontalTracker.x + ankleOffsetX - ankle.x), 0,
                            (float)(horizontalTracker.z + ankleOffsetZ - ankle.z)).mul(weight) : new Vector3f();
        }
    }

    private static float smooth(double value) {
        float t = (float)Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private static void clearPlants() {
        leftPlant.clear();
        rightPlant.clear();
        stanceDescent = 0;
    }

    static void resetFrame() {
        if (!active) clearPlants();
        active = false;
        leftSupport = rightSupport = 0;
        shift = 0;
        eyeLowering = 0;
        squatDrift = 0;
    }

    static void release() {
        resetFrame();
        clearPlants();
        owner = null;
        model = null;
        captured = 0;
    }

    static Matrix4f begin(LocalPlayer player, String key, float yaw, float scale) {
        if (player != owner || !key.equals(model) || Math.abs(yaw - roomYaw) > .0001f
                || Math.abs(scale - roomScale) > .0001f) captured = 0;
        roomYaw = yaw;
        roomScale = scale;
        if (captured == 0 || System.nanoTime() - captured >= 100_000_000L) {
            clearPlants();
            captured = 0;
        }
        owner = player;
        model = key;
        active = true;
        return captured != 0 ? modelToEntity : null;
    }

    static boolean tracks(Object player) { return active && owner == player; }

    static float shift() { return shift; }
    static float eyeLowering() { return eyeLowering; }

    // At the bottom of the recorded squat both virtual foot points rose, by about 14 and 9 cm.
    // Limit the allowance by both feet's common motion and the pelvis descent since calibration.
    static double squatDriftAllowance(double left, double right, double waistDrop, float scale) {
        if (!Double.isFinite(left) || !Double.isFinite(right) || !Double.isFinite(waistDrop)
                || !Float.isFinite(scale) || scale <= 0) return 0;
        double common = Math.max(0, Math.min(left, right));
        double descent = Math.max(0, waistDrop - .04 * scale);
        return Math.min(.17 * scale, Math.min(.35 * descent, 1.7 * common));
    }

    static void setSquatDrift(double allowance) { squatDrift = allowance; }

    static void updateSquatDrift(Vec3 left, Vec3 right, double waistDrop, float scale) {
        if (left == null || right == null || !Double.isFinite(left.y) || !Double.isFinite(right.y)
                || !Float.isFinite(scale) || scale <= 0) {
            squatDrift = 0;
            stanceDescent = 0;
            return;
        }
        double common = Math.max(0, Math.min(left.y, right.y));
        float still = Math.min(leftPlant.stability(left, scale), rightPlant.stability(right, scale));
        if (still <= 0 || common < .003 * scale || !Double.isFinite(waistDrop)) stanceDescent = 0;
        else stanceDescent = Math.max(stanceDescent, waistDrop);
        // During a slow squat the virtual ankles can rise before the waist drops very far.
        // A previously planted pair remaining at the same X/Z supplies independent evidence.
        double stationaryDrift = still * smooth(stanceDescent / (.02 * scale))
                * Math.min(.17 * scale, 2.75 * common);
        squatDrift = Math.max(squatDriftAllowance(left.y, right.y, waistDrop, scale), stationaryDrift);
    }

    static double contactHeight(double measured) {
        return measured - Math.min(squatDrift, Math.max(0, measured));
    }

    static float soleLevelWeight(double measured, float scale) {
        if (squatDrift <= 0 || !Double.isFinite(measured)) return 0;
        float t = (float) Math.max(0, Math.min(1, (squatDrift / scale - .015) / .035));
        return t * t * (3 - 2 * t) * floorProximity(contactHeight(measured), .025);
    }

    static void levelSole(Vector3f up, float weight) {
        if (weight <= 0) return;
        if (weight >= 1) {
            up.set(0, 1, 0);
            return;
        }
        var toFloor = new Quaternionf().rotationTo(up.x, up.y, up.z, 0, 1, 0);
        new Quaternionf().slerp(toFloor, weight).transform(up);
    }

    static void draw(LocalPlayer player, PoseStack stack, Matrix4f relative, Vec3 camera, float partialTick) {
        if (!tracks(player)) return;
        Vec3 origin = camera.subtract(player.getPosition(partialTick));
        modelToEntity.translation((float) origin.x, (float) origin.y, (float) origin.z).mul(relative);
        if (!modelToEntity.isFinite() || Math.abs(modelToEntity.determinant3x3()) < 1e-8f) {
            captured = 0;
            return;
        }
        captured = System.nanoTime(); // Store the incoming, uncorrected transform so no offset accumulates.
        if (shift == 0) return;
        Vector3f delta = localVertical(relative, shift);
        stack.translate(delta.x, delta.y, delta.z);
        relative.translate(delta);
    }

    static Vector3f localVertical(Matrix4f toWorld, float height) {
        return new Matrix4f(toWorld).invertAffine().transformDirection(0, height, 0, new Vector3f());
    }

    // A planted virtual foot reached 4.23 cm in a squat, versus under 2.5 cm standing.
    private static float floorProximity(double footAboveFloor, double fullyPlanted) {
        if (!Double.isFinite(footAboveFloor)) return 0;
        float t = (float) Math.max(0, Math.min(1, (.065 - Math.abs(footAboveFloor)) / (.065 - fullyPlanted)));
        return t * t * (3 - 2 * t);
    }

    static float sharedSoleLift(float leftSole, float rightSole, double leftTracker, double rightTracker) {
        float common = Math.min(leftSole, rightSole);
        if (!Float.isFinite(common) || common <= 0) return 0;
        // Only a lift common to both model soles can extend the ordinary correction range.
        float contact = Math.min(floorProximity(leftTracker, .045), floorProximity(rightTracker, .045));
        return common * contact;
    }

    static float supportWeight(double footAboveFloor, float sharedLift) {
        float squat = Math.max(0f, Math.min(1f, (sharedLift - MAX_SINGLE_FOOT_SHIFT) / MAX_SINGLE_FOOT_SHIFT));
        return floorProximity(footAboveFloor, .025 + .020 * squat);
    }

    // Only shorten the release for a unilateral lift. Compare raw room heights: subtracting
    // squat drift first would mistake a pair of rising virtual ankles for a step.
    static float liftLimit(double foot, double other, double waistDrop, float scale) {
        if (!Double.isFinite(foot) || !Double.isFinite(other) || !Double.isFinite(waistDrop)
                || !Float.isFinite(scale) || scale <= 0) return 1;
        double base = Math.max(0, other) / scale;
        float standing = smooth((.025 - waistDrop / scale) / .020);
        // A planted SteamVR point may sit slightly below the floor (observed -6.46 mm).
        // Only positive motion is evidence that the other foot is also rising.
        float oppositeDown = smooth((.007 - base) / .004) * floorProximity(other / scale, .025);
        return 1 - standing * oppositeDown * smooth((foot / scale - base - .010) / .045);
    }

    static float support(boolean left) { return left ? leftSupport : rightSupport; }

    static float supportShift(float leftSole, float rightSole, float shared, float lw, float rw) {
        leftSupport = lw;
        rightSupport = rw;
        float l = correction(leftSole, 1, shared), r = correction(rightSole, 1, shared);
        // As one shoe leaves, transition continuously from the lower correction to the
        // remaining shoe's correction, including when the remaining shift is positive.
        float both = Math.min(lw, rw);
        shift = both * Math.min(l, r) + (lw - both) * l + (rw - both) * r;
        return shift;
    }

    static float correction(float soleHeight, float weight, float sharedLift) {
        if (!Float.isFinite(soleHeight)) return 0;
        return -weight * Math.max(-MAX_SINGLE_FOOT_SHIFT, Math.min(MAX_SINGLE_FOOT_SHIFT + sharedLift, soleHeight));
    }

    static float ankleAdjustment(float sole, float contact, float sharedLift, float waistFollow, float planted, float shift) {
        float goal = correction(sole, contact, sharedLift);
        goal += waistFollow * (-contact * sole - goal);
        // The horizontal plant already contains the contact weight. Never pin a partially
        // released shoe a second time when the tracker stays directly above its landing.
        goal += planted * (-contact * sole - goal);
        return goal - contact * shift;
    }

    static float setShift(float left, float right) {
        // Lower the pelvis enough for the higher supported shoe; flex the other knee by the difference.
        shift = Float.isNaN(left) ? (Float.isNaN(right) ? 0 : right)
                : Float.isNaN(right) ? left : Math.min(left, right);
        return shift;
    }

    static float waistWeight(float sharedLift, float support) {
        // Blend out the small shoe alignment that works at upright stance.
        float t = Math.max(0, Math.min(1, (sharedLift - .025f) / (MAX_SINGLE_FOOT_SHIFT - .025f)));
        return support * t * t * (3 - 2 * t);
    }

    static float followWaist(float weight, float left, float right) {
        shift += weight * (Math.min(left, right) - shift);
        return shift;
    }

    static float waistShift(float neutralHipAboveSole, float rawHipAboveGround, double waistDrop, float reachLimit) {
        return Math.min(neutralHipAboveSole - rawHipAboveGround - (float) waistDrop - eyeLowering, reachLimit);
    }

    /** Highest pelvis shift that still lets this fixed-length leg reach the floor at the present ankle X/Z. */
    static float reachableShift(Vector3f hip, Vector3f knee, Vector3f ankle, Vector3f localDown, float soleHeight) {
        return reachableShift(hip, knee, ankle, ankle, localDown, soleHeight);
    }

    static float reachableShift(Vector3f hip, Vector3f knee, Vector3f ankle, Vector3f target, Vector3f localDown, float soleHeight) {
        var span = new Vector3f(target).sub(hip);
        float length = hip.distance(knee) + knee.distance(ankle);
        float a = localDown.lengthSquared(), b = span.dot(localDown);
        if (!(a > 1e-8f) || !(length > 1e-4f)) return Float.NaN;
        float discriminant = b * b + a * (length * length - span.lengthSquared());
        if (discriminant < -1e-6f) return Float.NaN;
        float extension = ((float) Math.sqrt(Math.max(0, discriminant)) - b) / a;
        return extension - soleHeight;
    }

    static float lowerForEyes(double eyeHeight, double headsetHeight, int limitCm, float support,
                              double trackedWaistDrop, float worldScale) {
        if (!Double.isFinite(eyeHeight) || !Double.isFinite(headsetHeight) || Math.min(eyeHeight, headsetHeight) <= 0) return shift;
        double gap = Math.max(0, eyeHeight + shift - headsetHeight);
        double limit = limitCm < 0 ? Math.min(.04, .025 * eyeHeight) : Math.min(6, limitCm) / 100.0;
        double lowering = Math.min(limit, limitCm < 0 ? gap * .25 : gap);
        if (limitCm < 0) {
            if (!Double.isFinite(trackedWaistDrop) || !Float.isFinite(worldScale) || worldScale <= 0) return shift;
            // Preserve the calibrated upright pose. A real pelvis drop opens a limited allowance
            // beyond the ordinary contact correction; ignore the first 4 room centimetres of sway.
            lowering = Math.min(lowering, .20 * Math.max(0, trackedWaistDrop - .04 * worldScale));
        }
        eyeLowering = (float) (lowering * Math.max(0, Math.min(1, support)));
        shift -= eyeLowering;
        return shift;
    }

    static boolean hasFlatGround(LocalPlayer player, Vec3 plane) {
        var hit = player.level().clip(new ClipContext(plane.add(0,.035,0), plane.add(0,-.035,0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getDirection() == net.minecraft.core.Direction.UP
                && Math.abs(hit.getLocation().y - plane.y) < .003;
    }
}
