package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.ArrayList;
import org.joml.Quaternionf;
import static com.elfmcys.ysmvr.lab.Motion.*;

/** A retained scratch sequence, separate from the source clip and the recorded hardware data. */
final class KeySequence {
    final ArrayList<Frame> keys=new ArrayList<>();
    int interval=50;
    static final int MAX=48;
    boolean add(Frame frame) {
        if(keys.size()>=MAX)return false;
        keys.add(frame);return true;
    }
    void undo(){if(!keys.isEmpty())keys.remove(keys.size()-1);}
    private static Quaternionf q(V r) {
        return new Quaternionf().rotationYXZ((float)Math.toRadians(-r.y()),(float)Math.toRadians(r.x()),(float)Math.toRadians(r.z()));
    }
    private static Point blend(Point a,Point b,double u) {
        var r=q(a.rotation()).slerp(q(b.rotation()),(float)u).normalize();
        V angles=new ViveTake.Pose(0,0,0,-r.x,r.y,-r.z,r.w).preview().rotation();
        return new Point(a.pos().mul(1-u).add(b.pos().mul(u)),angles);
    }
    Clip build(boolean left) {
        if(keys.size()<2||interval<1||(keys.size()-1)*interval+1>LIMIT)throw new IllegalStateException(tr("ysmvr.file.invalid_key_count_or_duration"));
        var frames=new ArrayList<Frame>();
        for(int k=1;k<keys.size();k++) {
            Frame a=keys.get(k-1),b=keys.get(k);
            frames.add(a);
            int mask=a.mask()&b.mask();
            for(int n=1;n<interval;n++){
                double u=n/(double)interval;u=u*u*(3-2*u);
                var points=new ArrayList<Point>();
                for(Joint j:JOINTS) points.add((mask&j.bit())==0?new Point(V.ZERO,V.ZERO):blend(a.point(j),b.point(j),u));
                frames.add(new Frame(mask,points));
            }
        }
        frames.add(keys.get(keys.size()-1));
        return new Clip(tr("ysmvr.file.custom_motion"),left,frames);
    }
}
