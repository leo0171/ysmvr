package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;

/** Matches a world entity pass to the local YSM mesh draw when a standing verify is requested. */
public final class StandingVerification {
    private static LocalPlayer pending;
    private static boolean pendingTraceOnly;
    private static int ticksLeft;
    private static PoseStack worldStack;
    private static final Matrix4f inverseView = new Matrix4f();
    private static Vec3 camera;
    private static LocalPlayer tracePlayer;
    private static String traceModel;
    private static long traceStart, traceUntil, nextSample;
    private static int traceSamples;
    private static long lastDraw, maxDrawGap;

    private StandingVerification() {}

    static void request(LocalPlayer player) {
        request(player, false);
    }

    private static void request(LocalPlayer player, boolean traceOnly) {
        pending = player;
        pendingTraceOnly = traceOnly;
        ticksLeft = 10;
        worldStack = null;
    }

    static boolean startSquatTrace(LocalPlayer player, int seconds) {
        var bridge = ActiveBridge.get();
        if (player == null || bridge == null || VrBodyConfig.trackingMode != 5 || !FullBodyCalibration.valid()) return false;
        if (tracePlayer != null) finishSquatTrace("restarted");
        tracePlayer = player;
        traceModel = ModelProfileStore.currentKey(player, bridge);
        traceStart = System.nanoTime();
        nextSample = traceStart + 100_000_000L;
        traceUntil = traceStart + java.util.concurrent.TimeUnit.SECONDS.toNanos(seconds);
        traceSamples = 0;
        lastDraw = maxDrawGap = 0;
        YsmVrMod.LOGGER.info("[ysmvr][verify] squatTrace begin model={} seconds={}", traceModel, seconds);
        if (pending == null) request(player, true);
        return true;
    }

    static int stopSquatTrace() {
        return tracePlayer == null ? -1 : finishSquatTrace("manual");
    }

    private static int finishSquatTrace(String reason) {
        YsmVrMod.LOGGER.info("[ysmvr][verify] squatTrace end samples={} reason={} elapsedMs={}",
                traceSamples, reason, (System.nanoTime() - traceStart) / 1_000_000L);
        tracePlayer = null;
        traceModel = null;
        if (pendingTraceOnly) {
            pending = null;
            pendingTraceOnly = false;
        }
        return traceSamples;
    }

    static void tick() {
        if (tracePlayer != null) {
            long now = System.nanoTime();
            var bridge = ActiveBridge.get();
            if (tracePlayer != Minecraft.getInstance().player || bridge == null
                    || VrBodyConfig.trackingMode != 5 || !FullBodyCalibration.valid()
                    || !java.util.Objects.equals(traceModel, ModelProfileStore.currentKey(tracePlayer, bridge))) {
                finishSquatTrace("interrupted");
            } else if (now >= traceUntil) {
                var player = tracePlayer;
                int samples = finishSquatTrace("elapsed");
                player.displayClientMessage(net.minecraft.network.chat.Component.literal(tr("ysmvr.verify.squat_capture_finished_samples") + samples + tr("ysmvr.verify.count_suffix")), false);
            } else if (pending == null && now >= nextSample) {
                request(tracePlayer, true);
                nextSample = now + 100_000_000L;
            }
        }
        if (pending != null && (--ticksLeft <= 0 || pending != Minecraft.getInstance().player)) {
            YsmVrMod.LOGGER.info("[ysmvr][verify] standingGeometry unavailable (no matching local standing world draw)");
            pending = null;
            pendingTraceOnly = false;
            worldStack = null;
        }
    }

    public static void beginWorldEntity(Entity entity, double x, double y, double z, PoseStack stack) {
        if (pending != entity && !StandingGround.tracks(entity)) return;
        inverseView.set(stack.last().pose()).invert();
        camera = new Vec3(x, y, z);
        worldStack = stack;
    }

    public static void endWorldEntity(Entity entity) {
        if (pending == entity || StandingGround.tracks(entity)) worldStack = null;
    }

    public static void sampleDraw(Entity entity, PoseStack stack, float partialTick) {
        if (!(entity instanceof LocalPlayer player) || (entity != pending && !StandingGround.tracks(entity)) || stack != worldStack
                || VrBodyFrame.get() != null || VrBodyConfig.trackingMode != 5 || !FullBodyCalibration.valid()) return;
        var toWorld = new Matrix4f(inverseView).mul(stack.last().pose());
        StandingGround.draw(player, stack, toWorld, camera, partialTick);
        if (player == tracePlayer) {
            long now = System.nanoTime();
            if (lastDraw != 0) maxDrawGap = Math.max(maxDrawGap, now - lastDraw);
            lastDraw = now;
        }
        if (player != pending) return;
        var bridge = ActiveBridge.get();
        if (bridge == null) return;
        boolean traceOnly = pendingTraceOnly;
        pending = null;
        pendingTraceOnly = false;
        worldStack = null;
        var nativeEye = LyingEyeView.nativeCenter(VrViewHook.currentRenderData());
        var heads = VrBindings.get(VRBodyPart.HEAD);
        String head = heads == null || heads.isEmpty() ? "Head" : heads.get(0).boneName;
        var modelEye = worldPoint(toWorld, camera, bridge.getDrawnEyeViewPosition(player, head, ModelProfileStore.eyeDepth(player, bridge)));
        double floor = player.getPosition(partialTick).y;
        var pose = VRClientAPI.instance().getWorldRenderPose();
        var waist = pose == null || !VRBodyPart.WAIST.availableInMode(pose.getFBTMode()) ? null : pose.getBodyPartData(VRBodyPart.WAIST);
        boolean tracing = player == tracePlayer;
        if (tracing) {
            traceSamples++;
            YsmVrMod.LOGGER.info("[ysmvr][verify] squatSupport sample={} left={} right={} maxModelDrawGapMs={}",
                    traceSamples, StandingGround.support(true), StandingGround.support(false), maxDrawGap / 1_000_000.0);
            maxDrawGap = 0;
        }
        float worldScale = VRClientAPI.instance().getWorldScale();
        YsmVrMod.LOGGER.info("[ysmvr][verify] standingEyes modelEye={} nativeEye={} modelMinusNativeY={} entityFeetY={} onGround={} eyeLoweringM={} trackedWaistAboveFeetM={} squatSample={} elapsedMs={} calibratedWaistAboveFeetM={}",
                modelEye, nativeEye, modelEye == null || nativeEye == null ? null : modelEye.y - nativeEye.y, floor,
                player.onGround(), StandingGround.eyeLowering(), waist == null || waist.getPos() == null ? null : waist.getPos().y - floor,
                tracing ? traceSamples : 0, tracing ? (System.nanoTime() - traceStart) / 1_000_000L : null,
                FullBodyCalibration.standingWaistAboveFeet(worldScale));
        if (pose != null && !traceOnly) {
            var left = logArm(player, bridge, pose, toWorld, true, modelEye, nativeEye);
            var right = logArm(player, bridge, pose, toWorld, false, modelEye, nativeEye);
            if (left != null && right != null) {
                YsmVrMod.LOGGER.info("[ysmvr][verify] standingSpan shoulderSpanM={} modelGripSpanM={} controllerSpanM={}",
                        left.shoulder.distanceTo(right.shoulder), left.grip.distanceTo(right.grip),
                        left.controller.distanceTo(right.controller));
            }
        }
        String model = ModelProfileStore.currentKey(player, bridge);
        for (var part : new VRBodyPart[]{VRBodyPart.LEFT_FOOT, VRBodyPart.RIGHT_FOOT}) {
            boolean left = part == VRBodyPart.LEFT_FOOT;
            var chain = VivecraftPoseTracker.lyingLegChain(player, bridge, left);
            var sole = chain == null ? null : bridge.getDrawnSolePositions(player, chain.foot());
            var toe = sole == null ? null : worldPoint(toWorld, camera, sole[0]);
            var heel = sole == null ? null : worldPoint(toWorld, camera, sole[1]);
            var data = pose == null || !part.availableInMode(pose.getFBTMode()) ? null : pose.getBodyPartData(part);
            var normal = data == null ? null : FullBodyCalibration.soleNormal(player, model, left, data.getRotation());
            var hip = chain == null ? null : worldPoint(toWorld, camera, bridge.getDrawnPivotPosition(player, chain.thigh()));
            var ankle = chain == null ? null : worldPoint(toWorld, camera, bridge.getDrawnPivotPosition(player, chain.foot()));
            var knee = chain == null ? null : worldPoint(toWorld, camera, bridge.getDrawnPivotPosition(player, chain.shin()));
            var flexion = kneeFlexion(hip, knee, ankle);
            var kneePart = left ? VRBodyPart.LEFT_KNEE : VRBodyPart.RIGHT_KNEE;
            var kneeData = pose == null || !kneePart.availableInMode(pose.getFBTMode()) ? null : pose.getBodyPartData(kneePart);
            double measured = data == null || data.getPos() == null ? Double.NaN : data.getPos().y - floor;
            YsmVrMod.LOGGER.info("[ysmvr][verify] standingSole part={} forefootAboveFeetM={} heelAboveFeetM={} heelMinusForefootM={} trackedNormal={} virtualFootAboveFeetM={} groundShiftM={} kneeFlexDeg={} hipAboveFeetM={} contactHeightM={} soleLevelWeight={} drawnAnkle={} virtualFoot={} drawnHip={} drawnKnee={} virtualKnee={} modelFront={}",
                    part, toe == null ? null : toe.y - floor, heel == null ? null : heel.y - floor,
                    toe == null || heel == null ? null : heel.y - toe.y, normal,
                    Double.isFinite(measured) ? measured : null, StandingGround.shift(), flexion,
                    hip == null ? null : hip.y - floor, StandingGround.contactHeight(measured),
                    StandingGround.soleLevelWeight(measured, worldScale), ankle, data == null ? null : data.getPos(),
                    hip, knee, kneeData == null ? null : kneeData.getPos(), toWorld.transformDirection(0, 0, -1, new org.joml.Vector3f()).normalize());
        }
    }

    // A straight chain measures zero degrees, independent of the model's orientation.
    static Double kneeFlexion(Vec3 hip, Vec3 knee, Vec3 ankle) {
        if (hip == null || knee == null || ankle == null) return null;
        Vec3 upper = knee.subtract(hip), lower = ankle.subtract(knee);
        double lengths = upper.length() * lower.length();
        if (!Double.isFinite(lengths) || lengths < 1e-8) return null;
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, upper.dot(lower) / lengths))));
    }

    private record Arm(Vec3 shoulder, Vec3 grip, Vec3 controller) {}

    private static Arm logArm(LocalPlayer player, Bridge bridge, VRPose pose, Matrix4f toWorld, boolean left,
                              Vec3 modelEye, Vec3 nativeEye) {
        VRBodyPart binding = left ? VRBodyPart.OFF_HAND : VRBodyPart.MAIN_HAND;
        VRBodyPart device = (left == pose.isLeftHanded()) ? VRBodyPart.MAIN_HAND : VRBodyPart.OFF_HAND;
        var hand = pose.getBodyPartData(device);
        var chain = VivecraftPoseTracker.armChain(player, bridge, binding);
        String side = left ? "left" : "right";
        if (chain == null || hand == null || hand.getPos() == null) {
            YsmVrMod.LOGGER.info("[ysmvr][verify] standingArm side={} chain={} device={} sample=unavailable", side, chain, device);
            return null;
        }
        Vec3 shoulder = worldPoint(toWorld, camera, bridge.getDrawnPivotPosition(player, chain.upper()));
        Vec3 elbow = worldPoint(toWorld, camera, bridge.getDrawnPivotPosition(player, chain.fore()));
        Vec3 grip = worldPoint(toWorld, camera, bridge.getDrawnPivotPosition(player, chain.wrist()));
        if (shoulder == null || elbow == null || grip == null) {
            YsmVrMod.LOGGER.info("[ysmvr][verify] standingArm side={} chain={} sample=missingDrawnPivot", side, chain);
            return null;
        }
        Vec3 controller = hand.getPos();
        double length = shoulder.distanceTo(elbow) + elbow.distanceTo(grip);
        Double eyeShift = nativeEye == null || modelEye == null ? null : nativeEye.y - modelEye.y;
        // Negative spare reach means the target is outside the two-link arm's reach.
        YsmVrMod.LOGGER.info("[ysmvr][verify] standingArm side={} device={} chain={} shoulder={} elbow={} grip={} controller={} gripMinusController={} armLengthM={} spareReachM={} spareReachAtEyeHeightM={}",
                side, device, chain, shoulder, elbow, grip, controller, grip.subtract(controller), length,
                length - shoulder.distanceTo(controller),
                eyeShift == null ? null : length - shoulder.add(0, eyeShift, 0).distanceTo(controller));
        return new Arm(shoulder, grip, controller);
    }

    static Vec3 worldPoint(Matrix4f modelToCameraRelativeWorld, Vec3 camera, float[] point) {
        if (point == null) return null;
        var relative = modelToCameraRelativeWorld.transformPosition(VrBodyFrame.scaledPivot(point, 1, 1));
        return relative.isFinite() ? camera.add(new Vec3(relative)) : null;
    }
}
