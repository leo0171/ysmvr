package com.elfmcys.ysmvr.lab;

import com.elfmcys.ysmvr.LabIkAdapter;
import org.joml.Vector3f;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;
import java.util.ArrayList;
import java.util.List;

/** The offline scene has a level room floor and no entity transform or calibration state. */
final class LabSolver {
    record Body(double height,double span,double leg,double shoulders,boolean shrug,boolean spine,boolean balance) {
        static final Body DEFAULT=new Body(1.75,1.634,.89,.394,false,false,false);
        double torso(){return .454*(height/1.75);}
        double arm(){return (span-shoulders)*.5;}
        Body adjust(int i,int delta) {
            double[] values={height,span,leg,shoulders};
            double value=values[i]+delta*.01;
            values[i]=MotionSession.clamp(value,new double[]{1.1,1.0,.48,.20}[i],new double[]{2.35,2.55,1.3,.70}[i]);
            return new Body(values[0],values[1],values[2],values[3],shrug,spine,balance);
        }
        Body toggle(int i){return new Body(height,span,leg,shoulders,shrug^(i==0),spine^(i==1),balance^(i==2));}
    }
    record Output(Frame frame,Body body,V left,V right,V spineUp,int solved) {
        V shoulder(boolean l){return l?left:right;}
        boolean solved(Joint j){return (solved&j.bit())!=0;}
    }
    private static Vector3f local(Point w,V p) {
        V d=p.sub(w.pos()),r=w.rotation();
        return new Vector3f((float)d.dot(V.X.rotate(r)),(float)d.dot(V.Y.rotate(r)),(float)-d.dot(V.Z.rotate(r)));
    }
    private static V world(Point w,Vector3f p) {
        return w.pos().add(new V(p.x,p.y,-p.z).rotate(w.rotation()));
    }
    static Output solve(LinkedPose input,Body spec) {
        Frame f=input.forSkeleton();
        if(!f.has(WAIST))return new Output(f,spec,V.ZERO,V.ZERO,V.Y,0);
        Point pelvis=f.point(WAIST);
        V up=V.Y.rotate(pelvis.rotation()),side=V.X.rotate(pelvis.rotation());
        boolean horizontal=Math.abs(up.y())<.53;
        if(spec.balance&&!horizontal&&f.has(LEFT_FOOT)&&f.has(RIGHT_FOOT)) {
            double lift=f.point(RIGHT_FOOT).pos().y()-f.point(LEFT_FOOT).pos().y();
            double amount=MotionSession.clamp(lift*.31,-.055,.055);
            pelvis=new Point(pelvis.pos().add(side.mul(amount)),pelvis.rotation());
        }
        var p=new ArrayList<>(f.points());
        p.set(WAIST.ordinal(),pelvis);
        V spine=up;
        if(spec.spine&&f.has(HEAD)) {
            V neck=f.point(HEAD).pos().sub(pelvis.pos()).sub(V.Z.rotate(pelvis.rotation()).mul(.042));
            if(neck.length()>.18)spine=up.mul(.38).add(neck.unit().mul(.62)).unit();
        }
        V[] shoulders=new V[2];
        int solved=0;
        for(int i=0;i<2;i++) {
            boolean left=i==0;
            int sign=left?1:-1;
            Joint hand=left?LEFT_HAND:RIGHT_HAND,elbow=left?LEFT_ELBOW:RIGHT_ELBOW;
            Joint foot=left?LEFT_FOOT:RIGHT_FOOT,knee=left?LEFT_KNEE:RIGHT_KNEE;
            V shoulder=pelvis.pos().add(spine.mul(spec.torso())).add(side.mul(sign*spec.shoulders*.5));
            if(spec.shrug && f.has(hand)) {
                double high=f.point(hand).pos().sub(shoulder).dot(up);
                shoulder=shoulder.add(up.mul(MotionSession.clamp(high*.18,0,.085)));
            }
            shoulders[i]=shoulder;
            if(chain(input,p,pelvis,shoulder,hand,elbow,hand==LEFT_HAND,true,horizontal,spec.arm()))solved|=hand.bit();
            if(chain(input,p,pelvis,MotionLibrary.hip(pelvis,sign),foot,knee,left,false,horizontal,spec.leg))solved|=foot.bit();
        }
        return new Output(new Frame(f.mask(),p),spec,shoulders[0],shoulders[1],spine,solved);
    }
    private static boolean chain(LinkedPose link,List<Point> p,Point waist,V base,Joint distal,Joint joint,
                                 boolean left,boolean arm,boolean horizontal,double length) {
        Frame f=link.pose();
        if(!f.has(distal)||!f.has(joint))return false;
        Point end=p.get(distal.ordinal());
        V dst=arm?end.pos():MotionLibrary.ankle(end);
        // A missing sensor has no measured pole. The production solver supplies the fallback.
        var hint=link.inferred(joint)&&(link.lowerLegs()&distal.bit())==0?null:local(waist,f.point(joint).pos());
        var chain=LabIkAdapter.solve(arm,horizontal,local(waist,base),(float)(length*.5),
                local(waist,dst),hint,left);
        if(chain==null)return false;
        V tip=world(waist,chain.end()).add(end.pos().sub(dst));
        p.set(distal.ordinal(),new Point(tip,end.rotation()));
        p.set(joint.ordinal(),new Point(world(waist,chain.joint()),f.point(joint).rotation()));
        return true;
    }
}
