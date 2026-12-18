package com.elfmcys.ysmvr;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** Fit translated labels inside fixed panels while retaining the original hit areas. */
final class UiText {
    private UiText() {}
    static void fit(GuiGraphics g, int width, Font font, String text, int x, int y, int color) {
        fit(g,width,font,text,x,y,color,true);
    }
    static void fit(GuiGraphics g, int width, Font font, String text, int x, int y, int color, boolean shadow) {
        int size=font.width(text);
        if(size<=width) {
            g.drawString(font,text,x,y,color,shadow);
            return;
        }
        if(width<1)return;
        var pose=g.pose();
        pose.pushPose();
        try {
            pose.translate(x,y,0);
            pose.scale(width/(float)size,1,1);
            g.drawString(font,text,0,0,color,shadow);
        } finally {
            pose.popPose();
        }
    }
    static void center(GuiGraphics g, Font font, String text, int x, int y, int color) {
        int w=Math.min(font.width(text),2*Math.min(x,g.guiWidth()-x)-6);
        fit(g,w,font,text,x-w/2,y,color);
    }
}
