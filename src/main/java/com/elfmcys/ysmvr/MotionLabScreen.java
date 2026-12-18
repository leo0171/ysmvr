package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.elfmcys.ysmvr.lab.LabCanvas;
import com.elfmcys.ysmvr.lab.MotionLab;
import com.elfmcys.ysmvr.lab.YsmAvatar;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Isolated simulation, usable on the desktop without a live Vivecraft pose or a loaded avatar. */
final class MotionLabScreen extends Screen {
    private final MotionLab lab = new MotionLab(MotionLab.defaultFolder(), this::onClose);
    private double ox,oy,scale;
    private DynamicTexture surface;
    private ResourceLocation location;
    private CalibrationGuide guide;

    MotionLabScreen() {
        this(false);
    }
    MotionLabScreen(boolean wizard) {
        super(Component.literal(wizard?tr("ysmvr.joint.calibration_and_tracking"):tr("ysmvr.main.fbt_simulator")));
        if(wizard) {
            guide=new CalibrationGuide(this::onClose);
            lab.guide(guide.view);
            return;
        }
        try {
            var owner=ModList.get().getModFileById("yes_steve_model");
            if(owner!=null)lab.avatar(YsmAvatar.open(owner.getFile().findResource(YsmAvatar.DEFAULT)));
        } catch(Exception ex) {
            YsmVrMod.LOGGER.warn("[ysmvr] 离线预览未找到可用的 OpenYSM 默认模型，使用方块人",ex);
        }
    }

    @Override public void removed() {
        if(guide!=null)guide.restore();
        if(location!=null) {
            minecraft.getTextureManager().release(location);
            location=null;
            surface=null;
        }
        super.removed();
    }

    @Override public void onClose() {
        if(guide!=null)minecraft.setScreen(new YsmVrMainScreen());
        else super.onClose();
    }

    @Override protected void init() {
        scale = Math.min(width/(MotionLab.WIDTH+10.),height/(MotionLab.HEIGHT+10.));
        ox=(width-MotionLab.WIDTH*scale)/2;
        oy=(height-MotionLab.HEIGHT*scale)/2;
        lab.up();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void render(GuiGraphics graphics,int mx,int my,float partialTick) {
        renderBackground(graphics);
        graphics.pose().pushPose();
        graphics.pose().translate(ox,oy,0);
        graphics.pose().scale((float)scale,(float)scale,1);
        var painter = new Painter(graphics);
        try {
            if(guide!=null)guide.poll(System.nanoTime());
            else lab.advance(System.nanoTime());
            lab.render(painter,(mx-ox)/scale,(my-oy)/scale);
        } finally {
            if (painter.clipped) painter.unclip();
            graphics.flush();
            graphics.pose().popPose();
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        lab.down((x-ox)/scale,(y-oy)/scale,button);
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        lab.move((x-ox)/scale,(y-oy)/scale);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        lab.up();
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double delta) {
        lab.scroll((x-ox)/scale,(y-oy)/scale,delta);
        return true;
    }
    @Override public boolean keyPressed(int key,int scanCode,int modifiers) {
        if(guide!=null){if(key==GLFW.GLFW_KEY_ESCAPE)onClose();return true;}
        String action=switch(key) {
            case GLFW.GLFW_KEY_ESCAPE -> "escape";
            case GLFW.GLFW_KEY_SPACE -> "space";
            case GLFW.GLFW_KEY_LEFT -> "left";
            case GLFW.GLFW_KEY_RIGHT -> "right";
            case GLFW.GLFW_KEY_HOME -> "home";
            case GLFW.GLFW_KEY_END -> "end";
            case GLFW.GLFW_KEY_R -> "r";
            case GLFW.GLFW_KEY_S -> "s";
            case GLFW.GLFW_KEY_K -> "k";
            case GLFW.GLFW_KEY_O -> "o";
            default -> null;
        };
        if (action == null) return super.keyPressed(key,scanCode,modifiers);
        lab.key(action);
        return true;
    }

    private final class Painter implements LabCanvas {
        final GuiGraphics graphics;
        boolean clipped;
        Painter(GuiGraphics graphics) { this.graphics=graphics; }

        @Override public void model(int x,int y,int w,int h,YsmAvatar.Surface sprite) {
            if(surface==null) {
                surface=new DynamicTexture(sprite.width(),sprite.height(),true);
                location=minecraft.getTextureManager().register("ysmvr_lab",surface);
            }
            var image=surface.getPixels();
            if(image==null)return;
            for(int py=0,i=0;py<sprite.height();py++)for(int px=0;px<sprite.width();px++,i++) {
                int c=sprite.colors()[i];
                image.setPixelRGBA(px,py,(c&0xff00ff00)|((c&255)<<16)|((c>>>16)&255));
            }
            graphics.flush();
            surface.upload();
            RenderSystem.enableBlend();
            try {
                graphics.blit(location,x,y,w,h,0f,0f,sprite.width(),sprite.height(),sprite.width(),sprite.height());
            } finally {
                RenderSystem.disableBlend();
            }
        }

        @Override public void quad(double x,double y,double ux,double uy,double vx,double vy,int argb) {
            var mat=graphics.pose().last().pose();
            var consumer=graphics.bufferSource().getBuffer(RenderType.gui());
            boolean flip=ux*vy < uy*vx;
            consumer.vertex(mat,(float)x,(float)y,0).color(argb).endVertex();
            consumer.vertex(mat,(float)(x+(flip?ux:vx)),(float)(y+(flip?uy:vy)),0).color(argb).endVertex();
            consumer.vertex(mat,(float)(x+vx+ux),(float)(y+vy+uy),0).color(argb).endVertex();
            consumer.vertex(mat,(float)(x+(flip?vx:ux)),(float)(y+(flip?vy:uy)),0).color(argb).endVertex();
        }

        @Override public void text(String value,double x,double cy,double size,double max,int color,boolean center) {
            int width=font.width(value);
            float s=(float)Math.min(size/9,max/Math.max(1,width));
            graphics.pose().pushPose();
            graphics.pose().translate(x-(center?width*s/2:0),cy-4*s,0);
            graphics.pose().scale(s,s,1);
            graphics.drawString(font,value,0,0,color,false);
            graphics.pose().popPose();
        }

        @Override public void clip(int x,int y,int w,int h) {
            graphics.flush();
            graphics.enableScissor((int)(ox+x*scale),(int)(oy+y*scale),
                    (int)Math.ceil(ox+(x+w)*scale),(int)Math.ceil(oy+(y+h)*scale));
            clipped=true;
        }
        @Override public void unclip() {
            graphics.flush();
            graphics.disableScissor();
            clipped=false;
        }
    }
}
