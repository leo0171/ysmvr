package com.elfmcys.ysmvr.lab;

import java.util.Arrays;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

/** Stateless, display-only IK. Disabled point coordinates must never participate, even in a preset. */
record LinkedPose(Frame pose,int estimated,int lowerLegs) {
    static final int COLOR=0xffc69aff;
    private static final Point EMPTY=new Point(V.ZERO,V.ZERO);
    boolean inferred(Joint j) {return (estimated&j.bit())!=0;}

    Frame forSkeleton() {
        if(lowerLegs==0)return pose;
        var adjusted=new java.util.ArrayList<>(pose.points());
        V rotation=pose.point(WAIST).rotation();
        for(Joint j:new Joint[]{LEFT_FOOT,RIGHT_FOOT})if((lowerLegs&j.bit())!=0) {
            V sole=pose.point(j).pos().sub(new V(0,.082,-.026).rotate(rotation));
            adjusted.set(j.ordinal(),new Point(sole,rotation));
        }
        return new Frame(pose.mask(),adjusted);
    }

    static LinkedPose resolve(Frame input,boolean linked,int shins) {
        Point[] p=new Point[JOINTS.length];
        for(Joint j:JOINTS)p[j.ordinal()]=input.has(j)?input.point(j):EMPTY;
        int mask=input.mask(),lowerLegs=0;
        boolean anchor=input.has(WAIST);
        if(!anchor) {
            // Only infer an upright anchor. A lone low HMD doesn't tell us whether the player is
            // seated, kneeling, lying down or looking at the floor.
            Point head=input.point(HEAD);
            if(linked&&input.has(HEAD)&&head.pos().y()>.88) {
                V rot=new V(0,head.rotation().y(),0);
                p[WAIST.ordinal()]=new Point(head.pos().sub(new V(0,.665,.042).rotate(rot)),rot);
                mask|=WAIST.bit();
                anchor=true;
            }
        }
        Point waist=p[WAIST.ordinal()];
        if(linked&&anchor)for(int side:new int[]{1,-1}) {
            boolean left=side==1;
            Joint hand=left?LEFT_HAND:RIGHT_HAND, elbow=left?LEFT_ELBOW:RIGHT_ELBOW;
            Joint foot=left?LEFT_FOOT:RIGHT_FOOT, knee=left?LEFT_KNEE:RIGHT_KNEE;
            if(input.has(hand)&&!input.has(elbow)) {
                V start=MotionLibrary.shoulder(waist,side);
                var wrist=input.point(hand);
                V pole=new V(.65*side,-.8,-.82).rotate(waist.rotation());
                V v=joint(start,wrist.pos(),.31,pole);
                if(v!=null) {
                    p[elbow.ordinal()]=point(v,wrist.pos().sub(v));
                    mask|=elbow.bit();
                }
            }
            if(input.has(foot)&&!input.has(knee)) {
                Point end=input.point(foot);
                V hip=MotionLibrary.hip(waist,side),ankle=MotionLibrary.ankle(end);
                V pole=new V(.06*side,0,1).rotate(waist.rotation());
                boolean shin=(shins&foot.bit())!=0;
                if(shin) {
                    // Explicit lower-leg input only. A normal Vivecraft foot rotation is not a shin.
                    ankle=end.pos();
                    pole=V.Y.rotate(end.rotation());
                    if(ankle.sub(hip).cross(pole).length()<1e-5) pole=V.Z.rotate(waist.rotation());
                    lowerLegs|=foot.bit();
                }
                V v=joint(hip,ankle,.445,pole);
                if(v!=null) {
                    p[knee.ordinal()]=point(v,ankle.sub(v));
                    mask|=knee.bit();
                }
            }
        }
        return new LinkedPose(new Frame(mask,Arrays.asList(p)),mask&~input.mask(),lowerLegs);
    }

    private static Point point(V at,V along) {
        V z=along.unit();
        return new Point(at,new V(-Math.toDegrees(Math.asin(Math.max(-1,Math.min(1,z.y())))),
                Math.toDegrees(Math.atan2(-z.x(),z.z())),0));
    }
    private static V joint(V root,V end,double length,V pole) {
        V axis=end.sub(root);
        double span=axis.length();
        if(span<.025||span>length*3)return null;
        axis=axis.unit();
        V out=pole.sub(axis.mul(axis.dot(pole)));
        if(out.length()<1e-5) {
            V ref=Math.abs(axis.y())<.8?V.Y:V.Z;
            out=ref.sub(axis.mul(axis.dot(ref)));
        }
        double offset=Math.sqrt(Math.max(0,length*length-span*span*.25));
        // The YSM skeleton retains its own bone lengths even for an unreachable endpoint.
        return root.add(end).mul(.5).add(out.unit().mul(offset));
    }
}
