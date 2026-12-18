package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Real button bounds are projected from the same layout as the artwork, including in VR. */
final class QuickSetupScreen extends Screen {
    private static final ResourceLocation ATLAS = new ResourceLocation("ysmvr", "textures/gui/quick_setup.png");
    private final String modelKey;
    private final QuickSetupState state;
    private QuickSetupView.Fit fit;
    private boolean armsAvailable;
    private int ticks;

    QuickSetupScreen(String modelKey, QuickSetupState state) {
        super(Component.literal(tr("ysmvr.quick.ysmvr_quick_setup_110")));
        this.modelKey = modelKey;
        this.state = state;
    }

    @Override
    protected void init() {
        fit = QuickSetupView.Fit.forSize(width, height);
        armsAvailable = QuickSetup.supportsArms(minecraft.player);
        for (int i = 0; i < QuickSetupView.BUTTONS.length; i++) {
            addRenderableWidget(new Tile(i, fit.project(QuickSetupView.BUTTONS[i])));
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (minecraft.player == null) {
            onClose();
            return;
        }
        if (++ticks % 10 == 0) {
            state.update(QuickSetup.Detection.read());
            if (!armsAvailable) armsAvailable = QuickSetup.supportsArms(minecraft.player);
        }
    }

    private void press(int id) {
        switch (id) {
            case QuickSetupView.SETTINGS -> minecraft.setScreen(new YsmVrMainScreen());
            case QuickSetupView.LATER -> onClose();
            case QuickSetupView.APPLY -> QuickSetup.apply(minecraft, modelKey, state);
            case 4, 5 -> state.detached = id == 5;
            default -> state.choose(id);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.pose().pushPose();
        graphics.pose().translate(fit.left(), fit.top(), 0);
        graphics.pose().scale(fit.scale(), fit.scale(), 1);
        QuickSetupView.panel(new Painter(graphics), state);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    private final class Tile extends Button {
        private final int id;

        Tile(int id, QuickSetupView.Box box) {
            super(box.x(), box.y(), box.w(), box.h(), Component.literal(tr(QuickSetupView.LABELS[id])),
                    b -> QuickSetupScreen.this.press(id), DEFAULT_NARRATION);
            this.id = id;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            QuickSetupView.button(new Painter(graphics), state, id, isHovered() || isFocused(), armsAvailable);
        }

        @Override
        protected net.minecraft.network.chat.MutableComponent createNarrationMessage() {
            var message = super.createNarrationMessage();
            if (QuickSetupView.selected(id, state)) message.append(tr("ysmvr.quick.selected"));
            if (id == state.recommendation) message.append(tr("ysmvr.quick.recommended"));
            return message;
        }
    }

    private final class Painter implements QuickSetupView.Canvas {
        private final GuiGraphics graphics;
        Painter(GuiGraphics graphics) { this.graphics = graphics; }

        @Override
        public void rect(int x, int y, int w, int h, int color) {
            graphics.fill(x, y, x + w, y + h, color);
        }

        @Override
        public void image(int x, int y, int w, int h, int u, int v, int sw, int sh) {
            graphics.blit(ATLAS, x, y, w, h, (float)u, (float)v, sw, sh, 512, 256);
        }

        @Override
        public void text(String label, int x, int cy, int maxWidth, float size, int color, boolean center) {
            int width = font.width(label);
            float scale = Math.min(size, (float)maxWidth / Math.max(width, 1));
            graphics.pose().pushPose();
            graphics.pose().translate(x - (center ? width * scale / 2 : 0), cy - 4 * scale, 0);
            graphics.pose().scale(scale, scale, 1);
            graphics.drawString(font, label, 0, 0, color, false);
            graphics.pose().popPose();
        }
    }
}
