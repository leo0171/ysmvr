package com.elfmcys.ysmvr;

import com.elfmcys.yesstevemodel.geckolib3.core.controller.BoneTransformProvider;
import com.elfmcys.yesstevemodel.geckolib3.core.processor.IBone;
import com.elfmcys.yesstevemodel.geckolib3.core.snapshot.BoneTopLevelSnapshot;
import org.joml.Vector3f;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Standalone regression checks; run main with the project's compile/test classpath. */
public final class ModernVrPoseControllerChecks {
    public static void main(String[] args) {
        var controller = new ModernVrPoseController(new PoseOverrideStore());
        var snapshot = snapshot(1);
        controller.init(List.of(snapshot), null);
        require(emitted(controller).isEmpty(), "ordinary animation must have no rest override");

        controller.setFullBodyAnimationSuppressed(true);
        var providers = emitted(controller);
        require(providers.size() == 1, "an empty VR store still suppresses all model bones");
        var rest = providers.get(0);
        require(rest.getBoneTarget() == snapshot, "must target the shared animation snapshot");
        require(rest.getScale(null) == null, "rest pose must preserve animated scale channels");

        // This is the same transition application performed by YSM's AnimationProcessor.
        snapshot.rotation.set(0.8f, 0.7f, 0.6f);
        snapshot.position.set(4f, 5f, 6f);
        snapshot.scale.set(0f, 0.25f, 0.75f);
        rest.getRotation(null).applyRotationBlendTo(snapshot.rotation, snapshot.bone.getInitialRotation());
        rest.getPosition(null).applyLinearBlendTo(snapshot.position);
        require(snapshot.rotation.equals(new Vector3f()), "rotation must equal rest relative to initial rotation");
        require(snapshot.position.equals(new Vector3f()), "animation position must be suppressed");
        require(snapshot.scale.equals(new Vector3f(0f, 0.25f, 0.75f)), "hidden and nonuniform scale must survive");

        controller.setFullBodyAnimationSuppressed(false);
        require(emitted(controller).isEmpty(), "release must work without another process call");
        snapshot.rotation.set(0.3f, 0.4f, 0.5f);
        snapshot.position.set(1f, 2f, 3f);
        require(emitted(controller).isEmpty(), "normal animation must remain free to resume");
        require(snapshot.rotation.equals(new Vector3f(0.3f, 0.4f, 0.5f)), "release must not mutate animation state");

        var other = new ModernVrPoseController(new PoseOverrideStore());
        other.init(List.of(snapshot(2)), null);
        controller.setFullBodyAnimationSuppressed(true);
        require(emitted(other).isEmpty(), "suppression must remain local to one controller");

        var replacement = snapshot(3);
        controller.init(List.of(replacement), null);
        require(emitted(controller).get(0).getBoneTarget() == replacement,
                "model reload must discard the old bone snapshots");
        controller.reset();
        require(emitted(controller).isEmpty(), "reset must discard cached transform targets");
        System.out.println("ModernVrPoseControllerChecks: passed");
    }

    private static List<BoneTransformProvider> emitted(ModernVrPoseController controller) {
        var result = new ArrayList<BoneTransformProvider>();
        controller.forEachTransform(result::add);
        return result;
    }

    private static BoneTopLevelSnapshot snapshot(int id) {
        IBone bone = (IBone) Proxy.newProxyInstance(IBone.class.getClassLoader(), new Class<?>[]{IBone.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getBoneId")) return id;
                    if (method.getName().equals("getName")) return "TestBone" + id;
                    if (method.getName().equals("getInitialRotation")) return new Vector3f(0.1f, 0.2f, 0.3f);
                    if (method.getReturnType() == float.class) return 0f;
                    if (method.getReturnType() == boolean.class) return false;
                    return null;
                });
        return new BoneTopLevelSnapshot(bone);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
