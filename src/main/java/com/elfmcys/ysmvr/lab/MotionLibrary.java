package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.ArrayList;
import java.util.Arrays;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

enum MotionLibrary {
    IDLE("ysmvr.motion.relaxed_stance", 4), TPOSE("ysmvr.motion.t_pose", 4), SQUAT("ysmvr.motion.half_squat", 5), DEEP("ysmvr.motion.deep_squat", 6),
    LEFT("ysmvr.motion.lift_left_foot", 4), RIGHT("ysmvr.motion.lift_right_foot", 4), STEPS("ysmvr.motion.switch_feet", 4), WALK("ysmvr.motion.march_in_place", 2),
    LYING("ysmvr.motion.turn_head_back", 6), SIDE("ysmvr.motion.turn_head_side", 6), BEND("ysmvr.motion.bend_knee_back", 6), WINGS("ysmvr.motion.flap_arms", 3),
    WRIST("ysmvr.motion.turn_wrist", 4), TWIST("ysmvr.motion.twist_waist", 5),
    FORWARD("ysmvr.motion.step_forward",4), BACK("ysmvr.motion.step_back",4), STRAFE("ysmvr.motion.sidestep",4), LUNGE("ysmvr.motion.lunge",5),
    RUN("ysmvr.motion.run_in_place",2), JUMP("ysmvr.motion.jump",3), STEPUP("ysmvr.motion.climb_steps",4), CROUCH("ysmvr.motion.low_sidestep",5),
    SEAT("ysmvr.motion.sit_and_stand",6), BOW("ysmvr.motion.bow",4), PICK("ysmvr.motion.pick_up_item",5), LEAN("ysmvr.motion.lean_sideways",4),
    HIGH("ysmvr.motion.high_knees",4), HEEL("ysmvr.motion.tiptoes",3),
    WAVE_L("ysmvr.motion.wave_left",4), WAVE_R("ysmvr.motion.wave_right",4), OVERHEAD("ysmvr.motion.stretch_up",4), REACH("ysmvr.motion.reach_forward",4),
    TOUCH("ysmvr.motion.touch_head",4), CLAP("ysmvr.motion.clap",3), ARMS("ysmvr.motion.cross_arms",4), HIPS("ysmvr.motion.hands_on_hips",4),
    NOD("ysmvr.motion.nod",3), SHAKE("ysmvr.motion.shake_head",3), PRONE("ysmvr.motion.turn_head_prone",5), ROLL("ysmvr.motion.roll_to_side",6),
    LOST("ysmvr.motion.r_foot_dropout",4), DRIFT("ysmvr.motion.wrist_drift",4);

    private final String label;
    String label() {return tr(label);}
    final int seconds;
    MotionLibrary(String label, int seconds) { this.label = label; this.seconds = seconds; }

    Clip build() {
        var frames = new ArrayList<Frame>(seconds * FPS);
        for (int i = 0; i < seconds * FPS; i++) frames.add(sample(i / (double)(seconds * FPS)));
        return new Clip(label(), false, frames);
    }

    private static double smooth(double v) {
        v = Math.min(1, Math.max(0, v));
        return v*v*(3 - 2*v);
    }

    private static double lift(double t) {
        return smooth((t - .06) * 3.5) * smooth((.94 - t) * 3.5);
    }

    static V hip(Point waist, int side) {
        return waist.pos().add(new V(side*.109, 0, 0).rotate(waist.rotation()));
    }

    static V shoulder(Point waist, int side) {
        return waist.pos().add(new V(side*.197, .454, 0).rotate(waist.rotation()));
    }

    static V ankle(Point foot) {
        return foot.pos().add(new V(0, .082, -.026).rotate(foot.rotation()));
    }

    // Place the intermediate joint on the intersection circle of the two fixed-length segments.
    private static V middle(V root, V end, double length, V pole) {
        V axis = end.sub(root).unit();
        V out = pole.sub(axis.mul(pole.dot(axis))).unit();
        double half = end.sub(root).length() / 2;
        return root.add(end).mul(.5).add(out.mul(Math.sqrt(Math.max(0, length*length - half*half))));
    }

    private Frame extra(double t) {
        double pulse=Math.pow(Math.sin(t*Math.PI),2), wave=Math.sin(2*Math.PI*t);
        double cycle=this==RUN?Math.sin(t*4*Math.PI):wave;
        boolean floor=this==PRONE||this==ROLL;
        double jump=this==JUMP?Math.max(0,1-22*Math.pow(t-.5,2))*.225:0;
        double dip=switch(this){
            case SEAT -> .421*lift(t);
            case BOW -> .03*pulse;
            case PICK -> .35*pulse;
            case LUNGE -> .25*pulse;
            case LEAN -> .038*Math.abs(wave);
            case CROUCH -> .246*lift(t);
            case JUMP -> .21*Math.pow(Math.sin(2*Math.PI*t),4);
            case RUN,STEPUP,HIGH -> .055*Math.abs(cycle);
            case FORWARD,BACK,STRAFE -> .075*pulse;
            default -> 0;
        };
        double pitch=switch(this){
            case PICK -> 66*pulse;
            case BOW -> 46*pulse;
            case LUNGE,CROUCH -> 18*pulse;
            case SEAT -> 12*lift(t);
            case PRONE -> 90;
            case ROLL -> -90;
            default -> 0;
        };
        double roll=this==LEAN?16*wave:0;
        V rotation=this==ROLL?new V(-90+85*pulse,90,90):new V(pitch,0,roll);
        double x=switch(this){case STRAFE -> -.14*pulse; case CROUCH -> .115*wave;default -> 0;};
        double z=switch(this){case LUNGE -> .17*pulse;case SEAT -> -.307*lift(t);case PICK -> -.158*pulse;default -> 0;};
        double rise=jump+(this==HEEL?.067*pulse:0);
        var waist=new Point(new V(x,floor?.345:.967-dip+rise,z),rotation);
        Point[] p=new Point[JOINTS.length];p[WAIST.ordinal()]=waist;
        V headAngles=switch(this){
            case NOD -> new V(26*wave,0,0);
            case SHAKE -> new V(0,48*wave,0);
            case PRONE -> new V(90,40*wave,0);
            default -> rotation;
        };
        p[HEAD.ordinal()]=new Point(waist.pos().add(new V(0,.665,.042).rotate(rotation)),headAngles);
        int mask=ALL;
        if(this==LOST&&t>=.36&&t<.61)mask&=~RIGHT_FOOT.bit();
        for(int s:new int[]{1,-1}) {
            boolean left=s>0;
            double turn=Math.max(0,cycle*s);
            V hip=hip(waist,s);
            double dx=.123*s,dy=rise,dz=.026,angle=0;
            if(!left) {
                switch(this) {
                    case FORWARD,BACK -> {dz+=(this==FORWARD?.335:-.335)*pulse;dy+=.105*Math.abs(wave);}
                    case STRAFE -> {dx-=.298*pulse;dy+=.08*Math.abs(wave);}
                    case LUNGE -> {dz+=.45*pulse;dy+=.05*Math.pow(wave,2);}
                    default -> {}
                }
            }
            switch(this) {
                case STEPUP -> {dz+=.235*turn;dy+=.22*turn;}
                case HIGH -> {dy+=.382*turn;dz+=.24*turn;}
                case RUN -> {dy+=.267*turn;dz-=.266*turn;}
                case CROUCH -> {dx+=.23*turn*s;dy+=.05*turn;}
                case HEEL -> angle=24*pulse;
                default -> {}
            }
            V foot=floor?hip.add(new V(0,-.957,.04).rotate(rotation)):new V(dx,dy,dz);
            Point sole=new Point(foot,floor?rotation:new V(angle,0,0));
            V bend=middle(hip,ankle(sole),.445,new V(.04*s,0,1).rotate(rotation));
            p[(left?LEFT_FOOT:RIGHT_FOOT).ordinal()]=sole;
            p[(left?LEFT_KNEE:RIGHT_KNEE).ordinal()]=new Point(bend,rotation);
            V shoulder=shoulder(waist,s);
            V neutral=new V(.09*s,-.59,.073),target=neutral;
            double weight=pulse;
            switch(this) {
                case WAVE_L,WAVE_R -> {if(left==(this==WAVE_L))target=new V(s*(.21+.14*Math.sin(8*Math.PI*t)),.315,.22);}
                case OVERHEAD -> target=new V(.155*s,.578,.064);
                case REACH -> target=new V(.025*s,0,.615);
                case TOUCH -> {if(!left)target=new V(.118,.305,.073);}
                case ARMS -> target=new V(-.325*s,-.122,.17+s*.037);
                case CLAP -> {weight=lift(t);target=new V(s*(-.151+.196*Math.pow(Math.sin(4*Math.PI*t),2)),-.08,.39);}
                case HIPS -> target=new V(-.055*s,-.409,.086);
                case RUN -> {target=new V(s*.088,-.266,.22-s*.21*cycle);weight=1;}
                case PICK -> {if(!left)target=new V(-.018,-.246,.547);}
                case SEAT -> {target=new V(.03*s,-.32,.32);weight=lift(t);}
                case JUMP -> target=new V(.166*s,.438,.311);
                case PRONE,ROLL -> {target=new V(.05*s,-.54,.032);weight=1;}
                default -> {}
            }
            V reach=neutral.mul(1-weight).add(target.mul(weight));
            if(this==OVERHEAD || this==JUMP) {
                double a=(this==JUMP?2.55:2.97)*weight;
                reach=new V(.117*s,-.59*Math.cos(a),.59*Math.sin(a));
            }
            V hand=shoulder.add(reach.rotate(rotation));
            V pole=floor?new V(.21*s,-.4,-.6):new V(.62*s,-.55,-.84);
            V elbow=middle(shoulder,hand,.31,pole.rotate(rotation));
            V aim=hand.sub(elbow).unit();
            V r=new V(-Math.toDegrees(Math.asin(aim.y())),Math.toDegrees(Math.atan2(-aim.x(),aim.z())),0);
            // Inject a tracker error after posing the arm. The elbow must stay still.
            if(this==DRIFT&&!left)hand=hand.add(reach.unit().mul(.24*t));
            p[(left?LEFT_HAND:RIGHT_HAND).ordinal()]=new Point(hand,r);
            p[(left?LEFT_ELBOW:RIGHT_ELBOW).ordinal()]=new Point(elbow,r);
        }
        return new Frame(mask,Arrays.asList(p));
    }

    private Frame sample(double t) {
        if(ordinal()>TWIST.ordinal())return extra(t);
        double wave = Math.sin(2*Math.PI*t);
        double squat = this == SQUAT || this == DEEP ? lift(t) : 0;
        double depth = (this == DEEP ? .472 : .255)*squat;
        double yaw = this == TWIST ? 34*wave : 0;
        double shift = switch (this) {
            case LEFT -> -lift(t);
            case RIGHT -> lift(t);
            case STEPS -> lift(2*t) - lift(2*t-1);
            case WALK -> -wave;
            default -> 0;
        };
        boolean laying = this == LYING || this == SIDE || this == BEND;
        V body = laying ? new V(-90, 0, 0) : new V(squat*(this == DEEP ? 27 : 17), yaw, 0);
        // Roll around the longitudinal axis while retaining the same head-to-feet direction.
        if (this == SIDE) body = new V(0, 90, 90);
        Point pelvis = new Point(laying ? new V(0, this == SIDE ? .252 : .14, 0)
                : new V(.067*shift, .967 - depth + (this == IDLE ? .002*wave : 0), -.145*squat), body);
        var p = new Point[JOINTS.length];
        p[WAIST.ordinal()] = pelvis;
        V headRot = this==BEND ? body : laying ? new V(body.x()+42*wave, 90, 90) : new V(0, yaw*.45, 0);
        p[HEAD.ordinal()] = new Point(pelvis.pos().add(new V(0,.665,.042).rotate(body)), headRot);
        for (int s : new int[]{1,-1}) {
            boolean left = s == 1;
            double up = s*shift < 0 ? Math.abs(shift) : 0;
            if (this == WALK) up = up*up;
            double bend = this == BEND ? lift(2*t-(left ? 1 : 0)) : 0;
            V hip = hip(pelvis, s);
            V foot = laying ? hip.add(new V(0, -.966 + .416*bend, -.048).rotate(body))
                    : new V(s*.123, up*(this == WALK ? .165 : .253), .026+up*.121);
            V footRot = laying ? body : new V(up*12,0,0);
            Point sole = new Point(foot,footRot);
            V knee = middle(hip, ankle(sole), .445, new V(.095*s,0,1).rotate(body));
            p[(left ? LEFT_FOOT : RIGHT_FOOT).ordinal()] = sole;
            p[(left ? LEFT_KNEE : RIGHT_KNEE).ordinal()] = new Point(knee, new V(
                    -Math.toDegrees(Math.asin(Math.min(1, Math.max(-1,knee.sub(hip).unit().dot(V.Z.rotate(body))))))+body.x(),
                    body.y(),body.z()));
            V shoulder = shoulder(pelvis,s);
            V reach = new V(s*.094, -.599, .089);
            if (this == TPOSE) reach = new V(s*.62, 0, 0);
            if (squat > 0) {
                double a = squat*1.69;
                reach = new V(.09*s, -.599*Math.cos(a), .599*Math.sin(a));
            }
            if (this == WALK) reach = new V(.094*s, -.546, .068+s*wave*.164);
            if (laying) reach = new V(s*.131, -.59, -.04);
            if (this == SIDE) reach = new V(.045, -.43, .398);
            boolean folded = this == WINGS || (this == WRIST && !left);
            if (folded) reach = new V(-s*.113,-.107,.285);
            V hand = shoulder.add(reach.rotate(body));
            double flap = this == WINGS ? (.5-.5*Math.cos(t*2*Math.PI)) : 0;
            V pole = folded ? new V(s*(.18+flap), -1+flap, -.27) : new V(s*.18, -.4, -1);
            if (this == SIDE) pole = new V(.24, -.85, -.72);
            V elbow = middle(shoulder, hand, .31, pole.rotate(body));
            V forearm = hand.sub(elbow).unit();
            double pitch = -Math.toDegrees(Math.asin(Math.min(1,Math.max(-1,forearm.y()))));
            double handYaw = Math.toDegrees(Math.atan2(-forearm.x(), forearm.z()));
            double roll = this == WRIST && !left ? 96*wave : 0;
            p[(left ? LEFT_ELBOW : RIGHT_ELBOW).ordinal()] = new Point(elbow, new V(pitch, handYaw,0));
            p[(left ? LEFT_HAND : RIGHT_HAND).ordinal()] = new Point(hand, new V(pitch, handYaw,roll));
        }
        return new Frame(ALL, Arrays.asList(p));
    }
}
