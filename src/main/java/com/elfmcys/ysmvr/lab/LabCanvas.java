package com.elfmcys.ysmvr.lab;

/** A parallelogram is enough for the orthographic body, grid and controls on both renderers. */
public interface LabCanvas {
    default void model(int x,int y,int w,int h,YsmAvatar.Surface pixels) {}
    void quad(double x,double y,double ux,double uy,double vx,double vy,int color);
    void text(String text,double x,double cy,double size,double maxWidth,int color,boolean centered);
    void clip(int x,int y,int width,int height);
    void unclip();

    default void rect(double x,double y,double w,double h,int color) {
        if (w > 0 && h > 0) quad(x,y,w,0,0,h,color);
    }
    default void line(double x,double y,double x1,double y1,double thick,int color) {
        double dx=x1-x, dy=y1-y, n=Math.hypot(dx,dy);
        if (n < 1e-6) return;
        double u=-dy*thick/n, v=dx*thick/n;
        quad(x-u/2,y-v/2,dx,dy,u,v,color);
    }
    default void dot(double x,double y,double r,int color) {
        rect(x-r,y-r*.52,2*r,1.04*r,color);
        rect(x-.53*r,y-r,1.06*r,2*r,color);
        rect(x-.82*r,y-.82*r,1.64*r,1.64*r,color);
    }
    default void box(int x,int y,int w,int h,int color) {
        rect(x+2,y,w-4,h,color);
        rect(x,y+2,w,h-4,color);
        rect(x+1,y+1,w-2,h-2,color);
    }
    default void left(String s,double x,double cy,double size,double max,int color) {
        text(s,x,cy,size,max,color,false);
    }
    default void center(String s,double cx,double cy,double size,double max,int color) {
        text(s,cx,cy,size,max,color,true);
    }
}
