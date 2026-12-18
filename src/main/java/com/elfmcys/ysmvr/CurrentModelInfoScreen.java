package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** v0.2.63：当前模型信息界面（总 GUI  界面打开）。 */
@OnlyIn(Dist.CLIENT)
public final class CurrentModelInfoScreen extends Screen {

    private final String[] MODE_NAMES = {tr("ysmvr.main.simple_no_fbt"), tr("ysmvr.main.basic_waist_feet"), tr("ysmvr.main.legs_only_no_hands"), tr("ysmvr.main.vivecraft_fbt"), tr("ysmvr.main.tentacles_secret"), tr("ysmvr.main.full_body_t_pose_test")};

    private final LocalPlayer player;
    private final Bridge bridge;
    private final String modelKey;
    private final List<String> lines = new ArrayList<>();

    public CurrentModelInfoScreen() {
        super(Component.literal(tr("ysmvr.main.model_info")));
        this.player = Minecraft.getInstance().player;
        this.bridge = ActiveBridge.get();
        this.modelKey = ModelProfileStore.currentKey(player, bridge);
        refresh();
    }

    private void refresh() {
        lines.clear();
        lines.add(tr("ysmvr.info.model_id") + (modelKey == null ? "default" : modelKey));
        lines.add(tr("ysmvr.info.animation_key") + shortKey(ModelProfileStore.currentAnimationKey(player, bridge)));
        lines.add(tr("ysmvr.main.tracking") + MODE_NAMES[Math.max(0, Math.min(5, VrBodyConfig.trackingMode))]);
        lines.add(tr("ysmvr.info.global_player_size") + fmt(VrBodyConfig.playerSize)
                + tr("ysmvr.info.global_model_size") + fmt(VrBodyConfig.modelScale));
        Float ms = ModelProfileStore.modelScaleOverride(player, bridge);
        Float ps = ModelProfileStore.playerSizeOverride(player, bridge);
        lines.add(tr("ysmvr.info.model_size_here") + (ms == null ? tr("ysmvr.info.default") : fmt(ms))
                + tr("ysmvr.info.player_size_here") + (ps == null ? tr("ysmvr.info.default") : fmt(ps)));
        var profile = ModelProfileStore.getByKey(modelKey);
        lines.add(tr("ysmvr.info.settings_stored") + profile.bodyConfig.size() + tr("ysmvr.info.count_suffix"));
        lines.add(tr("ysmvr.info.bone_bindings") + (player == null ? tr("ysmvr.info.no_player") : tr("ysmvr.info.loaded") + countBones() + tr("ysmvr.info.driven_bones")));
        lines.add("Vivecraft: " + (bridge == null ? tr("ysmvr.info.bridge_unavailable") : tr("ysmvr.info.modernysm_connected")));
    }

    private int countBones() {
        if (bridge == null || player == null) {
            return 0;
        }
        var bones = bridge.listBones(player);
        return bones == null ? 0 : bones.size();
    }

    private static String fmt(float v) {
        return String.format(Locale.ROOT, "%.2fx", v);
    }

    private static String shortKey(String key) {
        if (key == null || key.isBlank()) {
            return tr("ysmvr.info.unavailable");
        }
        return key.length() <= 80 ? key : key.substring(0, 77) + "...";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal(tr("ysmvr.info.refresh")), b -> refresh())
                .bounds(width / 2 - 105, height / 2 + 80, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal(tr("ysmvr.main.close")), b -> onClose())
                .bounds(width / 2 + 5, height / 2 + 80, 100, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(0, 0, width, height, 0xE0101118);
        int x = width / 2 - 230;
        int y = height / 2 - 110;
        graphics.fill(x, y, x + 460, y + 210, 0xF01A1D26);
        graphics.fill(x, y, x + 460, y + 2, 0xFF3FB6FF);
        graphics.drawString(font, tr("ysmvr.main.model_info"), x + 12, y + 8, 0xFFFFFFFF, false);
        int ly = y + 28;
        for (String line : lines) {
            graphics.drawString(font, line, x + 12, ly, 0xFFDDE3EA, false);
            ly += 16;
        }
        graphics.drawString(font, tr("ysmvr.info.per_model_config_ysmvr_models_id_json"),
                x + 12, y + 190, 0xFF9AA4B2, false);
        super.render(graphics, mouseX, mouseY, partialTick);
    }
}