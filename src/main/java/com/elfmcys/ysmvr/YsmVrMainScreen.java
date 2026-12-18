package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * v0.2.55 总设置 GUI：VRChat 风格深色面板 + 分类/滚轮 + 自绘按钮。
 * 打开：YSM 轮盘动作 GUI 左下角按钮 / key.ysmvr.open_main / /ysmvr main。
 */
@OnlyIn(Dist.CLIENT)
public final class YsmVrMainScreen extends Screen {

    private static final int PANEL_W = 320;
    private static final int W = 145;
    private static final int H = 16;
    private static final int GAP = 2;
    private static final int ACCENT = 0xFF3FB6FF;
    private static final int ACCENT_DIM = 0xFF24516E;
    private static final int BG = 0xE0101118;
    private static final int PANEL = 0xE01A1D26;
    private static final int BORDER = 0xFF3FB6FF;
    private static final int TEXT = 0xFFF2F5F8;
    private static final int TEXT_DIM = 0xFF9AA4B2;
    private static final int OFF = 0xFF3A3F4B;

    private final String[] CATEGORIES = {tr("ysmvr.main.general"), tr("ysmvr.main.pause"), tr("ysmvr.main.arms"), tr("ysmvr.main.menus"), tr("ysmvr.main.debug")};
    private final String[] TRACK_MODES = {tr("ysmvr.main.simple_no_fbt"), tr("ysmvr.main.basic_waist_feet"), tr("ysmvr.main.legs_only_no_hands"), tr("ysmvr.main.vivecraft_fbt"), tr("ysmvr.main.tentacles_secret"), tr("ysmvr.main.full_body_t_pose_test")};

    private int category;

    private record ToggleDef(String label, Supplier<Boolean> getter, Consumer<Boolean> setter) {
    }

    private record ScreenDef(String label, Supplier<Screen> screen) {
    }

    private final List<ToggleDef> BASE_TOGGLES = List.of(
            new ToggleDef(tr("ysmvr.main.hide_head"), () -> VrBodyConfig.hideHeadEnabled, VrBodyConfig::setHideHeadEnabled),
            new ToggleDef(tr("ysmvr.main.extend_reach"), () -> VrBodyConfig.armReachExtension, VrBodyConfig::setArmReachExtension),
            new ToggleDef(tr("ysmvr.main.hide_on_sneak_move"), () -> VrBodyConfig.hideModelSneakMoving, VrBodyConfig::setHideModelSneakMoving),
            new ToggleDef(tr("ysmvr.main.hide_on_sneak"), () -> VrBodyConfig.hideModelWhenSneaking, VrBodyConfig::setHideModelWhenSneaking),
            new ToggleDef(tr("ysmvr.main.hide_in_creative_flight"), () -> VrBodyConfig.hideModelCreativeFlying, VrBodyConfig::setHideModelCreativeFlying),
            new ToggleDef(tr("ysmvr.main.hide_on_glide"), () -> VrBodyConfig.hideModelElytraFlying, VrBodyConfig::setHideModelElytraFlying),
            new ToggleDef(tr("ysmvr.main.lying_poses"), () -> VrBodyConfig.fullBodyLyingMode, VrBodyConfig::setFullBodyLyingMode),
            new ToggleDef(tr("ysmvr.main.hotbar_on_top"), () -> VrBodyConfig.hotbarOverModel, VrBodyConfig::setHotbarOverModel),
            new ToggleDef(tr("ysmvr.main.copy_vanilla_pose"), () -> VrBodyConfig.vanillaCopyEnabled, VrBodyConfig::setVanillaCopyEnabled),
            new ToggleDef(tr("ysmvr.main.freeze_animations"), () -> VrBodyConfig.freezeModelAnimations, VrBodyConfig::setFreezeModelAnimations),
            new ToggleDef(tr("ysmvr.main.stop_body_animation"), () -> VrBodyConfig.fullBodyStopAnimations, VrBodyConfig::setFullBodyStopAnimations),
            new ToggleDef(tr("ysmvr.main.move_animation"), () -> VrBodyConfig.moveAnimationEnabled, VrBodyConfig::setMoveAnimationEnabled),
            new ToggleDef(tr("ysmvr.main.attack_animation"), () -> VrBodyConfig.attackAnimationEnabled, VrBodyConfig::setAttackAnimationEnabled),
            new ToggleDef(tr("ysmvr.main.hide_held_vr_item"), () -> VrBodyConfig.hideVrHeldItem, VrBodyConfig::setHideVrHeldItem),
            new ToggleDef(tr("ysmvr.main.hide_held_ysm_item"), () -> VrBodyConfig.hideYsmHeldItem, VrBodyConfig::setHideYsmHeldItem)
    );

    private final List<ToggleDef> PAUSE_TOGGLES = List.of(
            new ToggleDef(tr("ysmvr.main.torso_on_move"), () -> VrBodyConfig.pauseUpperBodyOnMove, VrBodyConfig::setPauseUpperBodyOnMove),
            new ToggleDef(tr("ysmvr.main.torso_with_item"), () -> VrBodyConfig.pauseUpperBodyOnHold, VrBodyConfig::setPauseUpperBodyOnHold),
            new ToggleDef(tr("ysmvr.main.lower_y_with_item"), () -> VrBodyConfig.pauseLowerBodyOnHold, VrBodyConfig::setPauseLowerBodyOnHold),
            new ToggleDef(tr("ysmvr.main.pause_tacz_hands"), () -> VrBodyConfig.pauseTaczHandAnimations, VrBodyConfig::setPauseTaczHandAnimations),
            new ToggleDef(tr("ysmvr.main.pause_tacz_reload"), () -> VrBodyConfig.pauseTaczReload, VrBodyConfig::setPauseTaczReload),
            new ToggleDef(tr("ysmvr.main.pause_tacz_inspect"), () -> VrBodyConfig.pauseTaczInspect, VrBodyConfig::setPauseTaczInspect),
            new ToggleDef(tr("ysmvr.main.pause_tacz_aim"), () -> VrBodyConfig.pauseTaczAim, VrBodyConfig::setPauseTaczAim),
            new ToggleDef(tr("ysmvr.main.hide_ysm_hands_in_vr"), () -> VrBodyConfig.hideYsmFirstPersonArms, VrBodyConfig::setHideYsmFirstPersonArms),
            new ToggleDef(tr("ysmvr.main.stop_arms_with_item"), () -> VrBodyConfig.cancelArmAnimation, VrBodyConfig::setCancelArmAnimation)
    );

    private final List<ToggleDef> ARM_TOGGLES = List.of(
            new ToggleDef(tr("ysmvr.main.track_hands"), () -> VrBodyConfig.handPositionTracking, VrBodyConfig::setHandPositionTracking),
            new ToggleDef(tr("ysmvr.main.align_held_items"), () -> VrBodyConfig.handItemAlign, VrBodyConfig::setHandItemAlign),
            new ToggleDef(tr("ysmvr.main.standing_target"), () -> VrBodyConfig.calibrationStandingPose, VrBodyConfig::setCalibrationStandingPose),
            new ToggleDef(tr("ysmvr.main.direct_arms_after_t"), () -> VrBodyConfig.armDirectRotation, VrBodyConfig::setArmDirectRotation),
            new ToggleDef(tr("ysmvr.main.flip_direct_elbows"), () -> VrBodyConfig.armDirectPoleFlip, VrBodyConfig::setArmDirectPoleFlip),
            new ToggleDef(tr("ysmvr.main.fbt_root_position"), () -> VrBodyConfig.fullBodyRootPosition, VrBodyConfig::setFullBodyRootPosition),
            new ToggleDef(tr("ysmvr.main.fbt_root_rotation"), () -> VrBodyConfig.fullBodyRootRotation, VrBodyConfig::setFullBodyRootRotation)
    );

    private final List<ToggleDef> DEBUG_TOGGLES = List.of(
            new ToggleDef(tr("ysmvr.main.match_height"), () -> VrBodyConfig.scaleEnabled, VrBodyConfig::setScaleEnabled),
            new ToggleDef(tr("ysmvr.main.head_follows_hmd"), () -> VrBodyConfig.faceTrackingEnabled, VrBodyConfig::setFaceTrackingEnabled),
            new ToggleDef(tr("ysmvr.main.debug_log"), () -> VrBodyConfig.debugLog, VrBodyConfig::setDebugLog),
            new ToggleDef(tr("ysmvr.main.track_hands"), () -> VrBodyConfig.handPositionTracking, VrBodyConfig::setHandPositionTracking)
    );

    private final List<ScreenDef> SCREEN_BUTTONS = List.of(
            new ScreenDef(tr("ysmvr.main.bone_bindings"), () -> new VrBindScreen(false)),
            new ScreenDef(tr("ysmvr.main.size_settings"), () -> new VrBindScreen(true)),
            new ScreenDef(tr("ysmvr.main.fine_tune_arms"), ArmTuneScreen::new),
            new ScreenDef(tr("ysmvr.main.fit_this_model"), ModelProfileScreen::new),
            new ScreenDef(tr("ysmvr.main.model_info"), CurrentModelInfoScreen::new),
            new ScreenDef(tr("ysmvr.main.classic_calibration"), CalibrationScreen::new),
            new ScreenDef(tr("ysmvr.main.setup_tracker_status"), ()->new MotionLabScreen(true)),
            new ScreenDef(tr("ysmvr.main.model_profiles"), ProfileLibraryScreen::new)
    );

    private final List<ScreenDef> DEBUG_SCREENS = List.of(
            new ScreenDef(tr("ysmvr.main.bone_viewer"), BoneViewerScreen::new),
            new ScreenDef(tr("ysmvr.main.inspect_face"), FaceInspectScreen::new),
            new ScreenDef(tr("ysmvr.main.fbt_simulator"), MotionLabScreen::new)
    );

    public YsmVrMainScreen() {
        super(Component.literal(tr("ysmvr.main.ysm_vr_settings")));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int panelLeft() {
        return width / 2 - PANEL_W / 2;
    }

    private int panelTop() {
        return height / 2 - 105;
    }

    @Override
    protected void init() {
        int panelX = panelLeft();
        int top = panelTop();
        addRenderableWidget(new StyleButton(panelX + PANEL_W - 72, top + 3, 62, 16,
                Component.literal(tr("ysmvr.main.quick_setup")), b -> QuickSetup.open(Minecraft.getInstance(), false)));
        // 顶部 5 个分类页签
        for (int i = 0; i < CATEGORIES.length; i++) {
            final int idx = i;
            StyleButton tab = new StyleButton(panelX + 8 + i * 61, top + 24, 58, 15,
                    Component.literal(CATEGORIES[i]), b -> switchCategory(idx));
            tab.setAccent(i == category ? ACCENT : OFF);
            addRenderableWidget(tab);
        }

        List<ToggleDef> toggles = switch (category) {
            case 1 -> PAUSE_TOGGLES;
            case 2 -> ARM_TOGGLES;
            case 3 -> List.of();
            case 4 -> DEBUG_TOGGLES;
            default -> BASE_TOGGLES;
        };
        int left = panelX + 10;
        int right = panelX + PANEL_W - W - 10;
        for (int i = 0; i < toggles.size(); i++) {
            int x = (i % 2 == 0) ? left : right;
            int y = top + 46 + (i / 2) * (H + GAP);
            ToggleDef def = toggles.get(i);
            addRenderableWidget(new ToggleButton(x, y, W, H, def.label(), def.getter(), def.setter()));
        }

        if (category == 0) {
            final int rows = (BASE_TOGGLES.size() + 1) / 2;
            int modeY = top + 46 + rows * (H + GAP) + 2;
            StyleButton mode = new StyleButton(left, modeY,
                    PANEL_W - 20, H, Component.literal(trackModeLabel()), b -> {
                int next = (VrBodyConfig.trackingMode + 1) % 6;
                VrBodyConfig.setTrackingMode(next);
                QuickSetup.configured();
                VrBindings.setManualMode(next >= 2 ? VrBindings.Mode.EXTENDED : VrBindings.Mode.SIMPLE);
                b.setMessage(Component.literal(trackModeLabel()));
            });
            addRenderableWidget(mode);
        }

        if (category == 2) {
            final int rows = (ARM_TOGGLES.size() + 1) / 2;
            int armY = top + 46 + rows * (H + GAP) + 2;
            StyleButton leftJoint = new StyleButton(left, armY,
                    PANEL_W - 20, H, Component.literal(leftJointModeLabel()), b -> {
                VrBodyConfig.setLeftJointMode((VrBodyConfig.leftJointMode + 1) % 6);
                VrBodyConfig.save();
                b.setMessage(Component.literal(leftJointModeLabel()));
            });
            addRenderableWidget(leftJoint);
            StyleButton rightJoint = new StyleButton(left, armY + H + 2,
                    PANEL_W - 20, H, Component.literal(rightJointModeLabel()), b -> {
                VrBodyConfig.setRightJointMode((VrBodyConfig.rightJointMode + 1) % 6);
                VrBodyConfig.save();
                b.setMessage(Component.literal(rightJointModeLabel()));
            });
            addRenderableWidget(rightJoint);
            StyleButton armCal = new StyleButton(left, armY + 2 * (H + 2),
                    PANEL_W - 20, H, Component.literal(tr("ysmvr.main.calibrate_arms_t_pose")), b -> {
                VrBodyConfig.setCalibrationStandingPose(false);
                VrBodyConfig.setArmDirectRotation(true);
                VrBodyConfig.save();
                Minecraft.getInstance().setScreen(new CalibrationScreen());
            });
            addRenderableWidget(armCal);

            StyleButton fullCal = new StyleButton(left, armY + 3 * (H + 2),
                    PANEL_W - 20, H, Component.literal(tr("ysmvr.main.full_body_t_pose_test_59")), b -> {
                VrBodyConfig.setTrackingMode(5);
                QuickSetup.configured();
                VrBindings.setManualMode(VrBindings.Mode.EXTENDED);
                VrBodyConfig.setCalibrationStandingPose(false);
                VrBodyConfig.save();
                FullBodyCalibration.clear();
                Minecraft.getInstance().setScreen(new CalibrationScreen());
            });
            addRenderableWidget(fullCal);        }
        List<ScreenDef> screens = category == 3 ? SCREEN_BUTTONS : category == 4 ? DEBUG_SCREENS : List.of();
        int baseY = top + 46 + ((toggles.size() + 1) / 2) * (H + GAP) + 4;
        for (int i = 0; i < screens.size(); i++) {
            ScreenDef def = screens.get(i);
            int x = (i % 2 == 0) ? left : right;
            int y = baseY + (i / 2) * (H + GAP);
            addRenderableWidget(new StyleButton(x, y, W, H, Component.literal(def.label()),
                    b -> open(def.screen().get())));
        }


        if(category==4) {
            addRenderableWidget(new StyleButton(right,baseY+H+GAP,W,H,Component.literal(VrRecording.button()),b->{
                VrRecording.toggle();
                onClose();
            }));
        }
        addRenderableWidget(new StyleButton(width / 2 - 45, top + 196, 90, 16,
                Component.literal(tr("ysmvr.main.close")), b -> onClose()));
    }

    @Override
    public void onClose() {
        var local = Minecraft.getInstance().player;
        var bridge = ActiveBridge.get();
        if (local != null && bridge != null) {
            ModelProfileStore.saveCurrentBodyConfig(local, bridge);
        }
        super.onClose();
    }
    private static String rightJointModeLabel() {
        String[] names = {tr("ysmvr.main.none"), "X", "Y", "Z", tr("ysmvr.main.all"), tr("ysmvr.main.ignore_tracker")};
        int m = Math.max(0, Math.min(5, VrBodyConfig.rightJointMode));
        return tr("ysmvr.main.r_arm") + names[m] + tr("ysmvr.main.click");
    }
    private static String leftJointModeLabel() {
        String[] names = {tr("ysmvr.main.none"), "X", "Y", "Z", tr("ysmvr.main.all"), tr("ysmvr.main.ignore_tracker")};
        int m = Math.max(0, Math.min(5, VrBodyConfig.leftJointMode));
        return tr("ysmvr.main.l_arm") + names[m] + tr("ysmvr.main.click");
    }
    private String trackModeLabel() {
        int mode = Math.max(0, Math.min(5, VrBodyConfig.trackingMode));
        return tr("ysmvr.main.tracking") + TRACK_MODES[mode] + tr("ysmvr.main.click");
    }

    private void switchCategory(int index) {
        category = Math.floorMod(index, CATEGORIES.length);
        clearWidgets();
        init();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        switchCategory(category + (delta > 0 ? -1 : 1));
        return true;
    }

    private void open(Screen screen) {
        if (minecraft != null) {
            minecraft.setScreen(screen);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(0, 0, width, height, BG);
        int panelX = panelLeft();
        int panelY = panelTop();
        graphics.fill(panelX, panelY, panelX + PANEL_W, panelY + 230, PANEL);
        graphics.fill(panelX, panelY, panelX + PANEL_W, panelY + 2, BORDER);
        graphics.fill(panelX, panelY + 228, panelX + PANEL_W, panelY + 230, BORDER);

        UiText.fit(graphics, 226, font, tr("ysmvr.main.ysm_vr_settings"), panelX + 10, panelY + 2, TEXT, false);
        UiText.fit(graphics, 226, font, tr("ysmvr.main.tab") + CATEGORIES[category] + tr("ysmvr.main.scroll_or_select_a_tab"),
                panelX + 10, panelY + 12, TEXT_DIM, false);
        UiText.fit(graphics, PANEL_W-20, font, tr("ysmvr.main.menus_for_profiles_and_calibration_debug_for"),
                panelX + 10, panelY + 214, TEXT_DIM, false);
        UiText.fit(graphics, PANEL_W-20, font, tr("ysmvr.main.open_via_the_ysm_wheel_settings_key"),
                panelX + 10, panelY + 222, TEXT_DIM, false);
        super.render(graphics, mouseX, mouseY, partialTick);
    }    /** VRChat 风格深色圆角感按钮（用矩形+高亮边框模拟）。 */
    private static class StyleButton extends Button {
        private int accent = ACCENT;

        StyleButton(int x, int y, int w, int h, Component message, OnPress onPress) {
            super(x, y, w, h, message, onPress, DEFAULT_NARRATION);
        }

        void setAccent(int color) {
            this.accent = color;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            boolean hover = isHovered() || isFocused();
            int bg = hover ? 0xFF2A3040 : 0xFF20242E;
            graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), bg);
            graphics.fill(getX(), getY(), getX() + 3, getY() + getHeight(), accent);
            if (hover) {
                graphics.fill(getX(), getY(), getX() + getWidth(), getY() + 1, 0x80FFFFFF);
                graphics.fill(getX(), getY() + getHeight() - 1, getX() + getWidth(),
                        getY() + getHeight(), 0x80FFFFFF);
            }
            int textColor = hover ? 0xFFFFFFFF : 0xFFE8EDF2;
            UiText.fit(graphics, getWidth()-13, net.minecraft.client.Minecraft.getInstance().font,
                    getMessage().getString(), getX() + 8, getY() + (getHeight() - 8) / 2,
                    textColor, false);
        }
    }

    /** 开关按钮：开=蓝色/绿色，关=灰色。 */
    private static final class ToggleButton extends StyleButton {
        private final String name;
        private final Supplier<Boolean> getter;
        private final Consumer<Boolean> setter;

        ToggleButton(int x, int y, int w, int h, String name,
                     Supplier<Boolean> getter, Consumer<Boolean> setter) {
            super(x, y, w, h, Component.empty(), b -> {
            });
            this.name = name;
            this.getter = getter;
            this.setter = setter;
            updateLabel();
        }

        @Override
        public void onPress() {
            boolean next = !Boolean.TRUE.equals(getter.get());
            setter.accept(next);
            updateLabel();
        }

        private void updateLabel() {
            boolean on = Boolean.TRUE.equals(getter.get());
            setMessage(Component.literal(name + ": " + (on ? tr("ysmvr.main.on") : tr("ysmvr.main.off"))));
            setAccent(on ? 0xFF36D399 : OFF);
        }
    }
}
