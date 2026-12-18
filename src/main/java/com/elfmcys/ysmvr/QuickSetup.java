package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;

import java.io.IOException;

/** Client only. Opening this screen never applies a tracking layout or clears calibration. */
final class QuickSetup {
    private static final QuickSetupState.FirstRun first = new QuickSetupState.FirstRun();
    private static boolean pending;

    static void initialize() {
        try {
            pending = QuickSetupState.pending(FMLPaths.CONFIGDIR.get());
        } catch (IOException e) {
            YsmVrMod.LOGGER.warn("[ysmvr] 无法读取首次设置状态，仍可手动打开快速设置", e);
        }
    }

    static void onLogout() {
        first.resetDelay();
    }

    static void tick(Minecraft mc, Bridge bridge) {
        if (!pending || first.offered()) return;
        var player = mc.player;
        boolean free = player != null && player.isAlive() && !player.isSleeping() && mc.level != null
                && mc.screen == null && mc.getOverlay() == null && mc.getCameraEntity() == player
                && !VrCalibration.isPending() && !VrCalibration.isCapturing() && !VrSimulator.isEnabled()
                && bridge.isModelLoaded(player);
        if (first.tick(free, free && Detection.hasHeadset())) open(mc, true);
    }

    static void open(Minecraft mc, boolean automatic) {
        if (mc.player == null) return;
        var bridge = ActiveBridge.get();
        if (bridge == null || !ModList.get().isLoaded("vivecraft")) {
            mc.player.displayClientMessage(Component.literal(tr("ysmvr.quick.quick_setup_needs_vivecraft_and_a_supported")), false);
            return;
        }
        String key = ModelProfileStore.currentKey(mc.player, bridge);
        var state = new QuickSetupState(VrBodyConfig.trackingMode, ModelProfileStore.getByKey(key).headsetHandsOnly,
                Detection.read(), automatic);
        first.dismiss();
        mc.setScreen(new QuickSetupScreen(key, state));
    }

    static boolean supportsArms(LocalPlayer player) {
        return ModList.get().isLoaded("yes_steve_model") && DetachedHands.supported(player);
    }

    static void configured() {
        if (!pending) return;
        first.dismiss();
        try {
            QuickSetupState.complete(FMLPaths.CONFIGDIR.get());
            pending = false;
        } catch (IOException e) {
            YsmVrMod.LOGGER.warn("[ysmvr] 无法保存快速设置完成标记", e);
        }
    }

    static void apply(Minecraft mc, String key, QuickSetupState state) {
        var player = mc.player;
        var bridge = ActiveBridge.get();
        if (player == null || bridge == null) return;
        if (!key.equals(ModelProfileStore.currentKey(player, bridge)) || VrBodyConfig.trackingMode != state.originalMode) {
            player.displayClientMessage(Component.literal(tr("ysmvr.quick.model_or_mode_changed_confirm_setup_again")), false);
            open(mc, false);
            return;
        }
        // Stay out of bindings entirely when only the first-person display was edited.
        if (state.selected != state.originalMode) {
            VrBodyConfig.setTrackingMode(state.selected);
            VrBindings.setManualMode(state.selected >= 2 ? VrBindings.Mode.EXTENDED : VrBindings.Mode.SIMPLE);
        }
        ModelProfileStore.getByKey(key).headsetHandsOnly = state.detached;
        ModelProfileStore.saveCurrentBodyConfig(player, bridge);
        configured();
        mc.setScreen(null);
        boolean fallback = state.detached && !supportsArms(player);
        String arms = fallback ? tr("ysmvr.quick.no_hand_meshes_showing_full_body") : state.detached ? tr("ysmvr.quick.free_forearms") : tr("ysmvr.quick.attached_arms");
        player.displayClientMessage(Component.literal(tr("ysmvr.quick.ysmvr_mode") + state.selected + "  ·  " + arms), false);
        YsmVrMod.LOGGER.info("[ysmvr] quickSetup model={} mode={} detected={} detached={} fallback={}",
                key, state.selected, state.recommendation, state.detached, fallback);
    }

    /** Keep the optional Vivecraft API isolated from main-menu and non-VR class loading. */
    static final class Detection {
        private static boolean valid(VRPose pose, VRBodyPart part) {
            if (!part.availableInMode(pose.getFBTMode())) return false;
            var point = pose.getBodyPartData(part);
            if (point == null) return false;
            var pos = point.getPos();
            var rot = point.getRotation();
            return pos != null && Double.isFinite(pos.lengthSqr()) && rot != null
                    && Float.isFinite(rot.lengthSquared()) && rot.lengthSquared() > 1e-8f;
        }

        static boolean hasHeadset() {
            try {
                var api = VRClientAPI.instance();
                if (api == null || !api.isVRActive()) return false;
                var pose = api.getLatestRoomPose();
                return pose != null && valid(pose, VRBodyPart.HEAD);
            } catch (RuntimeException | LinkageError ignored) {
                return false;
            }
        }

        static int read() {
            try {
                var api = VRClientAPI.instance();
                if (api == null || !api.isVRActive()) return QuickSetupState.NO_VR;
                var pose = api.getLatestRoomPose();
                if (pose == null || pose.getFBTMode() == null) return QuickSetupState.WAITING;
                boolean base = valid(pose, VRBodyPart.HEAD) && valid(pose, VRBodyPart.MAIN_HAND)
                        && valid(pose, VRBodyPart.OFF_HAND);
                boolean lower = valid(pose, VRBodyPart.WAIST) && valid(pose, VRBodyPart.LEFT_FOOT)
                        && valid(pose, VRBodyPart.RIGHT_FOOT);
                boolean knees = valid(pose, VRBodyPart.LEFT_KNEE) && valid(pose, VRBodyPart.RIGHT_KNEE);
                boolean elbows = valid(pose, VRBodyPart.LEFT_ELBOW) && valid(pose, VRBodyPart.RIGHT_ELBOW);
                return QuickSetupState.recommend(base, lower, knees, elbows);
            } catch (RuntimeException | LinkageError ignored) {
                return QuickSetupState.WAITING;
            }
        }
    }
}
