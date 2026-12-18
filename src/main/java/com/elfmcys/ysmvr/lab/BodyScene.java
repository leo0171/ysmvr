package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.ArrayList;
import java.util.Comparator;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

final class BodyScene {
    static final int X = 159, Y = 80, W = 326, H = 249;
    static final int GOLD = 0xffffcd59, MINT = 0xff5ae5c1;
    private final V[] markers = new V[JOINTS.length];
    private final ArrayList<Face> faces = new ArrayList<>();
    double yaw, pitch, zoom;
    private double scale, focus;
    private V right, up, toward;
    private boolean lying;
    private double shift;
    private boolean split;
    YsmAvatar model;
    boolean showModel, markersOn=true;
    private V center=V.ZERO;
    private record Face(V corner,V a,V b,double depth,int color) {}

    void reset(Frame frame) {
        V waist=frame.point(frame.has(WAIST)?WAIST:HEAD).pos();
        center=new V(waist.x(),0,waist.z());
        V span = frame.point(HEAD).pos().sub(frame.point(WAIST).pos());
        lying = frame.has(WAIST)&&Math.abs(span.y()) < .32;
        yaw = lying ? 68 : 24;
        pitch = lying ? 25 : 10;
        zoom = 1;
    }
    private void camera() {
        double y=Math.toRadians(yaw), p=Math.toRadians(pitch);
        right = new V(Math.cos(y),0,-Math.sin(y));
        toward = new V(Math.sin(y)*Math.cos(p),Math.sin(p),Math.cos(y)*Math.cos(p));
        up = toward.cross(right);
        focus = lying ? .23 : .946;
        scale = (lying ? 118 : 111)*zoom*(split?(lying?.60:.80):1);
    }

    V projection(V pos) {
        V p=pos.sub(center).sub(new V(0,focus,0));
        return new V(X+W*.5+shift+scale*right.dot(p), Y+H*.5-scale*up.dot(p), toward.dot(p));
    }
    double depth(V v) { return toward.dot(v); }
    V delta(V v) { return new V(scale*right.dot(v),-scale*up.dot(v),depth(v)); }

    V drag(double dx, double dy) {
        return right.mul(dx/scale).sub(up.mul(dy/scale));
    }

    int hit(double x,double y) {
        if (x < X || x >= X+W || y < Y || y >= Y+H) return -1;
        if (split && x >= X+W/2) return -1;
        double best = 9;
        int joint = -1;
        for (int i=0;i<markers.length;i++) {
            V p=markers[i];
            if (p == null) continue;
            double d=Math.hypot(x-p.x(), y-p.y());
            if (d<best) { best=d; joint=i; }
        }
        return joint;
    }

    private void face(V center,V normal,V u,V v,int color) {
        if (normal.dot(toward) <= 0) return;
        V c=center.add(normal.mul(.5));
        V origin=projection(c.sub(u.add(v).mul(.5)));
        V a=new V(right.dot(u)*scale,-up.dot(u)*scale,0);
        V b=new V(right.dot(v)*scale,-up.dot(v)*scale,0);
        faces.add(new Face(origin,a,b,projection(c).z(),color));
    }

    private void block(V c,V u,V v,V w,int color) {
        for (int sign : new int[]{-1,1}) {
            face(c,u.mul(sign),v,w,shade(color,sign==1?.73:.82));
            face(c,v.mul(sign),w,u,shade(color,sign==1?1.14:.56));
            face(c,w.mul(sign),u,v,shade(color,sign==1?1:.77));
        }
    }

    private static int shade(int color, double ratio) {
        int result=0xff000000;
        for(int bit=0;bit<=16;bit+=8) result |= Math.min(255,(int)(((color>>bit)&255)*ratio)) << bit;
        return result;
    }

    private void cube(V c, V e, double w, double h, double d, int color) {
        block(c, V.X.rotate(e).mul(w),V.Y.rotate(e).mul(h),V.Z.rotate(e).mul(d),color);
    }

    private void limb(V a,V b,V side,double width,int color) {
        V axis=b.sub(a).unit();
        V z=axis.cross(side).unit();
        if (z.length() < .5) z=axis.cross(V.Z).unit();
        if (z.length() < .5) z=axis.cross(V.Y).unit();
        block(a.add(b).mul(.5),z.cross(axis).mul(width),b.sub(a).mul(.98),z.mul(width),color);
    }

    private void grid(LabCanvas g,V a, V b,int color) {
        V from=projection(a), to=projection(b);
        g.line(from.x(),from.y(),to.x(),to.y(),.58,color);
    }

    void draw(LabCanvas g,LinkedPose resolved,int selected) {
        draw(g,resolved,selected,null,false);
    }
    void draw(LabCanvas g,LinkedPose resolved,int selected,LabSolver.Output solution,boolean compare) {
        Frame f=resolved.pose();
        split=compare&&f.has(WAIST);
        shift=0;
        camera();
        g.clip(X,Y,W,H);
        g.rect(X,Y,W,H,0xff101e30);
        for(int i=-10;i<=10;i++) {
            double k=i*.25;
            grid(g,new V(k,0,-2.5),new V(k,0,2.5),i==0?0xff32675f:0xff21354a);
            grid(g,new V(-2.5,0,k),new V(2.5,0,k),i==0?0xff3c526c:0xff21354a);
        }
        if(split) {
            g.unclip();
            g.clip(X,Y,W/2,H);
            shift=-W*.25;
            drawBlocks(g,resolved.forSkeleton(),null);
            if(markersOn)markers(g,f,selected,resolved);
            else java.util.Arrays.fill(markers,null);
            g.unclip();
            g.clip(X+W/2,Y,W/2,H);
            shift=W*.25;
        }
        Frame result=solution==null?resolved.forSkeleton():solution.frame();
        if(!f.has(WAIST)) {
            g.center(f.mask()==0?tr("ysmvr.lab.no_valid_data_in_this_frame"):tr("ysmvr.lab.no_waist_reference_showing_available_points_only"),X+W*.5,Y+H-15,9,250,0xfffaaf9f);
        } else if(showModel && model!=null) g.model(X,Y,W,H,model.render(this,result,solution));
        else drawBlocks(g,result,solution);
        if(split) {
            g.unclip();
            g.rect(X+W*.5,Y,1,H,0xff314b61);
            g.center(tr("ysmvr.lab.input_links"),X+W*.25,Y+10,9,126,0xffadc6df);
            g.center(tr("ysmvr.lab.limb_ik"),X+W*.75,Y+10,9,126,MINT);
            shift=-W*.25;
            return;
        }
        if(!markersOn && f.has(WAIST)) {
            java.util.Arrays.fill(markers,null);
            g.unclip();
            return;
        }
        markers(g,f,selected,resolved);
        g.unclip();
    }

    private void drawBlocks(LabCanvas g,Frame f,LabSolver.Output solution) {
        faces.clear();
        Point waist=f.point(WAIST), head=f.point(HEAD);
        V root=waist.pos(), rot=waist.rotation();
        V side=V.X.rotate(rot), vertical=V.Y.rotate(rot);
        V collar=solution==null?root.add(vertical.mul(.451)):root.add(solution.spineUp().mul(solution.body().torso()));
        limb(root,collar,side,.206,0x6e8ba8);
        cube(root.add(vertical.mul(.346)),rot,.365,.291,.204,0xabc3dd);
        cube(root.add(vertical.mul(.073)),rot,.239,.153,.161,0x88a1c2);
        cube(root,rot,.309,.127,.194,0x7393b3);
        if(f.has(HEAD)) {
            limb(collar,head.pos(),side,.097,0x728eab);
            V hc=head.pos().sub(new V(0,.011,.084).rotate(head.rotation()));
            cube(hc,head.rotation(),.209,.226,.194,0xb0c9e1);
            cube(head.pos().add(new V(0,0,.028).rotate(head.rotation())),head.rotation(),.243,.091,.072,0x42667d);
        }
        for(int s:new int[]{-1,1}) {
            boolean left=s==1;
            V shoulder=solution==null?MotionLibrary.shoulder(waist,s):solution.shoulder(left);
            V elbow=f.point(left?LEFT_ELBOW:RIGHT_ELBOW).pos();
            Point hand=f.point(left?LEFT_HAND:RIGHT_HAND);
            V hip=MotionLibrary.hip(waist,s);
            V knee=f.point(left?LEFT_KNEE:RIGHT_KNEE).pos();
            Point sole=f.point(left?LEFT_FOOT:RIGHT_FOOT);
            V ankle=MotionLibrary.ankle(sole);
            boolean upper=f.has(left?LEFT_ELBOW:RIGHT_ELBOW),thigh=f.has(left?LEFT_KNEE:RIGHT_KNEE);
            if(upper)limb(shoulder,elbow,side,.104,0x96b4d1);
            if(f.has(left?LEFT_HAND:RIGHT_HAND)) {
                if(upper)limb(elbow,hand.pos(),side,.091,0xb4c9e1);
                cube(hand.pos(),hand.rotation(),.101,.091,.133,0x83a4c4);
                cube(hand.pos().add(new V(0,.046,.026).rotate(hand.rotation())),hand.rotation(),.086,.018,.09,0xe9b55e);
            }
            if(thigh)limb(hip,knee,side,.14,0x839fbf);
            if(f.has(left?LEFT_FOOT:RIGHT_FOOT)) {
                if(thigh)limb(knee,ankle,side,.114,0xa5bdd7);
                cube(sole.pos().add(new V(0,.047,.034).rotate(sole.rotation())),sole.rotation(),.136,.094,.239,0x6d8cae);
            }
        }
        faces.sort(Comparator.comparingDouble(Face::depth));
        for (Face face:faces) {
            V p=face.corner, a=face.a, b=face.b;
            g.quad(p.x(),p.y(),a.x(),a.y(),b.x(),b.y(),face.color);
        }
    }
    private void markers(LabCanvas g,Frame f,int selected,LinkedPose resolved) {
        for (Joint j: JOINTS) {
            if(!f.has(j)) {markers[j.ordinal()]=null;continue;}
            Point point=f.point(j);
            V m=projection(point.pos());
            markers[j.ordinal()]=m;
            if (selected == j.ordinal()) {
                int[] colors={0xffff8378,0xff70e79a,0xff68bcff};
                int i=0;
                for (V axis: new V[]{V.X,V.Y,V.Z}) {
                    V end=projection(point.pos().add(axis.rotate(point.rotation()).mul(.16)));
                    g.line(m.x(),m.y(),end.x(),end.y(),1.4,colors[i]);
                    g.dot(end.x(),end.y(),1.65,colors[i++]);
                }
            }
        }
        for (int i=0;i<=JOINTS.length;i++) {
            if (i==selected) continue;
            boolean sel=i==JOINTS.length;
            int j=sel?selected:i;
            V p=markers[j];
            if(p==null)continue;
            boolean estimated=resolved.inferred(JOINTS[j]);
            if (sel) g.dot(p.x(),p.y(),6.1,0xffffffff);
            g.dot(p.x(),p.y(),sel?4.9:4.35,0xff0c1927);
            g.dot(p.x(),p.y(),sel?3.45:2.98,estimated?LinkedPose.COLOR:(j<3?GOLD:MINT));
            if(estimated)markers[j]=null;
        }
    }
}
