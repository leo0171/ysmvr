package com.elfmcys.ysmvr;

import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel.BakedBone;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel.BakedQuad;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Immutable render copy in metres about the YSM grip. Never changes the shared player mesh. */
final class DetachedHandMesh {
    record Face(BakedQuad quad, boolean glow) {}

    static List<Face> bake(List<BakedBone> bones, String locator) {
        if (bones == null || locator == null) return List.of();
        int grip = 0;
        while (grip < bones.size() && !locator.equals(bones.get(grip).name)) grip++;
        if (grip == bones.size()) return List.of();
        List<Face> hand = List.of();
        for (int i = grip, depth = 0; i >= 0 && i < bones.size() && depth++ < bones.size(); i = bones.get(i).parentIdx) {
            String name = bones.get(i).name.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
            if (name.contains("locator") || name.contains("item") || name.contains("weapon")) continue;
            if (name.contains("forearm") || name.contains("lowerarm")) {
                var forearm = copyLimb(bones, grip, i, true);
                if (!forearm.isEmpty()) return forearm;
            } else if (hand.isEmpty() && (name.contains("hand") || name.contains("palm") || name.contains("wrist"))) {
                hand = copyLimb(bones, grip, i, false);
            }
        }
        return hand;
    }

    private static List<Face> copyLimb(List<BakedBone> bones, int grip, int root, boolean forearm) {
        var center = toAncestor(bones, grip, root).transformPosition(pivot(bones.get(grip)));
        var aboutGrip = new Matrix4f();
        if (forearm) {
            // In the controller's mesh basis -Y points forwards. Also support T-pose models.
            var elbowToGrip = new Vector3f(center).sub(pivot(bones.get(root)));
            if (elbowToGrip.isFinite() && elbowToGrip.lengthSquared() > 1e-8f) {
                aboutGrip.rotation(new Quaternionf().rotationTo(elbowToGrip.normalize(), new Vector3f(0, -1, 0)));
            }
        }
        aboutGrip.translate(-center.x, -center.y, -center.z);
        var faces = new ArrayList<Face>();
        for (int child = 0; child < bones.size(); child++) {
            var part = bones.get(child);
            if (part.cubes.isEmpty()) continue;
            var transform = toAncestor(bones, child, root);
            if (transform == null || isAttachment(bones, child, root)) continue;
            var relative = new Matrix4f(aboutGrip).mul(transform);
            for (var cube : part.cubes) for (var q : cube.quads) {
                faces.add(new Face(transformQuad(q, relative), part.glow));
            }
        }
        return List.copyOf(faces);
    }

    private static boolean isAttachment(List<BakedBone> bones, int child, int ancestor) {
        while (child != ancestor) {
            String name = bones.get(child).name.toLowerCase(Locale.ROOT);
            if (name.contains("locator") || name.contains("item") || name.contains("weapon")) return true;
            child = bones.get(child).parentIdx;
        }
        return false;
    }

    private static Vector3f pivot(BakedBone b) {
        return new Vector3f(b.pivotX, b.pivotY, b.pivotZ).div(16f);
    }

    private static Matrix4f toAncestor(List<BakedBone> bones, int child, int ancestor) {
        Matrix4f result = new Matrix4f();
        for (int depth = 0; child != ancestor; depth++) {
            if (child < 0 || child >= bones.size() || depth >= bones.size()) return null;
            var b = bones.get(child);
            var p = pivot(b);
            result = new Matrix4f().translation(p).rotateZYX(b.rotZ, b.rotY, b.rotX)
                    .translate(-p.x, -p.y, -p.z).mul(result);
            child = b.parentIdx;
        }
        return result;
    }

    private static BakedQuad transformQuad(BakedQuad q, Matrix4f matrix) {
        var copy = new BakedQuad();
        for (int i = 0; i < 12; i += 3) {
            var p = matrix.transformPosition(new Vector3f(q.positions[i], q.positions[i+1], q.positions[i+2]));
            copy.positions[i] = p.x;
            copy.positions[i+1] = p.y;
            copy.positions[i+2] = p.z;
        }
        var n = matrix.transformDirection(new Vector3f(q.normal));
        copy.normal[0] = n.x;
        copy.normal[1] = n.y;
        copy.normal[2] = n.z;
        System.arraycopy(q.uvs, 0, copy.uvs, 0, 8);
        return copy;
    }

}
