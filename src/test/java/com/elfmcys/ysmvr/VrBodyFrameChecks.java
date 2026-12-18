package com.elfmcys.ysmvr;

import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoBone;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel.BakedBone;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel.BakedCube;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel.BakedQuad;
import net.minecraft.world.phys.Vec3;
import org.vivecraft.client_vr.VRData;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Standalone geometry regression checks; no Minecraft runtime or test framework required. */
public final class VrBodyFrameChecks {
    private static final float EPSILON = 2.0e-5f;
    private static int checks;

    public static void main(String[] args) throws Exception {
        trackerAxisAndHeadRemainFixedWhenYawChanges();
        lyingRollFollowsTheTorso();
        headTurnsRelativeToLyingBody();
        lyingCameraUsesEyeSurfaces();
        standingWingspanCalibration();
        standingSolesFollowFootTrackers();
        standingFeetMeetGround();
        crouchFollowsWaistWithPlantedFeet();
        recordedSquatFootContact();
        plantedSquatAndSingleStep();
        alternatingFootRelease();
        lateralSlideBeforeRightFootLift();
        standingKneesChooseAnatomicalBend();
        squatTraceCommands();
        partialStandingEyeFit();
        detachedBaseModelHands();
        detachedControllerWorldPass();
        lyingArmsReachControllers();
        lyingLegsRetargetTrackedSegments();
        swordTurnsAtFixedGrip();
        visibleForearmRollsAtFixedElbow();
        swordHandleRemainsInsidePalm();
        chestPoseRejectsRemoteElbow();
        calibratedPartialReachUsesElbowConfidence();
        elbowsCanFlapWithAStationaryGrip();
        renderedArmChainUsesBakedParents();
        renderChainMatchesVerificationForEveryMode();
        incomingVrScaleAndOffsetAreCancelled();
        rigidIsolationKeepsOnlyScale();
        diagnosticModesHaveExplicitSemantics();
        snapshotsCannotBeChangedByCallers();
        invalidFramesAreRejected();
        System.out.println("VrBodyFrameChecks: " + checks + " checks passed");
    }

    private static void squatTraceCommands() {
        var dispatcher = new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>();
        dispatcher.register(com.mojang.brigadier.builder.LiteralArgumentBuilder
                .<net.minecraft.commands.CommandSourceStack>literal("ysmvr").then(YsmVrCommands.verificationCommand()));
        for (String command : new String[]{"verify squat", "verify squat 1", "verify squat 60", "verify squat 300",
                "verify squat stop", "verify 3"}) {
            var parsed = dispatcher.parse("ysmvr " + command, (net.minecraft.commands.CommandSourceStack) null);
            require(!parsed.getReader().canRead() && parsed.getContext().getCommand() != null, "registered command: " + command);
        }
        for (String argument : new String[]{"0", "-1", "301", "1.5", "stop 10"}) {
            var parsed = dispatcher.parse("ysmvr verify squat " + argument, (net.minecraft.commands.CommandSourceStack) null);
            require(parsed.getReader().canRead(), "invalid trace argument rejected: " + argument);
        }
        require(StandingVerification.stopSquatTrace() == -1, "stopping an inactive capture is harmless");
    }

    private static void lyingCameraUsesEyeSurfaces() {
        // Installed base female mesh: pupils centred at y=35.05px, front z=-3.625px.
        var head = new BakedBone();
        head.name = "Head";
        var eyes = new BakedBone();
        eyes.name = "Eyes";
        eyes.parentIdx = 0;
        var left = pupil("LeftPupil", 2.325f);
        var right = pupil("RightPupil", -2.325f);
        var bones = java.util.List.of(head, eyes, left, right);
        var point = ModernYsmBridge.eyeSurface(bones, "Head");
        near(point, new Vector3f(0, 35.05f / 16f, -3.625f / 16f), "midpoint lies on the front of the pupils");
        require(ModernYsmBridge.eyeSurface(bones.subList(0, 3), "Head") == null, "incomplete eye pair retains ordinary view");
        eyes.rotZ = 0.3f;
        near(ModernYsmBridge.eyeSurface(bones, "Head"), new Vector3f(point).rotateZ(0.3f), "rest eye hierarchy reaches Head");
        eyes.parentIdx = 1;
        require(ModernYsmBridge.eyeSurface(bones, "Head") == null, "ignore broken eye hierarchy");

        var centre = new Vec3(184.7, -59.76, -2560.39);
        var rawLeft = centre.add(-0.031, 0.002, 0.004);
        var rawRight = centre.add(0.031, -0.002, -0.004);
        var data = new VRData();
        data.eye0 = renderPose(data, rawLeft);
        data.eye1 = renderPose(data, rawRight);
        var headPivot = new Vector3f(0, 33.05f / 16f, 0);
        var entity = centre.add(-0.15, -0.45, 0.21);
        require(LyingEyeView.nativeCenter(data).distanceTo(centre) < 1e-10, "native stereo midpoint");
        require(LyingEyeView.nativeCenter(new VRData()) == null, "missing eye poses fall back");
        for (float depth : new float[]{0f, 1f / 3f, 1f}) {
            var eye = ModernYsmBridge.recessedEye(point, headPivot.z, depth);
            near(eye, new Vector3f(0, point.y, point.z * (1f - depth)), "only head-local depth changes");
            for (float turn : new float[]{0f, 0.9f}) {
                for (float roll : new float[]{0f, 1.4f}) {
                    var turnedEye = new Vector3f(eye).sub(headPivot).rotateY(turn).add(headPivot).mul(0.7f, 0.82f, 0.7f);
                    var target = VrBodyFrame.worldToRender(LyingEyeView.nativeCenter(data).subtract(entity).toVector3f(), 1.2f);
                    for (int mode : new int[]{0, 1}) {
                        var frame = VrBodyFrame.solve(1.2f, new Quaternionf().rotationXYZ(1.54f, 0.1f, roll),
                                turnedEye, target, mode, 0f);
                        var renderedEye = entity.add(new Vec3(frame.toEntity(turnedEye)));
                        require(renderedEye.distanceTo(centre) < 1e-6, "posed eye lands at native stereo midpoint");
                    }
                    require(data.eye0.getPosition().equals(rawLeft) && data.eye1.getPosition().equals(rawRight),
                            "native eye poses unchanged during roll and turn");
                }
            }
        }
    }

    private static void standingWingspanCalibration() {
        var head = new Vec3(1, 1.6, -3);
        var waist = head.add(0, -0.58, 0);
        var forward = new Vec3(0, 0, 1);
        var a = head.add(-0.80, -0.2, 0);
        var b = head.add(0.80, -0.2, 0);
        double room = WingspanFit.roomSpan(head, forward, waist, a, b);
        require(Math.abs(room - 1.60) < 1e-8, "room metres between grip centres");
        require(WingspanFit.roomSpan(head, forward, waist, b, a) == room, "left-handed T pose");
        require(!Double.isFinite(WingspanFit.roomSpan(head, forward, waist, a.add(0,-0.6,0), b.add(0,-0.6,0))), "hands down");
        require(!Double.isFinite(WingspanFit.roomSpan(head, forward, waist, a, a.add(0.3,0,0))), "both hands on one side");
        require(!Double.isFinite(WingspanFit.roomSpan(head, forward, head.add(0.5,0.05,0), a, b)), "horizontal torso");
        require(!Double.isFinite(WingspanFit.roomSpan(head, forward, waist, a.add(0,0,0.5), b.add(0,0,0.5))), "hands in front");
        var gson = new com.google.gson.Gson();
        var legacy = gson.fromJson("{\"playerSizeOverride\":1.1}", ModelProfileStore.Profile.class);
        require(legacy.eyeDepth == 1f/3f && legacy.playerSizeOverride == 1.1f, "legacy avatar retains size and gets default depth");
        legacy.eyeDepth = 0f;
        legacy.playerSizeOverride = 0.73f;
        var saved = gson.fromJson(gson.toJson(legacy), ModelProfileStore.Profile.class);
        require(saved.eyeDepth == 0f && saved.playerSizeOverride == 0.73f, "face-plane endpoint and fitted size survive reload");

        Vec3 root = new Vec3(5, 3, -7), entity = root.add(0, -1, 0);
        Vec3 standingWaist = entity.add(0.12, 0.9, 0.04);
        FullBodyCalibration.record(root, entity, entity.add(0, 1.6, 0), standingWaist, Vec3.ZERO, null, 1.1f);
        Vec3 resizedWaist = entity.add(standingWaist.subtract(entity).scale(0.75 / 1.1));
        require(resizedWaist.add(FullBodyCalibration.waistOffset(0.75f)).distanceTo(root) < 1e-6, "standing root survives player rescale");
        var beforeGuide = new FullBodyCalibration.GuideSnapshot();
        FullBodyCalibration.record(root.add(1,2,3), entity, entity, entity, root, null, 2f);
        beforeGuide.restore();
        require(FullBodyCalibration.valid() && FullBodyCalibration.rootWorldNow(entity, null, false).distanceTo(root) < 1e-6,
                "cancel guide restores standing root");
        require(FullBodyCalibration.rootWorldNow(entity, entity.add(0,1.6,0), true).distanceTo(root) < 1e-6,
                "cancel guide restores horizontal root");
        require(resizedWaist.add(FullBodyCalibration.waistOffset(0.75f)).distanceTo(root) < 1e-6
                && Math.abs(FullBodyCalibration.headHeight()-.6)<1e-6 && FullBodyCalibration.rootModelCal().equals(Vec3.ZERO),
                "cancel guide restores previous reference lengths");
        FullBodyCalibration.clear();
        var firstGuide = new FullBodyCalibration.GuideSnapshot();
        FullBodyCalibration.record(root, entity, entity, standingWaist, root, null);
        firstGuide.restore();
        require(!FullBodyCalibration.valid(), "cancel first guide leaves calibration unset");

        var fit = new WingspanFit(8);
        for (int i = 0; i < 5; i++) fit.add("avatar", 1.20, room);
        require(Float.isNaN(fit.playerSize("avatar")), "insufficient samples preserve previous size");
        fit.add("avatar", 1.20, room);
        require(Math.abs(fit.playerSize("avatar") - 0.75f) < 1e-6, "absolute ratio independent of original player size");
        require(Float.isNaN(fit.playerSize("other")), "no transfer to another avatar");
        fit.add("avatar", 1.20, 1.45);
        require(Float.isNaN(fit.playerSize("avatar")), "unstable span rejected");
        var switched = new WingspanFit(2);
        switched.add("a", 1.20, room);
        switched.add("b", 1.20, room);
        switched.add("a", 1.20, room);
        require(Float.isNaN(switched.playerSize("a")), "a model switch invalidates the capture");
    }

    private static void partialStandingEyeFit() {
        Vec3 hip = new Vec3(12, 40, 2), knee = hip.add(0, -.3, 0);
        require(StandingVerification.kneeFlexion(hip, knee, knee.add(0, -.25, 0)) < .001, "straight knee reads zero flexion");
        require(Math.abs(StandingVerification.kneeFlexion(hip, knee, knee.add(.25, 0, 0)) - 90) < .001, "right angle knee reads 90 degrees");
        require(StandingVerification.kneeFlexion(hip, knee, knee) == null, "missing leg length has no angle");
        float base = -.01822f;
        for (int limit : new int[]{-1,0,2,4,6}) {
            StandingGround.setShift(base, base);
            float result = StandingGround.lowerForEyes(1.47563 - base, 1.28777, limit, 1, .24, 1f);
            float expected = limit < 0 ? .025f * (1.47563f - base) : limit * .01f;
            require(Math.abs(result - (base - expected)) < EPSILON, "per-model eye limit under standing support");
        }
        StandingGround.setShift(base, base);
        require(StandingGround.lowerForEyes(1.49, 1.28, -1, 0, .24, 1f) == base, "release on lifted foot");
        require(StandingGround.lowerForEyes(1, 1.2, -1, 1, .24, 1f) == base, "never increase an eye deficit");
        require(StandingGround.lowerForEyes(Double.NaN, 1.2, 4, 1, 0, 1f) == base, "missing eye sample");
        // 00:36:10, upright stance. Reuse the draw's unshifted eye and compare the two sources of lowering.
        double eye = 60 - 58.5735094547 + .06708619, nativeEye = 60 - 58.7165983915;
        float ws = .8094475f;
        float ground = (float) (-.06708619 + Math.min(.04, .025 * eye));
        for (double drop : new double[]{-.01, 0, .025, Double.NaN}) {
            StandingGround.setShift(ground, ground);
            require(StandingGround.lowerForEyes(eye, nativeEye, -1, 1, drop, ws) == ground,
                    "upright sway and missing neutral height never bend knees to fix eye height");
        }
        StandingGround.setShift(ground, ground);
        float smallDrop = StandingGround.lowerForEyes(eye, nativeEye, -1, 1, .045, ws);
        require(smallDrop < ground && smallDrop > ground - .003f, "automatic correction opens gradually on a real pelvis drop");

        // A change of player scale after the T-pose must not count as crouching.
        var entity = new Vec3(184,-60,-2565);
        FullBodyCalibration.record(entity.add(0,.03,0), entity, entity.add(0,1.6,0),
                entity.add(0,.80,0), Vec3.ZERO, new Quaternionf(), 1f);
        require(Math.abs(FullBodyCalibration.standingWaistAboveFeet(ws) - .80 * ws) < EPSILON,
                "calibrated waist height follows the current world scale");
        FullBodyCalibration.clear();
        require(Double.isNaN(FullBodyCalibration.standingWaistAboveFeet(ws)), "reset clears upright reference");
    }

    private static void detachedControllerWorldPass() {
        // Both eyes draw both controllers regardless of which hand holds an item.
        var center = new Vec3(12000000.125, -58.7, -7000000.25);
        var wrists = new Vec3[]{center.add(-.33,-.2,-.4), center.add(.41,-.16,-.3)};
        var rotations = new Quaternionf[]{new Quaternionf().rotationY(.73f), new Quaternionf().rotationX(-.91f)};
        for (double ipd : new double[]{-.032, .032}) {
            var camera = center.add(ipd,0,0);
            for (int i = 0; i < wrists.length; i++) {
                var view = new Quaternionf().rotationYXZ(.26f,-.14f,.08f);
                var model = DetachedHands.modelView(new Matrix4f().rotation(view), camera, wrists[i], rotations[i], .7f, .64f);
                var origin = model.transformPosition(new Vector3f());
                near(origin, view.transform(wrists[i].subtract(camera).toVector3f()), "drawn grip sits on the controller in each eye");
                var fingertip = model.transformPosition(new Vector3f(0,-.1f,0));
                var direction = view.transform(rotations[i].transform(new Vector3f(0,0,-.064f)));
                near(fingertip.sub(origin), direction, "fist rotates at the grip with model dimensions");
            }
        }
        require(!DetachedHands.validPose(null, new Quaternionf()) && !DetachedHands.validPose(center, new Quaternionf(0,0,0,0)),
                "missing controller position or rotation disqualifies the pair");
    }

    private static void detachedBaseModelHands() throws Exception {
        // Use the base model bundled with the compile-time OpenYSM, including its baked UVs.
        var type = com.elfmcys.yesstevemodel.resource.YSMFolderDeserializer.class;
        var parse = type.getDeclaredMethod("parseGeometry", byte[].class, int.class);
        parse.setAccessible(true);
        com.elfmcys.yesstevemodel.resource.pojo.RawYsmModel.RawGeometry geo;
        try (var stream = type.getResourceAsStream("/assets/yes_steve_model/builtin/default/models/main.json")) {
            geo = (com.elfmcys.yesstevemodel.resource.pojo.RawYsmModel.RawGeometry) parse.invoke(
                    new com.elfmcys.yesstevemodel.resource.YSMFolderDeserializer(java.util.Map.of()), stream.readAllBytes(), 1);
        }
        var bones = new java.util.ArrayList<BakedBone>();
        var names = geo.bones.stream().map(b -> b.name).toList();
        for (var raw : geo.bones) {
            var b = new BakedBone();
            bones.add(b);
            b.name = raw.name;
            b.parentIdx = names.indexOf(raw.parentName);
            b.pivotX = raw.pivot[0]; b.pivotY = raw.pivot[1]; b.pivotZ = raw.pivot[2];
            b.rotX = raw.rotation[0]; b.rotY = raw.rotation[1]; b.rotZ = raw.rotation[2];
            for (var rc : raw.cubes) {
                var cube = new BakedCube();
                b.cubes.add(cube);
                for (var rf : rc.faces) {
                    var q = new BakedQuad();
                    cube.quads.add(q);
                    System.arraycopy(rf.normal, 0, q.normal, 0, 3);
                    for (int i = 0; i < 4; i++) {
                        System.arraycopy(rf.positions[i], 0, q.positions, i*3, 3);
                        q.uvs[i*2] = rf.u[i];
                        q.uvs[i*2+1] = rf.v[i];
                    }
                }
            }
        }
        for (String side : new String[]{"Left","Right"}) {
            var arm = DetachedHandMesh.bake(bones, side + "HandLocator");
            var forearm = bones.get(names.indexOf(side + "ForeArm"));
            var original = forearm.cubes.stream().flatMap(c -> c.quads.stream()).toList();
            var anchor = bones.get(names.indexOf(side + "HandLocator"));
            var grip = new Vector3f(anchor.pivotX, anchor.pivotY, anchor.pivotZ).div(16f);
            require(!original.isEmpty() && arm.size() == original.size(), "base female forearm and sleeve, excluding upper arm");
            float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
            for (int f = 0; f < arm.size(); f++) {
                var quad = arm.get(f).quad();
                var src = original.get(f);
                require(java.util.Arrays.equals(src.uvs, quad.uvs), "forearm retains the model's original texels");
                for (int i = 0; i < 12; i += 3) {
                    var point = new Vector3f(quad.positions[i], quad.positions[i+1], quad.positions[i+2]);
                    var originalPoint = new Vector3f(src.positions[i], src.positions[i+1], src.positions[i+2]);
                    near(point, originalPoint.sub(grip), "full base-model forearm remains anchored at the physical grip");
                    min = Math.min(point.y, min);
                    max = Math.max(point.y, max);
                }
            }
            require(min < -.08f && max >= (forearm.pivotY - anchor.pivotY)/16f - EPSILON,
                    "untrimmed mesh reaches back to the elbow and forward past the controller");
        }
        require(DetachedHandMesh.bake(bones, "absent").isEmpty(), "missing anchors keep original rendering");
        var hand = new BakedBone();
        hand.name = "RightHand";
        hand.parentIdx = -1;
        var locator = new BakedBone();
        locator.name = "RightHandLocator";
        locator.parentIdx = 0;
        locator.pivotY = 16;
        var finger = pupil("Finger", 1f);
        finger.parentIdx = 0;
        var face = finger.cubes.get(0).quads.get(0);
        var y = face.positions[1];
        var explicit = DetachedHandMesh.bake(java.util.List.of(hand, locator, finger), locator.name);
        require(explicit.size() == 2 && Math.abs(explicit.get(0).quad().positions[1] - (y-1)) < EPSILON,
                "separate fingers and empty palm retain local geometry at the controller");
        require(face.positions[1] == y, "world model mesh untouched");

        // Separate hand, sleeve and horizontal rest forearm. Weapon and upper arm share this skeleton.
        var forearm = pupil("Right_Lower_Arm", 0);
        var upper = pupil("RightArm", 0);
        var sleeve = pupil("Cuff", 0);
        var weapon = pupil("Sword", 0);
        hand.parentIdx = 3;
        forearm.parentIdx = 4;
        upper.parentIdx = -1;
        sleeve.parentIdx = 3;
        weapon.parentIdx = 1;
        locator.pivotX = 8;
        locator.pivotY = 0;
        var elbowVertex = forearm.cubes.get(0).quads.get(0).positions;
        java.util.Arrays.fill(elbowVertex, 0f);
        var separate = DetachedHandMesh.bake(java.util.List.of(hand, locator, finger, forearm, upper, sleeve, weapon), locator.name);
        require(separate.size() == 6, "separate fingers, forearm and sleeve are each submitted once");
        var elbow = separate.get(2).quad().positions;
        near(new Vector3f(elbow[0], elbow[1], elbow[2]), new Vector3f(0, .5f, 0),
                "sideways rest elbow extends behind the physical grip without stretching");
    }

    private static void standingFeetMeetGround() {
        // Forefoot, heel and virtual tracker heights, in world metres. The two squat rows
        // add the old 7 cm contact correction back to the measured shoe heights.
        float[][] samples = {
                {.018265f,.018917f,-.000501f, .019274f,.019611f,.001412f},
                {.031862f,.022030f,.017458f, .019236f,.019935f,.012678f},
                {.047907f,.048507f,.008724f, .038022f,.036148f,.005591f},
                {.220625f,.263228f,.042309f, .169050f,.177810f,.009524f},  // 05:42:23, manual size
                {.281813f,.321609f,.022898f, .216625f,.230340f,.013049f},  // 05:44:06, T-pose
                {.020726f,.022182f,-.003812f, .020726f,.020731f,-.005043f} // upright again
        };
        for (var sample : samples) {
            float leftSole = Math.min(sample[0], sample[1]), rightSole = Math.min(sample[3], sample[4]);
            float shared = StandingGround.sharedSoleLift(leftSole, rightSole, sample[2], sample[5]);
            float leftWeight = StandingGround.supportWeight(sample[2], shared);
            float rightWeight = StandingGround.supportWeight(sample[5], shared);
            float left = StandingGround.correction(leftSole, leftWeight, shared);
            float right = StandingGround.correction(rightSole, rightWeight, shared);
            float shift = StandingGround.setShift(left, right);
            require(Math.abs(shift + Math.max(leftSole, rightSole)) < EPSILON,
                    "the whole body descends with the planted shoes, including on manual and T-pose squats");
            for (int side : new int[]{0, 3}) {
                float toe = sample[side], heel = sample[side + 1];
                float lift = side == 0 ? left - leftWeight * shift : right - rightWeight * shift;
                var hip = new Vector3f(.10f, .90f, 0);
                var knee = new Vector3f(.10f, .50f, -.04f);
                var ankle = new Vector3f(.10f, .11f, 0);
                var identity = new Quaternionf();
                var fitted = LyingLimbIk.fitStandingLeg(hip, knee, ankle, new Vector3f(ankle).add(0,lift,0),
                        null, side == 0, identity, identity, identity);
                var u = fitted.upper();
                var l = fitted.lower();
                var thigh = new Quaternionf().rotationZYX(u.z, u.y, u.x);
                var shin = new Quaternionf(thigh).rotateZYX(l.z, l.y, l.x);
                var ankleAfter = thigh.transform(new Vector3f(knee).sub(hip)).add(hip)
                        .add(shin.transform(new Vector3f(ankle).sub(knee)));
                near(ankleAfter, new Vector3f(ankle).add(0,lift,0), "foot stays under tracked stance");
                require(Math.abs(Math.min(toe, heel) + shift + ankleAfter.y - ankle.y) < EPSILON,
                        "supporting shoe reaches the plane after pelvis and knee correction");
            }
        }
        require(StandingGround.supportWeight(.12, .20f) == 0 && StandingGround.supportWeight(Double.NaN, 0) == 0,
                "raised or absent tracker cannot plant");
        require(StandingGround.supportWeight(.04, 0) > 0 && StandingGround.supportWeight(.04, 0) < 1,
                "gentle lift fades support");
        require(StandingGround.sharedSoleLift(.21f, 0f, 0, 0) == 0
                        && StandingGround.sharedSoleLift(.21f, .18f, .071, 0) == 0
                        && StandingGround.sharedSoleLift(.21f, .18f, Double.NaN, 0) == 0,
                "one high shoe, lifted foot or lost tracker cannot lower the whole body beyond the single-foot limit");
        float fading = StandingGround.sharedSoleLift(.21f, .18f, .055, 0);
        require(fading > 0 && fading < .18f && StandingGround.supportWeight(.055, fading) < 1,
                "floor constraints release gradually on physical foot lift during the squat");
        for (int frame = 0; frame <= 40; frame++) {
            float bend = 1f - Math.abs(frame - 20) / 20f;
            float leftSole = .02f + .201f * bend, rightSole = .02f + .149f * bend;
            float leftTracker = .0423f * bend, rightTracker = .0095f * bend;
            float shared = StandingGround.sharedSoleLift(leftSole, rightSole, leftTracker, rightTracker);
            float left = StandingGround.correction(leftSole, StandingGround.supportWeight(leftTracker, shared), shared);
            float right = StandingGround.correction(rightSole, StandingGround.supportWeight(rightTracker, shared), shared);
            require(Math.abs(StandingGround.setShift(left, right) + leftSole) < .001f,
                    "planted body follows a complete squat and rise through the former 7 cm limit");
        }
        require(StandingGround.setShift(Float.NaN, -.02f) == -.02f && StandingGround.setShift(Float.NaN, Float.NaN) == 0,
                "single supporting shoe and no supporting shoes");
        require(StandingGround.setShift(0, .03f) == 0, "do not raise an already planted shoe");
        var outer = new Matrix4f().translation(2, 3, 4).rotateXYZ(.2f, .3f, -.1f).scale(.8f, .7f, .9f);
        near(outer.transformDirection(StandingGround.localVertical(outer, -.048f)), new Vector3f(0,-.048f,0),
                "compensation is vertical after render transform");
    }

    private static void crouchFollowsWaistWithPlantedFeet() {
        // Observed upright to crouch deltas on 0.3.87: the waist fell 7.44 cm and the drawn hips fell 23.72 cm.
        float uprightHip = .8862361f, rawHip = .6490157f + .2569300f;
        float waistDrop = .7397927f - .6654188f;
        var down = new Vector3f(0, -1, 0);
        for (float extraRawDrop : new float[]{0, .04f}) {
            // Also exercise a rig whose own hip hierarchy already follows part of the waist movement.
            var hip = new Vector3f(0, rawHip - extraRawDrop, 0);
            var thigh = new Quaternionf().rotationX(.74704f);
            var shin = new Quaternionf().rotationX(-1.62663f);
            var thighOffset = new Vector3f(0, -.4134f, 0);
            var shinOffset = new Vector3f(0, -.4025f, 0);
            var knee = thigh.transform(new Vector3f(thighOffset)).add(hip);
            var ankle = new Quaternionf(thigh).mul(shin).transform(new Vector3f(shinOffset)).add(knee);
            float rawSole = .25693f - extraRawDrop;
            float reachable = StandingGround.reachableShift(hip, knee, ankle, down, rawSole);
            StandingGround.resetFrame();
            StandingGround.setShift(-rawSole, -rawSole);
            float target = StandingGround.waistShift(uprightHip, hip.y, waistDrop, reachable);
            float shift = StandingGround.followWaist(StandingGround.waistWeight(rawSole, 1), target, target);
            require(Math.abs(hip.y + shift - (uprightHip - waistDrop)) < EPSILON, "actual pelvis displacement follows waist once");
            var ankleGoal = new Vector3f(ankle).add(0, -rawSole - shift, 0);
            var fitted = LyingLimbIk.fitStandingLeg(hip, knee, ankle, ankleGoal, null, false, new Quaternionf(), thigh, shin);
            var u = fitted.upper();
            var l = fitted.lower();
            var afterThigh = new Quaternionf().rotationZYX(u.z, u.y, u.x);
            var afterAnkle = afterThigh.transform(new Vector3f(thighOffset)).add(hip)
                    .add(new Quaternionf(afterThigh).rotateZYX(l.z, l.y, l.x).transform(new Vector3f(shinOffset)));
            near(afterAnkle, ankleGoal, "bent leg extends to the planted ankle with the hip at the measured depth");
        }
        var hip = new Vector3f(0, .85f, 0);
        var knee = new Vector3f(.08f, .51f, .12f);
        var ankle = new Vector3f(.16f, .19f, .24f);
        var outer = new Matrix4f().rotateZ(.21f).scale(.8f, .67f, .9f);
        var axis = StandingGround.localVertical(outer, -1);
        float limit = StandingGround.reachableShift(hip, knee, ankle, axis, .17f);
        var lowest = new Vector3f(ankle).fma(limit + .17f, axis);
        require(Math.abs(lowest.distance(hip) - hip.distance(knee) - knee.distance(ankle)) < EPSILON,
                "reach limit respects rotated nonuniform model scale");
        require(StandingGround.waistShift(.90f, .85f, .01, limit) == limit, "short leg reaches floor before exceeding full extension");
        require(StandingGround.waistWeight(.01971f, 1) == 0 && StandingGround.waistWeight(.25f, 0) == 0,
                "accepted upright posture and lifted foot bypass the squat adjustment");
        // Continuous descent, hold, and rise: changing the incoming knee bends must not drive the pelvis ahead.
        for (int frame = 0; frame <= 42; frame++) {
            float depth = Math.min(1, Math.min(frame, 42 - frame) / 20f);
            float bend = .135f + .685f * depth;
            var root = new Vector3f(0, rawHip, 0);
            var restLink = new Vector3f(0, -.4085f, 0);
            var upper = new Quaternionf().rotationX(bend);
            var lower = new Quaternionf().rotationX(-2 * bend);
            var mid = upper.transform(new Vector3f(restLink)).add(root);
            var end = new Quaternionf(upper).mul(lower).transform(new Vector3f(restLink)).add(mid);
            float sole = .01971f + .817f * (float)(Math.cos(.135) - Math.cos(bend));
            float shared = StandingGround.sharedSoleLift(sole, sole, .024 * depth, .019 * depth);
            float correction = StandingGround.correction(sole, StandingGround.supportWeight(.024 * depth, shared), shared);
            StandingGround.setShift(correction, correction);
            float target = StandingGround.waistShift(uprightHip, rawHip, waistDrop * depth,
                    StandingGround.reachableShift(root, mid, end, down, sole));
            float shift = StandingGround.followWaist(StandingGround.waistWeight(shared, 1), target, target);
            require(Math.abs(root.y + shift - (uprightHip - waistDrop * depth)) < .006f,
                    "measured waist sets the descent and ascent through the standing blend");
            var goal = new Vector3f(end).add(0, -sole - shift, 0);
            var fit = LyingLimbIk.fitStandingLeg(root, mid, end, goal, null, false, new Quaternionf(), upper, lower);
            var u = fit.upper(); var l = fit.lower();
            var rotated = new Quaternionf().rotationZYX(u.z, u.y, u.x);
            var ankleAfter = rotated.transform(new Vector3f(restLink)).add(root)
                    .add(new Quaternionf(rotated).rotateZYX(l.z, l.y, l.x).transform(new Vector3f(restLink)));
            near(ankleAfter, goal, "floor remains reachable during descent, bottom hold and ascent");
        }
    }

    private static void recordedSquatFootContact() throws java.io.IOException {
        float scale = .94f;
        int sequence = 0, freezes = 0, lostOnOldBuild = 0;
        double standingWaist = Double.NaN;
        var trace = VrBodyFrameChecks.class.getResourceAsStream("/mode5-squat-foot-heights.txt");
        require(trace != null, "recorded squat input is present");
        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(trace, java.nio.charset.StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) continue;
                String[] fields = line.split(" ");
                int sample = Integer.parseInt(fields[0]);
                double waist = Double.parseDouble(fields[1]);
                double left = Double.parseDouble(fields[2]), right = Double.parseDouble(fields[3]);
                if (sample == 1) standingWaist = waist;
                if (sample == 0) freezes++;
                else require(sample == ++sequence, "recorded squat sequence is complete");
                if (Math.max(left, right) >= .065) lostOnOldBuild++;
                StandingGround.setSquatDrift(StandingGround.squatDriftAllowance(left, right, standingWaist - waist, scale));
                for (double foot : new double[]{left, right}) {
                    double effective = StandingGround.contactHeight(foot);
                    require(StandingGround.supportWeight(effective, 0) > 0, "planted foot admitted at sample " + sample);
                    if (standingWaist - waist > .20) {
                        require(StandingGround.supportWeight(effective, .25f) == 1, "deep squat retains full contact");
                    }
                }
                if (sample == 0 || standingWaist - waist > .45) {
                    require(StandingGround.soleLevelWeight(left, scale) == 1 && StandingGround.soleLevelWeight(right, scale) == 1,
                            "both soles level at bottom hold and separate airborne-looking freeze");
                }
            }
        }
        require(sequence == 173 && freezes == 1 && lostOnOldBuild == 82, "trace reproduces old release threshold");
        for (double scaleFactor : new double[]{.5, 1, 2}) {
            double left = .09 * scaleFactor, raised = .29 * scaleFactor;
            double allowance = StandingGround.squatDriftAllowance(left, raised, .40 * scaleFactor, (float)scaleFactor);
            require(allowance == StandingGround.squatDriftAllowance(raised, left, .40 * scaleFactor, (float)scaleFactor),
                    "release works on either side");
            StandingGround.setSquatDrift(allowance);
            require(StandingGround.contactHeight(left) == 0 && StandingGround.supportWeight(StandingGround.contactHeight(raised), 0) == 0
                    && StandingGround.soleLevelWeight(raised, (float)scaleFactor) == 0, "individual raised shoe releases");
        }
        require(StandingGround.squatDriftAllowance(0, .12, .25, scale) == 0
                && StandingGround.squatDriftAllowance(.12, .12, .02, scale) == 0
                && StandingGround.squatDriftAllowance(Double.NaN, .12, .25, scale) == 0
                && StandingGround.squatDriftAllowance(.12, .12, Double.NaN, scale) == 0,
                "isolated lift, upright stance and missing calibration keep ordinary tracking");
        var up = new Vector3f(.3f, .67f, .68f).normalize();
        var half = new Vector3f(up);
        StandingGround.levelSole(half, .5f);
        require(Math.abs(half.length() - 1) < EPSILON && half.y > up.y && half.y < 1, "sole levels continuously");
        StandingGround.levelSole(up, 1);
        near(up, new Vector3f(0, 1, 0), "floor normal at bottom");
        StandingGround.resetFrame();
        require(StandingGround.contactHeight(.14) == .14 && StandingGround.soleLevelWeight(.14, scale) == 0,
                "next render frame starts with native foot tracking");

        // Rebuild a near-folded chain from the measured bottom knee angle, then check its rendered endpoint.
        var hip = new Vector3f(0, .906f, 0);
        var link = new Vector3f(0, -.408f, 0);
        var thigh = new Quaternionf().rotationX((float)Math.toRadians(88));
        var shin = new Quaternionf().rotationX((float)Math.toRadians(-176));
        var knee = thigh.transform(new Vector3f(link)).add(hip);
        var ankle = new Quaternionf(thigh).mul(shin).transform(new Vector3f(link)).add(knee);
        float sole = ankle.y - .07f;
        float shift = StandingGround.waistShift(.886f, hip.y, .54, StandingGround.reachableShift(hip, knee, ankle, new Vector3f(0,-1,0), sole));
        var goal = new Vector3f(ankle).add(0, -sole - shift, 0);
        var fit = LyingLimbIk.fitStandingLeg(hip, knee, ankle, goal, null, false, new Quaternionf(), thigh, shin);
        require(fit != null && Math.abs(hip.y + shift - .346f) < EPSILON, "deep squat hip follows measured waist");
        var u = fit.upper(); var l = fit.lower();
        var solved = new Quaternionf().rotationZYX(u.z, u.y, u.x);
        var end = solved.transform(new Vector3f(link)).add(hip)
                .add(new Quaternionf(solved).rotateZYX(l.z, l.y, l.x).transform(new Vector3f(link)));
        require(Math.abs(end.y + shift - .07f) < EPSILON, "level shoe reaches floor after refitting a nearly folded knee");
    }

    private static void alternatingFootRelease() {
        float recordedLimit = StandingGround.liftLimit(.024, -.00645531, .75204796 - .74111104, .94f);
        require(recordedLimit < .85f && recordedLimit > 0,
                "a slightly below-floor stance point does not block release of the lifting side");
        require(StandingGround.liftLimit(.024, -.12, 0, .94f) == 1, "reject off-floor support points");
        for (float scale : new float[]{.8f, .94f, 1f, 1.2f}) {
            for (boolean left : new boolean[]{true, false}) {
                float prev = 1, lastY = 0;
                for (int mm = 0; mm <= 80; mm++) {
                    double h = mm * .001 * scale;
                    float w = Math.min(StandingGround.liftLimit(h, 0, 0, scale), StandingGround.supportWeight(h, 0));
                    require(w <= prev && prev - w < .05f, "smooth unilateral release at each millimetre");
                    if (mm == 22) require(w < .9f && w > .6f, "start releasing before the old flat contact cutoff");
                    if (mm == 8) require(w == 1, "small tracker noise retains full contact");
                    float shift = left ? StandingGround.supportShift(.04f, -.02f, 0, w, 1)
                            : StandingGround.supportShift(-.02f, .04f, 0, 1, w);
                    float dy = StandingGround.ankleAdjustment(.04f, w, 0, w, w, shift);
                    float y = .04f + shift + dy;
                    require(y >= lastY - EPSILON && y - lastY < .005f, "no step in shoe height as support transfers");
                    require(Math.abs(-.02f + shift + StandingGround.ankleAdjustment(-.02f, 1, 0, w, 1, shift)) < EPSILON,
                            "opposite shoe stays planted");
                    prev = w;
                    lastY = y;
                }
                require(prev == 0 && Math.abs(lastY - .06f) < EPSILON, "full release on either side");
            }
            require(StandingGround.liftLimit(.04, .02, 0, scale) == 1
                    && StandingGround.liftLimit(.04, 0, .10, scale) == 1
                    && StandingGround.liftLimit(.04, Double.NaN, 0, scale) == 1,
                    "do not infer a step during common lift, squat or missing tracking");
        }
        StandingGround.release();
    }

    private static void plantedSquatAndSingleStep() throws java.io.IOException {
        float scale = .94f;
        StandingGround.release();
        var left = StandingGround.leftPlant;
        var right = StandingGround.rightPlant;
        double standingWaist = Double.NaN;
        int samples = 0, raised = 0, holds = 0;
        var trace = VrBodyFrameChecks.class.getResourceAsStream("/mode5-squat-and-step-heights.txt");
        require(trace != null, "recorded shallow squat and unilateral steps available");
        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(trace, java.nio.charset.StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) continue;
                String[] f = line.split(" ");
                int ms = Integer.parseInt(f[0]);
                double waist = Double.parseDouble(f[1]);
                if (samples++ == 0) standingWaist = waist;
                double drop = standingWaist - waist;
                // X/Z are controlled independently of the recorded heights to exercise a planted stance.
                var leftFoot = new Vec3(-.12, Double.parseDouble(f[2]), 0);
                var rightFoot = new Vec3(.12, Double.parseDouble(f[3]), 0);
                StandingGround.updateSquatDrift(leftFoot, rightFoot, drop, scale);
                double lh = StandingGround.contactHeight(leftFoot.y), rh = StandingGround.contactHeight(rightFoot.y);
                float lw = Math.min(left.stepLimit(leftFoot.y, rightFoot.y, drop, scale), StandingGround.supportWeight(lh, 0));
                float rw = Math.min(right.stepLimit(rightFoot.y, leftFoot.y, drop, scale), StandingGround.supportWeight(rh, 0));
                if (ms == 12250) require(rw < .85f && lw == 1, "recorded lift releases before the 59 mm sample");
                if (lw > 0) left.observe(leftFoot, new Vector3f(-.12f,.10f,0), drop, scale, .89f, .03f);
                else left.clear();
                if (rw > 0) right.observe(rightFoot, new Vector3f(.12f,.10f,0), drop, scale, .89f, .03f);
                else right.clear();
                if (ms < 11000) require(Math.min(lw, rw) > .99f, "bilateral support persists on descent, hold and rise");
                if (ms >= 4200 && ms <= 7807) {
                    holds++;
                    require(StandingGround.soleLevelWeight(leftFoot.y, scale) == 1
                            && StandingGround.soleLevelWeight(rightFoot.y, scale) == 1, "both heels and toes level during hold");
                }
                if (rightFoot.y > .15 && ms > 11000) {
                    raised++;
                    require(lw == 1 && rw == 0 && left.stability(leftFoot, scale) == 1
                            && right.stability(rightFoot, scale) == 0, "right foot can lift above a steady left shoe");
                }
            }
        }
        require(samples == 251 && holds > 20 && raised > 25, "both sections of the 30-second trace were exercised");

        var drift = new Vector3f(-.06f,.20f,.20f);
        near(left.horizontalOffset(drift, left.stability(new Vec3(-.13, 0, .015), scale)),
                new Vector3f(-.06f, 0, -.20f), "small tracker jitter does not drag the supporting shoe");
        float moving = left.stability(new Vec3(-.12, 0, .055), scale);
        require(moving > 0 && moving < 1 && left.stability(new Vec3(-.12, 0, .11), scale) == 0,
                "deliberate horizontal step smoothly releases the previous stance");
        left.clear(); // The foot actually left the floor during this step.
        left.observe(new Vec3(-.12, 0, .20), drift, 0, scale, .89f, .03f);
        near(left.horizontalOffset(drift, 1), new Vector3f(), "new landing takes current ankle position");

        // Reconstruct a bent leg that swings the incoming ankle forward and sideways. Fit all three axes.
        var link = new Vector3f(0, -.4f, 0);
        var hip = new Vector3f(.18f, .89f, 0);
        var thigh = new Quaternionf().rotationX(.98f);
        var shin = new Quaternionf().rotationX(-1.15f);
        var knee = thigh.transform(new Vector3f(link)).add(hip);
        var ankle = new Quaternionf(thigh).mul(shin).transform(new Vector3f(link)).add(knee);
        var planted = new Vector3f(.12f, ankle.y, 0);
        var down = new Vector3f(0,-1,0);
        float sole = ankle.y - .07f;
        for (float drop : new float[]{.032f, .084f}) {
            float reach = StandingGround.reachableShift(hip, knee, ankle, planted, down, sole);
            float shift = StandingGround.waistShift(.86f, hip.y, drop, reach);
            require(Math.abs(hip.y + shift - (.86f - drop)) < EPSILON, "planted hip descends with the waist");
            float dy = StandingGround.ankleAdjustment(sole, 1, .15f, 1, 1, shift);
            var goal = new Vector3f(planted).add(0, dy, 0);
            var fit = LyingLimbIk.fitStandingLeg(hip, knee, ankle, goal, null, false, new Quaternionf(), thigh, shin);
            require(fit != null, "bent leg fits planted target");
            var u = fit.upper(); var l = fit.lower();
            var upper = new Quaternionf().rotationZYX(u.z, u.y, u.x);
            var after = upper.transform(new Vector3f(link)).add(hip)
                    .add(new Quaternionf(upper).rotateZYX(l.z, l.y, l.x).transform(new Vector3f(link)));
            near(after.add(0, shift, 0), new Vector3f(.12f,.07f,0), "shoe stays on its original spot at both waist heights");
        }
        require(Float.isNaN(StandingGround.reachableShift(hip, knee, ankle, new Vector3f(2,.1f,0), down, sole)),
                "an unreachable horizontal anchor is discarded");
        StandingGround.release();
        require(left.stability(new Vec3(-.12, 0, .20), scale) == 0 && right.stability(Vec3.ZERO, scale) == 0,
                "release drops both plant references");
    }

    private static void lateralSlideBeforeRightFootLift() {
        // 05:28 trace, 13.249–14.343s. Horizontal coordinates are relative to the first sample.
        // Left input X/Y/Z and old drawn ankle X/Z. Old drawn X/Z also provide an adverse incoming IK pose.
        float[][] samples = {
                {0,.009277f,0,0,0},
                {.041647f,.026349f,.025827f,.066407f,-.032667f},
                {.120148f,.033353f,.058784f,.201433f,.008599f},
                {.119771f,.020758f,.048893f,.220419f,-.003547f},
                {.116208f,.011352f,.052456f,.220417f,-.003547f},
                {.110295f,.008877f,.059530f,.220430f,-.003541f},
                {.106918f,.010313f,.063229f,.220448f,-.003533f},
                {.101102f,.008148f,.069310f,.220529f,-.003386f},
                {.098255f,.005416f,.072132f,.220523f,-.003320f}
        };
        for (int sign : new int[]{-1, 1}) {
            var plant = new StandingGround.FootPlant();
            var landing = new Vector3f(-.12f, .106f, .07f);
            var previous = new Vector3f(landing);
            var previousInput = Vec3.ZERO;
            for (var s : samples) {
                var input = new Vec3(sign * s[0], s[1], s[2]);
                var incoming = new Vector3f(landing).add(sign * s[3], 0, s[4]);
                plant.observe(input, incoming, 0, .94f, .88f, 0);
                var target = new Vector3f(incoming).add(plant.horizontalOffset(incoming, 1));
                double travel = Math.hypot(input.x - previousInput.x, input.z - previousInput.z);
                require(target.distance(previous) <= travel + EPSILON, "ground target cannot jump farther than virtual foot");
                require(Math.hypot(target.x - landing.x - input.x, target.z - landing.z - input.z) <= .03 * .94 + EPSILON,
                        "deliberate grounded travel follows the measured foot within its jitter radius");
                if (s[3] > .20f) {
                    var blended = incoming.add(plant.horizontalOffset(incoming, StandingGround.supportWeight(s[1], 0)));
                    require(blended.distance(landing) < .14f, "recorded near-floor lift does not reproduce the 22 cm slide");
                }
                previous = target;
                previousInput = input;
            }
            var free = new Vector3f(.31f,.3f,.17f);
            near(plant.horizontalOffset(free, StandingGround.supportWeight(.19, 0)), new Vector3f(), "raised leg is free");
            plant.clear();
            plant.observe(new Vec3(.4,0,.2), free, 0, .94f, .88f, 0);
            near(plant.horizontalOffset(free, 1), new Vector3f(), "a new landing has its own model offset");
        }
    }

    private static void standingKneesChooseAnatomicalBend() {
        var link = new Vector3f(0, -.40f, 0);
        var parent = new Quaternionf().rotationYXZ(.23f, .11f, -.08f);
        for (boolean left : new boolean[]{true, false}) {
            float side = left ? -1 : 1;
            var hip = new Vector3f(side * .10f, .88f, 0);
            // 05:51 measured flexion: 13.6–35.6 degrees on the supporting leg, up to 159 on the raised one.
            for (float flex : new float[]{8.15f, 13.62f, 35.64f, 100.98f, 159.14f}) {
                float half = (float)Math.toRadians(flex / 2);
                var tilt = new Quaternionf().rotationX(flex > 90 ? 1.05f : .07f);
                var front = tilt.transform(new Vector3f(0, 0, -1));
                var outward = new Vector3f(side, 0, 0);
                var goal = tilt.transform(new Vector3f(0, -.80f * (float)Math.cos(half), 0)).add(hip);
                for (float twist : new float[]{(float)Math.PI, side * (float)Math.PI / 2}) {
                    // The incoming knee is either reversed or medial, with the ankle already at the requested spot.
                    var incomingThigh = new Quaternionf(tilt).rotateY(twist).rotateX(half);
                    var thighLocal = new Quaternionf(parent).invert().mul(incomingThigh);
                    var shinLocal = new Quaternionf().rotationX(-2 * half);
                    var knee = incomingThigh.transform(new Vector3f(link)).add(hip);
                    var ankle = new Quaternionf(incomingThigh).mul(shinLocal).transform(new Vector3f(link)).add(knee);
                    near(ankle, goal, "incoming reversed/medial solution already has correct foot position");
                    var samples = new Vector3f[]{null, new Vector3f(Float.NaN,0,0),
                            new Vector3f(.01f,.34f,.002f), new Vector3f(-.01f,.34f,-.002f),
                            new Vector3f(.02f,.34f,.12f), new Vector3f(-side*.28f,.28f,-.14f),
                            new Vector3f(side*.14f,.28f,-.16f)};
                    for (int i = 0; i < samples.length; i++) {
                        var measured = samples[i] == null ? null : tilt.transform(new Vector3f(samples[i]));
                        var fit = LyingLimbIk.fitStandingLeg(hip, knee, ankle, goal, measured, left, parent, thighLocal, shinLocal);
                        require(fit != null, "a planted or raised tracked leg has a finite solution");
                        // Match the rendered bone hierarchy, including Euler writes very close to pi.
                        var upper = new Matrix4f().rotate(parent)
                                .rotateZ(fit.upper().z).rotateY(fit.upper().y).rotateX(fit.upper().x);
                        var solvedKnee = upper.transformDirection(new Vector3f(link)).add(hip);
                        var solvedAnkle = upper.rotateZ(fit.lower().z).rotateY(fit.lower().y).rotateX(fit.lower().x)
                                .transformDirection(new Vector3f(link)).add(solvedKnee);
                        near(solvedAnkle, goal, "knee correction retains the planted or raised ankle");
                        var bend = new Vector3f(solvedKnee).sub(new Vector3f(hip).lerp(goal, .5f)).normalize();
                        require(bend.dot(front) > .40f && bend.dot(outward) >= -.141f, "no reversed or deeply inward knee");
                        if (i < 5) require(bend.dot(front) > .999f, "missing, axial or backward tracker holds forward hinge");
                        if (i == 6) require(bend.dot(outward) > .30f, "real outward knee rotation remains visible on either side");
                    }
                }
            }
        }
    }

    private static void standingSolesFollowFootTrackers() {
        var foot = new BakedBone();
        require(ModernYsmBridge.soleSurface(foot) == null, "empty foot has no measurable sole");
        var cube = new BakedCube();
        foot.cubes.add(cube);
        for (float y : new float[]{0, 1}) {
            var q = new BakedQuad();
            cube.quads.add(q);
            for (int i = 0; i < 4; i++) {
                q.positions[i * 3] = (i % 2 == 0 ? 1 : 3) / 16f;
                q.positions[i * 3 + 1] = y / 16;
                q.positions[i * 3 + 2] = (i < 2 ? -4.4f : 2.275f + y) / 16f;
            }
        }
        var sole = ModernYsmBridge.soleSurface(foot);
        near(sole.toe(), new Vector3f(2, 0, -4.4f).div(16), "front edge of the bottom surface");
        near(sole.heel(), new Vector3f(2, 0, 2.275f).div(16), "raised shoe details excluded");
        var sensor = new Quaternionf().rotationXYZ(0.8f, -0.4f, 1.3f);
        var up = new Vector3f(0, 1, 0);
        var axis = UpperArmAxis.sample(sensor, up);
        var fit = new WingspanFit(4);
        for (int i = 0; i < 4; i++) fit.add("base", 1.303, 1.635, null, null, axis, i < 2 ? axis : null);
        near(fit.soleAxis(true), axis, "sole reference accepts a stable mounted tracker");
        require(fit.soleAxis(false) == null, "missing right foot samples do not invalidate left foot");

        // Left/right thigh and shin local XYZ rotations, from the three 06:45–06:46 standing captures.
        float[][] poses = {
                {2.948f, -.1422f,.00094f,.0132f, -.0650f,-.00062f,.0272f},
                {2.948f, -.0142f,-.00081f,-.1137f, -.1396f,-.00199f,.0948f},
                {1.950f, .0331f,-.00331f,.1992f, -.1022f,-.00328f,-.1987f},
                {1.950f, -.1652f,-.00721f,-.0870f, -.0661f,.00126f,-.0833f},
                {4.059f, -.2440f,.02037f,.1658f, -.1463f,.00215f,.2028f},
                {4.059f, -.0360f,-.00285f,-.1580f, -.0200f,-.00364f,.2575f}
        };
        for (var p : poses) {
            var parent = new Quaternionf().rotationZYX(p[3], p[2], p[1]).rotateZYX(p[6], p[5], p[4]);
            var render = new Quaternionf().rotationYXZ(.17f, .08f, -.06f).rotateY((float) Math.PI - p[0]);
            for (float tip : new float[]{0, -.43f}) {
                var measured = UpperArmAxis.worldDirection(new Quaternionf().rotationX(tip).mul(sensor), fit.soleAxis(true));
                var local = VrBodyFrame.standingAnkle(parent, new float[]{0,.13f,0}, render, .7f, .9f, measured);
                var footRotation = new Quaternionf(parent).rotateZYX(local.z, local.y, local.x);
                var actual = footRotation.transform(new Vector3f(up)).div(.7f,.9f,.7f).normalize();
                near(render.transform(actual), new Vector3f(up).rotateX(tip), "flat foot and deliberate heel lift follow sensor");
                var span = footRotation.transform(new Vector3f(sole.heel()).sub(sole.toe())).mul(.7f,.9f,.7f);
                require(Math.abs(render.transform(span).dot(measured)) < EPSILON, "toe and heel remain on the target plane");
            }
        }
        var camera = new Vec3(12000000.125, -58.75, -7000000.25);
        var view = new Matrix4f().rotationXYZ(.23f, .6f, -.17f);
        var draw = new Matrix4f(view).translate(.12f,-1.25f,.4f).scale(.8f).translate(0,.01f,0).scale(.7f,.9f,.7f);
        var point = StandingVerification.worldPoint(new Matrix4f(view).invert().mul(draw), camera, new float[]{-2,16,8});
        require(point.distanceTo(camera.add(.12+.8*.7*.125, -1.25+.8*(.01+.9), .4+.8*.7*.5)) < EPSILON,
                "standing heights include render offset, lift and actual scales at distant coordinates");
    }

    private static BakedBone pupil(String name, float x) {
        var bone = new BakedBone();
        bone.name = name;
        bone.parentIdx = 1;
        var cube = new BakedCube();
        bone.cubes.add(cube);
        for (float z : new float[]{-3.625f, -2.625f}) {
            var face = new BakedQuad();
            cube.quads.add(face);
            for (int v = 0; v < 4; v++) {
                face.positions[v * 3] = (x + (v < 2 ? -0.3f : 0.3f)) / 16f;
                face.positions[v * 3 + 1] = (v % 2 == 0 ? 34.55f : 35.55f) / 16f;
                face.positions[v * 3 + 2] = z / 16f;
            }
        }
        return bone;
    }

    private static VRData.VRDevicePose renderPose(VRData data, Vec3 position) {
        return data.new VRDevicePose() {
            @Override public Vec3 getPosition() {
                return position;
            }
        };
    }

    private static void swordTurnsAtFixedGrip() {
        for (float side : new float[]{-1f, 1f}) {
            Vector3f grip = new Vector3f(side * 0.16f, 0.31f, 0.45f);
            for (float roll : new float[]{0f, 1.4f}) {
                var body = new Quaternionf().rotationYXZ(0.42f, 1.53f, roll);
                var arm = new Quaternionf().rotationZYX(side * 0.7f, 0.45f, -1.18f);
                for (Quaternionf locator : new Quaternionf[]{null, new Quaternionf().rotationZYX(0.2f, 0.3f, -0.1f)}) {
                    for (float twist : new float[]{0f, 1.57f, -1.57f, 3.14f}) {
                        var controller = new Quaternionf().rotationYXZ(0.64f, 0.25f, side * twist);
                        var a = VrBodyFrame.wristAngles(body, arm, controller, locator);
                        var item = new Matrix4f().translation(grip).rotate(body).rotate(arm)
                                .rotateZYX(a.z, a.y, a.x);
                        if (locator != null) item.rotate(locator);
                        item.rotateX((float) (-Math.PI / 2));
                        near(item.transformPosition(new Vector3f()), grip, "wrist roll preserves grip centre");
                        for (var axis : new Vector3f[]{new Vector3f(0, 1, 0), new Vector3f(0, 0, -1)}) {
                            near(item.transformDirection(new Vector3f(axis)), controller.transform(new Vector3f(axis)),
                                    "sword follows controller after the item layer's fixed rotation");
                        }
                    }
                }
            }
        }
        require(VrBodyFrame.wristAngles(new Quaternionf(), new Quaternionf(), new Quaternionf(0, 0, 0, 0), null)
                == null, "drop a wrist sample without a valid rotation");
    }

    private static void visibleForearmRollsAtFixedElbow() {
        var axis = new Vector3f(0f, -1f, 0f);
        var side = new Vector3f(1f, 0f, 0f);
        var f = new Vector3f(0.57f, 0.48f, -1.39f);
        var fore = new Quaternionf().rotationZYX(f.z, f.y, f.x);
        var rest = new Quaternionf().rotationZ(0.23f);
        for (float roll : new float[]{-1.57f, 0f, 0.75f, 1.57f}) {
            var twist = new Quaternionf().rotationAxis(roll, axis);
            var request = VrBodyFrame.localAngles(new Quaternionf(twist).mul(rest));
            var split = VrBodyFrame.splitPalmRotation(axis, f, request, rest);
            var a = split.forearm();
            var turned = new Quaternionf().rotationZYX(a.z, a.y, a.x);
            near(turned.transform(new Vector3f(axis)), fore.transform(new Vector3f(axis)), "elbow-to-grip link stays fixed");
            near(turned.transform(new Vector3f(side)), new Quaternionf(fore).mul(twist).transform(new Vector3f(side)),
                    "a mark on the visible fist follows controller roll");
            var w = split.wrist();
            near(new Quaternionf().rotationZYX(w.z, w.y, w.x).transform(new Vector3f(side)), rest.transform(new Vector3f(side)),
                    "pure axial roll resides in the forearm mesh");
        }
        // 06:28:50 and 06:29:44 local RightHand rotations include a bend and a twist.
        for (Vector3f w : new Vector3f[]{new Vector3f(-0.18762523f, -0.29396355f, 0.26065472f),
                new Vector3f(1.0217744f, 0.36360753f, -0.16334982f)}) {
            var split = VrBodyFrame.splitPalmRotation(axis, f, w, new Quaternionf());
            var a = split.forearm();
            var remaining = split.wrist();
            var turned = new Quaternionf().rotationZYX(a.z, a.y, a.x);
            near(turned.transform(new Vector3f(axis)), fore.transform(new Vector3f(axis)), "sampled roll preserves link");
            require(turned.transform(new Vector3f(side)).distance(fore.transform(new Vector3f(side))) > 0.1f,
                    "sampled wrist rotation visibly rolls the forearm");
            var grip = turned.rotateZYX(remaining.z, remaining.y, remaining.x);
            var expected = new Quaternionf(fore).rotateZYX(w.z, w.y, w.x);
            for (var dir : new Vector3f[]{axis, side}) {
                near(grip.transform(new Vector3f(dir)), expected.transform(new Vector3f(dir)),
                        "compound wrist rotation preserves the previously validated sword direction");
            }
        }
        require(VrBodyFrame.splitPalmRotation(axis, f, new Vector3f((float) Math.PI, 0, 0), new Quaternionf()) == null,
                "a pure 180 degree bend retains the original wrist solution");
    }

    private static void swordHandleRemainsInsidePalm() {
        Vector3f palm = new Vector3f(0.12f, 0.31f, 0.45f);
        Vector3f hilt = new Vector3f(3.5f / 16f, 3.5f / 16f, 0.5f);
        for (float hand : new float[]{-1f, 1f}) {
            var display = new Matrix4f().translation(hand * 0.02f, 0.25f, 0.03125f)
                    .rotateXYZ(0f, -hand * 1.5708f, hand * 0.95993f).scale(0.85f);
            var offset = VrBodyFrame.swordGripOffset(display);
            for (float roll : new float[]{-1.5f, 0f, 0.9f, 1.5f}) {
                var locator = new Matrix4f().translation(palm).rotateXYZ(1.23f, 0.42f, roll);
                var item = locator.translate(offset).translate(0f, -0.0625f, -0.1f)
                        .rotateX((float) (-Math.PI / 2)).mul(display).translate(-0.5f, -0.5f, -0.5f);
                near(item.transformPosition(new Vector3f(hilt)), palm, "rendered hilt remains at the palm through roll");
            }
        }
    }

    private static void renderedArmChainUsesBakedParents() {
        var bones = new java.util.ArrayList<GeoBone>();
        var baked = new java.util.ArrayList<BakedBone>();
        for (String name : new String[]{"RightArm", "RightForeArm", "RightHand", "RightHandLocator"}) {
            bones.add(new GeoBone(name, false, false, false, 0, 0, 0, 0, 0, 0));
            var b = new BakedBone();
            b.name = name;
            b.parentIdx = baked.size() - 1;
            baked.add(b);
        }
        var shuffled = java.util.List.of(bones.get(1), bones.get(0), bones.get(3), bones.get(2));
        require(ModernYsmBridge.boneChain(shuffled, baked, "RightHandLocator").equals(bones),
                "hand locator inherits forearm and shoulder when source parent names are empty");
        var cube = new com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel.BakedCube();
        baked.get(1).cubes.add(cube);
        require(ModernYsmBridge.integratedPalm(baked, "RightHand"), "visible forearm with empty hand and locator");
        baked.get(3).cubes.add(cube);
        require(!ModernYsmBridge.integratedPalm(baked, "RightHand"), "visible geometry below the wrist owns its own roll");
        baked.get(0).parentIdx = 2;
        require(ModernYsmBridge.boneChain(shuffled, baked, "RightHandLocator").isEmpty(),
                "ignore cyclic baked chain");
    }

    private static void chestPoseRejectsRemoteElbow() {
        // Deltas in world metres from the shoulder at 06:23:45. Uniform rotation/scale
        // does not affect the distance from the feasible elbow circle.
        Vector3f shoulder = new Vector3f();
        Vector3f elbow = new Vector3f(0, -0.262f, 0);
        Vector3f wrist = new Vector3f(0, -0.502f, 0);
        Vector3f hand = new Vector3f(-0.1351f, 0.0005f, 0.1452f);
        Vector3f sample = new Vector3f(0.2690f, -0.3684f, -0.0108f);
        var a = LyingLimbIk.solveArm(shoulder, elbow, wrist, hand, sample,
                new Quaternionf(), new Quaternionf(), new Quaternionf());
        require(a != null && !a.trackedPole(), "chest sample exceeds physical arm reach");
        Quaternionf u = new Quaternionf().rotationZYX(a.upper().z, a.upper().y, a.upper().x);
        Vector3f bentElbow = u.transform(new Vector3f(elbow));
        Vector3f solved = u.rotateZYX(a.lower().z, a.lower().y, a.lower().x)
                .transform(new Vector3f(wrist).sub(elbow)).add(bentElbow);
        near(solved, hand, "fallback bend preserves a reachable wrist target");
        require(LyingLimbIk.solveArm(shoulder, elbow, wrist, hand, bentElbow, new Quaternionf(),
                new Quaternionf(), new Quaternionf()).trackedPole(), "accept a reachable elbow sample");
    }

    private static void calibratedPartialReachUsesElbowConfidence() {
        // 00:28:03 capture. Body-local deltas from RightArm, in world metres at the uniform model scale.
        // Side +X is outward on this model's right. Mirror the replay for the left side as well.
        for (float side : new float[]{1f, -1f}) {
            Vector3f shoulder = new Vector3f(side * 0.15f, 0, 0);
            Vector3f upper = new Vector3f(0, -0.2623f, 0), fore = new Vector3f(0, -0.2403f, 0);
            Vector3f elbow = new Vector3f(shoulder).add(upper), wrist = new Vector3f(elbow).add(fore);
            Vector3f target = new Vector3f(shoulder).add(side * 0.02633f, 0.03844f, -0.46556f);
            Vector3f tracked = new Vector3f(shoulder).add(side * -0.05293f, -0.27555f, -0.17925f);
            var angles = LyingLimbIk.solveArm(shoulder, elbow, wrist, target, tracked,
                    new Quaternionf(), new Quaternionf(), new Quaternionf());
            require(angles != null && angles.trackerWeight() > 0 && angles.trackerWeight() < 0.5f,
                    "reduce the influence of the marginal half-reach elbow");
            Quaternionf q = new Quaternionf().rotateZYX(angles.upper().z, angles.upper().y, angles.upper().x);
            Vector3f actual = q.transform(new Vector3f(upper)).add(shoulder);
            Vector3f axis = new Vector3f(target).sub(shoulder).normalize();
            Vector3f radial = new Vector3f(actual).sub(shoulder);
            radial.fma(-radial.dot(axis), axis);
            require(side * radial.x > 0, "uncertain half-reach sample no longer pulls elbow inward");
            near(q.rotateZYX(angles.lower().z, angles.lower().y, angles.lower().x)
                    .transform(new Vector3f(fore)).add(actual), target, "replayed half-reach grip still reaches controller");

            // A genuinely inward elbow on the same feasible circle must still follow the tracker.
            var inward = new Vector3f(actual).fma(-2f, radial);
            angles = LyingLimbIk.solveArm(shoulder, elbow, wrist, target, inward,
                    new Quaternionf(), new Quaternionf(), new Quaternionf());
            require(angles != null && angles.trackerWeight() == 1f, "full influence for a physically consistent inward bend");
            near(q.identity().rotateZYX(angles.upper().z, angles.upper().y, angles.upper().x)
                    .transform(new Vector3f(upper)).add(shoulder), inward, "intended inward elbow preserved");

            // 00:27:28 capture. The hand was beyond full reach and the raw elbow far from the chain.
            var extended = new Vector3f(shoulder).add(side * -0.00251f, 0.18322f, -0.56503f);
            tracked.set(shoulder).add(side * -0.04483f, -0.29215f, -0.14486f);
            angles = LyingLimbIk.solveArm(shoulder, elbow, wrist, extended, tracked,
                    new Quaternionf(), new Quaternionf(), new Quaternionf());
            require(angles != null && angles.trackerWeight() == 0f, "out-of-reach capture still uses the fallback");
            q.identity().rotateZYX(angles.upper().z, angles.upper().y, angles.upper().x);
            actual = q.transform(new Vector3f(upper)).add(shoulder);
            var grip = q.rotateZYX(angles.lower().z, angles.lower().y, angles.lower().x)
                    .transform(new Vector3f(fore)).add(actual);
            near(grip, new Vector3f(extended).sub(shoulder).normalize(upper.length() + fore.length()).add(shoulder),
                    "full extension preserves both arm lengths and direction");
        }
    }

    private static void elbowsCanFlapWithAStationaryGrip() {
        // 01:09:44 hand/elbow positions relative to the right shoulder in body axes (world metres).
        // Tracker rotations were not logged on 0.3.79. Supply known rotations for a tuck/lift/return.
        for (float side : new float[]{1f, -1f}) {
            var shoulder = new Vector3f(side * 0.15f, 0, 0);
            var upper = new Vector3f(0, -0.2623f, 0);
            var fore = new Vector3f(0, -0.2403f, 0);
            var elbow = new Vector3f(shoulder).add(upper);
            var wrist = new Vector3f(elbow).add(fore);
            var offset = new Vector3f(side * 0.01505f, -0.01118f, -0.42295f);
            var target = new Vector3f(shoulder).add(offset);
            var misplaced = new Vector3f(shoulder).add(side * 0.17921f, -0.25131f, -0.04101f);
            var rest = new Quaternionf();
            var old = LyingLimbIk.solveArm(shoulder, elbow, wrist, target, misplaced, rest, rest, rest);
            require(old != null && old.trackerWeight() < 0.15f, "captured elbow position has little influence");

            var tDirection = new Vector3f(side, 0, 0).rotateY(0.7f);
            var tSensor = new Quaternionf().rotationXYZ(-0.52f, side * 0.81f, 1.34f);
            var axis = UpperArmAxis.sample(tSensor, tDirection);
            var fit = new WingspanFit(4);
            for (int i = 0; i < 4; i++) fit.add("base", 1.303, 1.635, side < 0 ? axis : null, side > 0 ? axis : null);
            require(Float.isFinite(fit.playerSize("base")) && fit.armAxis(side > 0) == null, "each arm calibrates independently");
            var fitted = fit.armAxis(side < 0);
            near(UpperArmAxis.worldDirection(tSensor, fitted), tDirection, "T pose removes arbitrary sensor mounting");

            var frame = VrBodyFrame.solve(1.1f, new Quaternionf().rotationXYZ(1.54f, -0.43f, 0.27f),
                    new Vector3f(), new Vector3f(), 0, 0f);
            var line = new Vector3f(offset).normalize();
            float d = offset.length(), a = upper.length(), b = fore.length();
            float along = (d*d + a*a - b*b) / (2*d);
            float height = (float) Math.sqrt(a*a - along*along);
            for (var bearing : new Vector3f[]{new Vector3f(0,-1,0), new Vector3f(side,0,0), new Vector3f(0,-1,0)}) {
                bearing.fma(-bearing.dot(line), line).normalize();
                var desired = new Vector3f(line).mul(along).fma(height, bearing);
                var world = frame.rotation().transform(new Vector3f(desired).mul(0.7f, 0.82f, 0.7f)).normalize();
                var sensor = new Quaternionf().rotationTo(tDirection, world).mul(tSensor);
                var measured = frame.toModelDirection(UpperArmAxis.worldDirection(sensor, fitted), 0.7f, 0.82f);
                var result = LyingLimbIk.solveArm(shoulder, elbow, wrist, target, misplaced, measured, rest, rest, rest);
                require(result != null && result.rotationWeight() == 1f, "bent arm follows the calibrated sensor bearing");
                var q = new Quaternionf().rotationZYX(result.upper().z, result.upper().y, result.upper().x);
                var actual = q.transform(new Vector3f(upper));
                near(actual, desired, "upper arm follows tuck, flap and return at a fixed wrist");
                near(q.rotateZYX(result.lower().z, result.lower().y, result.lower().x).transform(new Vector3f(fore))
                        .add(actual).add(shoulder), target, "chicken-wing movement retains grip");
            }
            var singular = LyingLimbIk.solveArm(shoulder, elbow, wrist, target, misplaced, line, rest, rest, rest);
            require(singular.rotationWeight() == 0f, "straight sensor bearing yields control to the previous solver");
            near(singular.upper(), old.upper(), "singular orientation preserves the established bend");
        }
        require(UpperArmAxis.worldDirection(new Quaternionf(0,0,0,0), new Vector3f(1,0,0)) == null,
                "invalid live rotation falls back");
        var unstable = new UpperArmAxis();
        unstable.add(new Vector3f(1,0,0));
        unstable.add(new Vector3f(-1,0,0));
        require(unstable.fitted(2) == null, "inconsistent T-pose directions do not define an arm axis");
    }

    private static void lyingArmsReachControllers() {
        for (float sign : new float[]{1f, -1f}) {
            Vector3f shoulder = new Vector3f(sign * 0.18f, 1.2f, 0f);
            Vector3f upperLink = new Vector3f(sign * 0.03f, -0.29f, 0.01f);
            Vector3f lowerLink = new Vector3f(0f, -0.25f, -0.02f);
            Quaternionf parent = new Quaternionf().rotationXYZ(0.15f, -0.24f, 0.1f);
            Quaternionf upperRest = new Quaternionf().rotationZ(sign * 0.31f);
            Quaternionf foreRest = new Quaternionf().rotationX(0.16f);
            Quaternionf rest = new Quaternionf(parent).mul(upperRest);
            Vector3f elbow = rest.transform(new Vector3f(upperLink)).add(shoulder);
            Vector3f wrist = rest.mul(foreRest).transform(new Vector3f(lowerLink)).add(elbow);
            Vector3f pole = new Vector3f(shoulder).add(sign * 0.23f, -0.1f, 0.03f);
            for (float roll : new float[]{0f, 1.42f}) {
                var frame = VrBodyFrame.solve(1.2f, new Quaternionf().rotationXYZ(1.56f, 0.35f, roll),
                        new Vector3f(0, 1.5f, 0), new Vector3f(-0.4f, 0.2f, 0.65f), 0, 0);
                for (float distance : new float[]{0.31f, 0.95f}) {
                    Vector3f dir = new Vector3f(-sign * 0.34f, 0.15f, -0.84f).normalize();
                    Vector3f target = new Vector3f(shoulder).fma(distance, dir);
                    Vector3f world = frame.toEntity(new Vector3f(target).mul(0.7f, 0.87f, 0.7f));
                    var a = LyingLimbIk.solveArm(shoulder, elbow, wrist, frame.toModel(world, 0.7f, 0.87f),
                            pole, parent, upperRest, foreRest);
                    require(a != null, "valid lying arm chain");
                    Quaternionf q = new Quaternionf(parent).rotateZYX(a.upper().z, a.upper().y, a.upper().x);
                    Vector3f actualElbow = q.transform(new Vector3f(upperLink)).add(shoulder);
                    Vector3f actualHand = q.rotateZYX(a.lower().z, a.lower().y, a.lower().x)
                            .transform(new Vector3f(lowerLink)).add(actualElbow);
                    near(actualHand, new Vector3f(shoulder).fma(Math.min(distance, upperLink.length() + lowerLink.length()), dir),
                            "hand reaches controller or full extension");
                    if (distance < 0.5f) {
                        Vector3f side = new Vector3f(actualElbow).sub(shoulder);
                        side.fma(-side.dot(dir), dir);
                        require(side.dot(new Vector3f(pole).sub(shoulder)) > 0f, "elbow bends toward tracker");
                    }
                }
            }
        }
    }

    private static void lyingLegsRetargetTrackedSegments() {
        var pelvisToHead = new Vector3f(0.845f, 0.077f, -0.153f); // 04:55:10 sample
        var straight = new Vector3f(1.65f, 0.05f, -0.25f);
        var bent = new Vector3f(1.42f, -0.14f, -0.29f);
        near(VrBodyFrame.lyingTorsoUp(pelvisToHead, straight, 1.1f), VrBodyFrame.lyingTorsoUp(pelvisToHead, bent, 1.1f),
                "drawing one foot in keeps the torso fixed");
        near(VrBodyFrame.lyingTorsoUp(null, straight, 1.1f), VrBodyFrame.worldToRender(straight, 1.1f).normalize(),
                "missing waist direction uses the feet reference");
        for (float side : new float[]{1f, -1f}) {
            var hip = new Vector3f(side * 0.12f, 0.9f, 0.02f);
            var upperLink = new Vector3f(side * 0.015f, -0.38f, -0.025f);
            var lowerLink = new Vector3f(0.01f, -0.36f, 0.02f);
            var parent = new Quaternionf().rotationYXZ(0.31f, 0.14f, -0.12f);
            var thigh = new Quaternionf().rotationX(0.13f);
            var shin = new Quaternionf().rotationZ(-0.08f);
            var leg = new Quaternionf(parent).mul(thigh);
            var knee = leg.transform(new Vector3f(upperLink)).add(hip);
            var ankle = leg.mul(shin).transform(new Vector3f(lowerLink)).add(knee);
            for (float roll : new float[]{0f, 1.4f}) {
                var frame = VrBodyFrame.solve(2.1f, new Quaternionf().rotationXYZ(1.55f, 0.05f, roll),
                        new Vector3f(0, 1.45f, 0), new Vector3f(0.2f, -0.15f, 0.4f), 0, 0);
                for (float bend : new float[]{0f, 0.95f}) {
                    var upAim = new Vector3f(side * 0.055f, -1f, -bend).normalize();
                    var lowAim = new Vector3f(side * 0.018f, -1f, bend).normalize();
                    var trackedKnee = new Vector3f(hip).fma(0.55f, upAim);
                    var trackedFoot = new Vector3f(trackedKnee).fma(0.50f, lowAim);
                    var shift = new Vector3f(-0.11f, 0.32f, 0.08f);
                    var kneeWorld = frame.toEntity(new Vector3f(trackedKnee).sub(shift).mul(0.7f, 0.85f, 0.7f));
                    var footWorld = frame.toEntity(new Vector3f(trackedFoot).sub(shift).mul(0.7f, 0.85f, 0.7f));
                    var a = LyingLimbIk.solveLeg(hip, knee, ankle, frame.toModel(footWorld, 0.7f, 0.85f).add(shift),
                            frame.toModel(kneeWorld, 0.7f, 0.85f).add(shift), parent, thigh, shin);
                    require(a != null && a.trackedPole(), "use the two measured leg directions");
                    var q = new Quaternionf(parent).rotateZYX(a.upper().z, a.upper().y, a.upper().x);
                    near(q.transform(new Vector3f(upperLink)), new Vector3f(upAim).mul(upperLink.length()),
                            "thigh tracks observed knee with model bone length");
                    near(q.rotateZYX(a.lower().z, a.lower().y, a.lower().x).transform(new Vector3f(lowerLink)),
                            new Vector3f(lowAim).mul(lowerLink.length()), "shin follows observed knee-to-foot direction");
                }
            }
            var target = new Vector3f(hip).add(0f, -0.52f, 0f);
            var estimated = LyingLimbIk.solveLeg(hip, knee, ankle, target, null, parent, thigh, shin);
            require(estimated != null && !estimated.trackedPole(), "no knee tracker uses foot-only IK");
            var q = new Quaternionf(parent).rotateZYX(estimated.upper().z, estimated.upper().y, estimated.upper().x);
            var solvedKnee = q.transform(new Vector3f(upperLink)).add(hip);
            require(solvedKnee.z < hip.z, "estimated knee bends forward");
            near(q.rotateZYX(estimated.lower().z, estimated.lower().y, estimated.lower().x).transform(new Vector3f(lowerLink))
                    .add(solvedKnee), target, "foot-only solution reaches the target");
            require(LyingLimbIk.solveLeg(hip, hip, ankle, target, knee, parent, thigh, shin) == null, "reject zero-length thigh");
        }
    }

    private static void headTurnsRelativeToLyingBody() {
        Quaternionf parent = new Quaternionf().rotationZ(0.24f);
        for (float roll : new float[]{0f, 1.2f}) {
            Quaternionf body = new Quaternionf().rotationYXZ(1.3f, 1.56f, roll);
            for (float turn : new float[]{0f, -0.9f, 0.9f, (float) Math.PI / 2, (float) -Math.PI / 2}) {
                Quaternionf hmd = new Quaternionf(body).mul(parent).rotateZYX(0.31f, turn, -0.2f);
                for (float trim : new float[]{0f, 0.12f}) {
                    Vector3f a = VrBodyFrame.headAngles(body, parent, hmd, trim, 0f, 0f);
                    Quaternionf actual = new Quaternionf(body).mul(parent).rotateZYX(a.z, a.y, a.x);
                    Quaternionf expected = new Quaternionf(hmd).rotateX(trim);
                    for (Vector3f axis : new Vector3f[]{new Vector3f(0, 0, -1), new Vector3f(0, 1, 0)}) {
                        near(actual.transform(new Vector3f(axis)), expected.transform(new Vector3f(axis)),
                                "rendered head follows HMD through supine and side-lying turns");
                    }
                }
            }
        }
        require(VrBodyFrame.headAngles(new Quaternionf(), null, new Quaternionf(0, 0, 0, 0),
                0f, 0f, 0f) == null, "invalid headset cannot produce a head override");
    }

    private static void lyingRollFollowsTheTorso() {
        for (float sign : new float[]{-1f, 1f}) {
            Vector3f axis = new Vector3f(sign, 0f, 0f);
            Vector3f feet = new Vector3f(0f, 0f, sign * 0.28f);
            for (Vector3f front : new Vector3f[]{new Vector3f(0, 1, 0), new Vector3f(0, -1, 0),
                    new Vector3f(0, 0, 1)}) {
                for (float yaw : new float[]{0f, 1.7f, 3.14f}) {
                    Vector3f localAxis = VrBodyFrame.worldToRender(axis, yaw);
                    Quaternionf q = VrBodyFrame.lyingOrientation(localAxis,
                            VrBodyFrame.worldToRender(front, yaw), VrBodyFrame.worldToRender(feet, yaw));
                    var frame = VrBodyFrame.solve(yaw, q, new Vector3f(), new Vector3f(), 0, 0f);
                    near(frame.rotation().transform(new Vector3f(0, 0, -1)), front, "chest follows waist facing");
                    near(frame.rotation().transform(new Vector3f(0, 1, 0)), axis, "roll preserves head-foot direction");
                }
            }
            near(VrBodyFrame.lyingOrientation(axis, axis, feet).transform(new Vector3f(0, 0, -1)),
                    new Vector3f(0, 1, 0), "collinear waist uses labelled feet");
            near(VrBodyFrame.lyingOrientation(axis, null, null).transform(new Vector3f(0, 0, -1)),
                    new Vector3f(0, 1, 0), "missing transverse inputs use supine fallback");
        }
    }

    private static void trackerAxisAndHeadRemainFixedWhenYawChanges() {
        // A prone player lies diagonally across the room, with the head off the entity origin.
        Vector3f headTarget = new Vector3f(0.72f, 0.31f, -0.84f);
        Vector3f worldAxis = new Vector3f(0.8f, 0.06f, -0.6f).normalize();
        Vector3f modelHead = new Vector3f(0.09f, 1.63f, -0.04f);
        Vector3f modelFoot = new Vector3f(modelHead).sub(0f, 1.47f, 0f);
        float[] yaws = {0f, 0.3f, (float) Math.PI / 2f, (float) Math.PI, 5.3f};
        float[] rolls = {0f, 0.7f, (float) Math.PI};

        for (float yaw : yaws) {
            Vector3f target = VrBodyFrame.worldToRender(headTarget, yaw);
            Vector3f localAxis = VrBodyFrame.worldToRender(worldAxis, yaw);
            Quaternionf aim = new Quaternionf().rotationTo(0f, 1f, 0f,
                    localAxis.x, localAxis.y, localAxis.z);
            for (float roll : rolls) {
                Quaternionf rotation = new Quaternionf().rotationAxis(roll, localAxis).mul(aim);
                for (int mode = 0; mode <= 1; mode++) {
                    var frame = VrBodyFrame.solve(yaw, rotation, modelHead, target, mode, 0f);
                    require(frame != null, "valid prone frame");
                    near(frame.toEntity(modelHead), headTarget, "head must hit HMD regardless of yaw/roll");
                    near(frame.toEntity(modelFoot), new Vector3f(headTarget).sub(new Vector3f(worldAxis).mul(1.47f)),
                            "feet must remain on the tracker axis; yaw must not reverse or rotate it again");
                }
            }
        }

        // Regression for the old extra X reflection: at bodyYaw=PI the render basis is identity.
        Vector3f right = new Vector3f(1f, 0f, 0f);
        near(VrBodyFrame.worldToRender(right, (float) Math.PI), right,
                "a target to the right must remain to the right");
    }

    private static void renderChainMatchesVerificationForEveryMode() {
        float[] storeHead = {-1.6f, 27f, 0.7f};
        float[] storeFoot = {2.4f, 1.4f, -1.9f};
        float scaleXZ = 0.65f;
        float scaleY = 0.93f;
        Vector3f head = VrBodyFrame.scaledPivot(storeHead, scaleXZ, scaleY);
        near(head, new Vector3f(0.065f, 1.569375f, 0.0284375f), "store-X and nonuniform scale conversion");
        Quaternionf prone = new Quaternionf().rotationXYZ(1.3f, -0.4f, 0.7f);

        for (int mode = 0; mode <= 3; mode++) {
            var frame = VrBodyFrame.solve(1.1f, prone, head, new Vector3f(0.4f, 0.2f, 0.8f), mode, 0.15f);
            require(frame != null, "valid diagnostic frame");
            for (float[] storePoint : new float[][]{storeHead, storeFoot, {0f, 0f, 0f}}) {
                // Operations performed by setupRotations, then YSM lift, scale, and bone pivot.
                Vector3f rendered = new Matrix4f().translation(frame.translation()).rotate(frame.rotation())
                        .translate(0f, 0.01f, 0f).scale(scaleXZ, scaleY, scaleXZ)
                        .transformPosition(new Vector3f(-storePoint[0] / 16f, storePoint[1] / 16f, storePoint[2] / 16f));
                Vector3f verified = frame.toEntity(VrBodyFrame.scaledPivot(storePoint, scaleXZ, scaleY));
                near(verified, rendered, "verification must equal actual render product in mode " + mode);
            }
        }
    }

    private static void diagnosticModesHaveExplicitSemantics() {
        float yaw = (float) Math.PI;
        Vector3f pivot = new Vector3f(0f, 1.6f, 0f);
        Vector3f target = new Vector3f(0.7f, 0.3f, -0.2f);
        Quaternionf rotation = new Quaternionf().rotationX((float) Math.PI / 2f);
        var rootAnchored = VrBodyFrame.solve(yaw, rotation, pivot, target, 0, 0.25f);
        var pivotAnchored = VrBodyFrame.solve(yaw, rotation, pivot, target, 1, 0.25f);
        near(rootAnchored.toEntity(pivot), new Vector3f(target).add(0f, 0.25f, 0f), "height trim is world-up");
        near(rootAnchored.toEntity(new Vector3f()), pivotAnchored.toEntity(new Vector3f()),
                "pivot and root formulations describe the same rigid transform");
        near(VrBodyFrame.solve(yaw, rotation, pivot, target, 2, 0.25f).translation(),
                new Vector3f(target).add(0f, 0.25f, 0f), "mode 2 uses the raw target as translation");
        near(VrBodyFrame.solve(yaw, rotation, pivot, target, 3, 0.25f).translation(),
                new Vector3f(0f, 0.4f, 0f), "mode 3 has a fixed translation");
    }

    private static void incomingVrScaleAndOffsetAreCancelled() {
        Vector3f head = new Vector3f(0.05f, 1.6f, 0.03f);
        Vector3f target = new Vector3f(0.7f, 0.25f, -0.9f);
        float yaw = 1.2f;
        var frame = VrBodyFrame.solve(yaw, new Quaternionf().rotationX(1.5f), head,
                VrBodyFrame.worldToRender(target, yaw), 0, 0f);
        Matrix4f camera = new Matrix4f().rotateX(0.3f).rotateY(-0.8f);
        Vector3f entity = new Vector3f(3f, 2f, -4f);
        for (float scale : new float[]{0.5f, 1f, 2.7f}) {
            for (float offsetY : new float[]{0f, -0.125f, -0.3375f}) {
                // Dispatcher offset precedes Vivecraft scale. Mirror/eye passes differ.
                Matrix4f rendered = new Matrix4f(camera).translate(entity).translate(0f, offsetY, 0f)
                        .scale(scale);
                Vector3f incoming = rendered.getScale(new Vector3f());
                rendered.scale(1f / incoming.x, 1f / incoming.y, 1f / incoming.z)
                        .translate(0f, -offsetY, 0f).translate(frame.translation()).rotate(frame.rotation())
                        .translate(0f, VrBodyFrame.MODEL_LIFT, 0f);
                Vector3f renderedWorld = new Matrix4f(camera).invert()
                        .transformPosition(rendered.transformPosition(new Vector3f(head)));
                near(renderedWorld, new Vector3f(entity).add(target),
                        "head target must survive camera rotation, VR scale, and per-pass offset");
            }
        }
    }

    private static void rigidIsolationKeepsOnlyScale() {
        PoseOverrideStore store = new PoseOverrideStore();
        store.setScaleOnly(1, 0.7f, 0.8f, 0.9f);
        store.setPositionOnly(1, 4f, 5f, 6f); // Profile offset shares a root with model scale.
        store.setRotation(2, 0.4f, 0.5f, 0.6f);
        store.setPositionOnly(3, 1f, 2f, 3f);
        store.clearAllButScaleOnly();
        require(store.overrides().size() == 1, "rigid isolation removes limb and position overrides");
        var root = store.get(1);
        require(root.sx() == 0.7f && root.sy() == 0.8f && root.sz() == 0.9f,
                "forced model scale survives isolation");
        require(root.px() == 0f && root.py() == 0f && root.pz() == 0f
                        && !store.isPositionOnly(1) && store.isScaleOnly(1),
                "combined scale/position root must no longer submit position");
    }

    private static void snapshotsCannotBeChangedByCallers() {
        Quaternionf rotation = new Quaternionf().rotationX(0.9f);
        Vector3f pivot = new Vector3f(0.1f, 1.5f, 0.2f);
        Vector3f target = new Vector3f(0.3f, 0.4f, 0.5f);
        var frame = VrBodyFrame.solve(0.6f, rotation, pivot, target, 0, 0f);
        Vector3f sample = new Vector3f(0.2f, 0.8f, -0.1f);
        Vector3f expected = frame.toEntity(sample);
        rotation.identity();
        pivot.zero();
        target.zero();
        frame.translation().set(100f);
        frame.rotation().identity();
        frame.setupMatrix().zero();
        near(frame.toEntity(sample), expected, "input and accessor mutations must not change the snapshot");
        near(sample, new Vector3f(0.2f, 0.8f, -0.1f), "verification must not mutate the supplied pivot");
        VrBodyFrame.set(frame);
        require(VrBodyFrame.get() == frame, "published snapshot is shared by rendering and verification");
        VrBodyFrame.clear();
        require(VrBodyFrame.get() == null, "clearing disables the body frame");
        near(frame.toEntity(sample), expected, "clearing must not mutate an in-flight snapshot");
    }

    private static void invalidFramesAreRejected() {
        Vector3f pivot = new Vector3f(0f, 1.5f, 0f);
        Vector3f target = new Vector3f(0.4f, 0.3f, 0.2f);
        require(VrBodyFrame.solve(Float.NaN, new Quaternionf(), pivot, target, 0, 0f) == null, "NaN yaw rejected");
        require(VrBodyFrame.solve(0f, new Quaternionf(0f, 0f, 0f, 0f), pivot, target, 0, 0f) == null,
                "zero-length orientation rejected");
        require(VrBodyFrame.solve(0f, new Quaternionf(), new Vector3f(Float.POSITIVE_INFINITY, 0f, 0f), target, 0, 0f) == null,
                "infinite pivot rejected");
        require(VrBodyFrame.solve(0f, new Quaternionf(), pivot, new Vector3f(Float.NaN, 0f, 0f), 0, 0f) == null,
                "NaN target rejected");
        require(VrBodyFrame.solve(0f, new Quaternionf(), pivot, target, 0, Float.POSITIVE_INFINITY) == null,
                "infinite trim rejected");
    }

    private static void near(Vector3fc actual, Vector3fc expected, String message) {
        require(new Vector3f(actual).distance(expected) <= EPSILON,
                message + ": expected " + expected + ", got " + actual);
    }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
