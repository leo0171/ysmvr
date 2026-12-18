package com.elfmcys.ysmvr;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Rotations for connected limbs in unscaled, body-local model metres. */
final class LyingLimbIk {
    record Angles(Vector3f upper, Vector3f lower, float trackerWeight, float rotationWeight) {
        boolean trackedPole() { return trackerWeight > 0f; }
    }

    static Angles solveArm(Vector3f shoulder, Vector3f elbow, Vector3f wrist, Vector3f handTarget,
                           Vector3f elbowTarget, Quaternionf parent, Quaternionf upper, Quaternionf forearm) {
        return solveArm(shoulder, elbow, wrist, handTarget, elbowTarget, null, parent, upper, forearm);
    }

    static Angles solveArm(Vector3f shoulder, Vector3f elbow, Vector3f wrist, Vector3f handTarget,
                           Vector3f elbowTarget, Vector3f upperDirection,
                           Quaternionf parent, Quaternionf upper, Quaternionf forearm) {
        var outward = new Vector3f(Math.copySign(1f, shoulder.x), -0.5f, 0.5f);
        return solveEndpoint(shoulder, elbow, wrist, handTarget, elbowTarget, outward, upperDirection, parent, upper, forearm);
    }

    static Angles solveLeg(Vector3f hip, Vector3f knee, Vector3f ankle, Vector3f footTarget,
                           Vector3f kneeTarget, Quaternionf parent, Quaternionf thigh, Quaternionf shin) {
        if (kneeTarget != null) {
            var upperAim = new Vector3f(kneeTarget).sub(hip);
            var lowerAim = new Vector3f(footTarget).sub(kneeTarget);
            if (upperAim.isFinite() && lowerAim.isFinite() && Math.min(upperAim.lengthSquared(), lowerAim.lengthSquared()) > 1e-6f) {
                // Use both measured segment directions even when the avatar has shorter legs.
                return aimSegments(new Vector3f(knee).sub(hip), new Vector3f(ankle).sub(knee),
                        upperAim, lowerAim, parent, thigh, shin, 1f, 0f);
            }
        }
        // Without a usable knee, bend toward the avatar's chest-front axis.
        return solveEndpoint(hip, knee, ankle, footTarget, null, new Vector3f(0f, 0f, -1f), null, parent, thigh, shin);
    }

    static Angles fitStandingLeg(Vector3f hip, Vector3f knee, Vector3f ankle, Vector3f target,
                                 Vector3f footToKnee, boolean outwardNegativeX, Quaternionf parent, Quaternionf thigh, Quaternionf shin) {
        var axis = new Vector3f(target).sub(hip);
        if (axis.lengthSquared() < 1e-10f) axis.set(knee).sub(hip);
        if (!axis.isFinite() || axis.lengthSquared() < 1e-10f) return null;
        axis.normalize();
        // Carry the neutral forward hinge around with the leg, including when the foot is lifted in front.
        var swing = new Quaternionf().rotationTo(0, -1, 0, axis.x, axis.y, axis.z);
        var forward = swing.transform(new Vector3f(0, 0, -1));
        var outward = swing.transform(new Vector3f(outwardNegativeX ? -1 : 1, 0, 0));
        if (footToKnee != null && footToKnee.isFinite() && footToKnee.lengthSquared() > 1e-8f) {
            var direction = new Vector3f(footToKnee).normalize();
            float front = direction.dot(forward);
            if (front > 0) {
                // Near extension the very small transverse component of a virtual shin is dominated by jitter.
                float t = Math.max(0, Math.min(1, (front - .05f) / .20f));
                float angle = (float)Math.atan2(direction.dot(outward), front);
                angle = Math.max((float)Math.toRadians(-8), Math.min((float)Math.toRadians(65), angle));
                angle *= t * t * (3 - 2 * t);
                forward.mul((float)Math.cos(angle)).fma((float)Math.sin(angle), outward);
            }
        }
        return solveEndpoint(hip, knee, ankle, target, null, forward, null, parent, thigh, shin);
    }

    private static Angles solveEndpoint(Vector3f root, Vector3f joint, Vector3f end, Vector3f target, Vector3f jointTarget,
                                        Vector3f fallback, Vector3f upperDirection, Quaternionf parent, Quaternionf upper, Quaternionf lower) {
        Vector3f upperSegment = new Vector3f(joint).sub(root);
        Vector3f lowerSegment = new Vector3f(end).sub(joint);
        float a = upperSegment.length(), b = lowerSegment.length();
        Vector3f axis = new Vector3f(target).sub(root);
        float reach = axis.length();
        if (Math.min(a, b) < 1e-4f || !Float.isFinite(reach)) return null;
        if (reach < 1e-5f) axis.set(upperSegment).normalize();
        else axis.div(reach);
        float d = Math.max(1e-5f, Math.max(Math.abs(a - b), Math.min(a + b, reach)));
        float along = (a * a - b * b + d * d) / (2f * d);
        float height = (float) Math.sqrt(Math.max(0f, a * a - along * along));
        Vector3f pole = jointTarget == null ? new Vector3f() : new Vector3f(jointTarget).sub(root);
        pole.fma(-pole.dot(axis), axis);
        float trackerWeight = 0f;
        if (pole.isFinite() && pole.lengthSquared() >= 1e-6f) {
            // Compare against the closest feasible joint, before blending, in the same model units.
            Vector3f nearest = new Vector3f(root).fma(along, axis).fma(height, pole.normalize());
            float tolerance = Math.max(a, b) * Math.max(1f, reach / (a + b));
            float error = nearest.distance(jointTarget) / tolerance;
            // Trust samples within half a segment. Fade to the anatomical estimate by one segment.
            float t = Math.max(0f, Math.min(1f, 2f * (1f - error)));
            trackerWeight = t * t * (3f - 2f * t);
        }
        if (trackerWeight < 1f) {
            Vector3f estimate = new Vector3f(fallback).fma(-fallback.dot(axis), axis);
            if (estimate.lengthSquared() < 1e-6f) {
                if (Math.abs(axis.y) < 0.9f) estimate.set(0f, 1f, 0f).cross(axis);
                else estimate.set(1f, 0f, 0f).cross(axis);
            }
            estimate.normalize();
            if (trackerWeight > 0f) {
                // Blend on the elbow circle. Opposite directions must not collapse the bend radius.
                turnOnCircle(estimate, pole, axis, trackerWeight);
            }
            pole.set(estimate);
        }
        // A calibrated humerus orientation selects the elbow's bearing even if its virtual
        // tracker position is offset. The hand and both link lengths still define the elbow circle.
        float rotationWeight = 0f;
        if (upperDirection != null && upperDirection.isFinite() && height > 1e-4f) {
            var bearing = new Vector3f(upperDirection).fma(-upperDirection.dot(axis), axis);
            float lateral = bearing.length(); // upperDirection is a unit vector
            // Close to the shoulder-hand line, tracker noise makes this bearing indeterminate.
            float t = Math.max(0f, Math.min(1f, (lateral - 0.08f) / 0.20f));
            rotationWeight = t * t * (3f - 2f * t);
            if (rotationWeight == 1f) pole.set(bearing);
            else if (rotationWeight > 0f) turnOnCircle(pole, bearing.normalize(), axis, rotationWeight);
        }
        Vector3f upperAim = new Vector3f(axis).mul(along).fma(height, pole.normalize());
        Vector3f lowerAim = new Vector3f(axis).mul(d).sub(upperAim);
        return aimSegments(upperSegment, lowerSegment, upperAim, lowerAim, parent, upper, lower,
                trackerWeight * (1f - rotationWeight), rotationWeight);
    }

    private static void turnOnCircle(Vector3f from, Vector3f toward, Vector3f axis, float weight) {
        float angle = (float) Math.atan2(new Vector3f(from).cross(toward).dot(axis), from.dot(toward));
        from.rotateAxis(angle * weight, axis.x, axis.y, axis.z);
    }

    private static Angles aimSegments(Vector3f upperSegment, Vector3f lowerSegment, Vector3f upperAim, Vector3f lowerAim,
                                      Quaternionf parent, Quaternionf upper, Quaternionf lower, float trackerWeight, float rotationWeight) {
        if (Math.min(upperSegment.lengthSquared(), lowerSegment.lengthSquared()) < 1e-8f) return null;
        Quaternionf swing = new Quaternionf().rotationTo(upperSegment.normalize(), upperAim.normalize());
        Quaternionf upperAbs = swing.mul(new Quaternionf(parent).mul(upper), new Quaternionf());
        Vector3f movedLower = swing.transform(lowerSegment.normalize());
        Quaternionf bend = new Quaternionf().rotationTo(movedLower, lowerAim.normalize());
        Quaternionf foreLocal = new Quaternionf(upperAbs).invert().mul(bend).mul(upperAbs).mul(lower);
        Vector3f u = VrBodyFrame.localAngles(new Quaternionf(parent).invert().mul(upperAbs).normalize());
        Vector3f f = VrBodyFrame.localAngles(foreLocal.normalize());
        return u == null || f == null ? null : new Angles(u, f, trackerWeight, rotationWeight);
    }
}
