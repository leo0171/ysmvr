package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

public final class FaceInspectScreen extends Screen {

    private static final int COLOR_TITLE = 0xFFFFFFFF;
    private static final int COLOR_INFO = 0xFFEEEEEE;
    private static final int COLOR_DIM = 0xFFBBBBBB;
    private static final int COLOR_BG = 0x88000000;
    private static final int FOOTER_H = 28;

    private float yaw = 0f;
    private float pitch = 0f;
    private float scale = 100f;

    public FaceInspectScreen() {
        super(Component.literal(tr("ysmvr.face.ysm_face_check")));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);

        var bridge = ActiveBridge.get();
        var player = Minecraft.getInstance().player;

        if (bridge == null || player == null) {
            UiText.center(graphics, font, tr("ysmvr.bind.ysm_unavailable"), width / 2, height / 2 - 10, 0xFFFF5555);
            return;
        }

        int cx = width / 2;
        int cy = height / 2 + 12;

        boolean ok = bridge.renderModelPreview(player, cx, cy, scale, pitch, yaw, partialTick);
        graphics.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        if (!ok) {
            graphics.drawString(font, tr("ysmvr.bones.no_preview"), 8, 24, 0xFFFF5555);
        }

        UiText.center(graphics, font, tr("ysmvr.face.ysm_face_check"), width / 2, 8, COLOR_TITLE);
        UiText.center(graphics, font,
                tr("ysmvr.face.view_yaw") + f1(yaw) + tr("ysmvr.face.drag_or_turn_zoom_r_reset_esc"),
                width / 2, 20, COLOR_DIM);

        String headBone = VrViewConfig.resolvedHeadBone();
        Bridge.BoneRow headRow = null;
        for (var row : bridge.boneRows(player)) {
            if (row.name().equals(headBone)) {
                headRow = row;
                break;
            }
        }

        graphics.fill(0, height - FOOTER_H, width, height, COLOR_BG);
        String headText;
        if (headRow != null) {
            headText = tr("ysmvr.face.head_bone") + headBone
                    + tr("ysmvr.face.rotation") + f1(deg(headRow.rotX())) + "°, "
                    + f1(deg(headRow.rotY())) + "°, " + f1(deg(headRow.rotZ())) + "°";
        } else {
            headText = tr("ysmvr.face.head_bone") + headBone + tr("ysmvr.face.not_found");
        }
        graphics.drawString(font, headText, 8, height - FOOTER_H + 3, COLOR_INFO);
        String stateText = tr("ysmvr.face.yaw_offset") + f1(VrBodyConfig.headYawOffset) + "°"
                + tr("ysmvr.face.tracking") + (ClientSetup.isTrackingEnabled() ? tr("ysmvr.main.on") : tr("ysmvr.main.off"))
                + tr("ysmvr.face.facing_front_ry_near_90_means_a");
        graphics.drawString(font, stateText, 8, height - FOOTER_H + 3 + 10, COLOR_DIM);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0) {
            yaw = clamp(yaw + (float) dragX * 0.8f, -180f, 180f);
            pitch = clamp(pitch + (float) dragY * 0.5f, -90f, 90f);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
            yaw = clamp(yaw - 15f, -180f, 180f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
            yaw = clamp(yaw + 15f, -180f, 180f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
            scale = clamp(scale + 10f, 30f, 400f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
            scale = clamp(scale - 10f, 30f, 400f);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_R) {
            yaw = 0f;
            pitch = 0f;
            scale = 100f;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static float deg(float rad) {
        return (float) Math.toDegrees(rad);
    }

    private static String f1(float v) {
        return String.format("%.1f", v);
    }
}
