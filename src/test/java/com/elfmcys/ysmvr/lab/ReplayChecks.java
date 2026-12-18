package com.elfmcys.ysmvr.lab;

import java.util.*;
import java.io.*;
import java.nio.file.*;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

public final class ReplayChecks {
    private static void check(boolean test,String what) {if(!test)throw new AssertionError(what);}
    private static void near(V a,V b,String name){check(a.sub(b).length()<1e-5,name);}
    public static void main(String[] args)throws Exception {
        var input=MotionLibrary.STEPS.build().frames().get(50);
        Frame hands=new Frame(7,input.points());
        var arms=LinkedPose.resolve(hands,true,0);
        check(arms.inferred(WAIST)&&arms.inferred(LEFT_ELBOW)&&arms.inferred(RIGHT_ELBOW),"three point arms");
        check(arms.pose().mask()==(7|WAIST.bit()|LEFT_ELBOW.bit()|RIGHT_ELBOW.bit()),"no guessed legs");
        var ghost=new ArrayList<>(input.points());
        for(Joint j:JOINTS)if(!hands.has(j))ghost.set(j.ordinal(),new Point(new V(9,9,9),new V(52,90,70)));
        check(LinkedPose.resolve(new Frame(7,ghost),true,0).equals(arms),"no dependence on disabled trackers");
        check(LinkedPose.resolve(hands,false,0).estimated()==0,"inference off");
        check(LinkedPose.resolve(input,true,ALL).pose().equals(input),"valid sensors win");
        check(LinkedPose.resolve(new Frame(0,input.points()),true,0).pose().mask()==0,"empty capture");
        check(LinkedPose.resolve(new Frame(7,MotionLibrary.LYING.build().frames().get(0).points()),true,0).estimated()==0,
                "no guessed pelvis under low HMD");
        Frame six=new Frame(63,input.points());
        var legs=LinkedPose.resolve(six,true,0);
        check(legs.inferred(LEFT_KNEE)&&legs.inferred(RIGHT_KNEE)&&legs.pose().mask()==ALL,"missing thighs");
        check(legs.pose().point(RIGHT_KNEE).pos().z()>legs.pose().point(WAIST).pos().z(),"forward pole");
        var shin=LinkedPose.resolve(six,true,RIGHT_FOOT.bit());
        near(MotionLibrary.ankle(shin.forSkeleton().point(RIGHT_FOOT)),six.point(RIGHT_FOOT).pos(),"shin anchor");
        check(shin.pose().point(RIGHT_FOOT).equals(six.point(RIGHT_FOOT)),"measured lower leg unaltered");
        check(shin.pose().point(LEFT_KNEE).equals(legs.pose().point(LEFT_KNEE)),"isolation");
        check(six.mask()==63&&six.points().equals(input.points()),"input remains raw");
        int checks=0;
        for(var preset:MotionLibrary.values())for(Frame f:preset.build().frames()) {
            for(int mask:new int[]{0,7,63,255,1023,1023^RIGHT_KNEE.bit(),1023^LEFT_ELBOW.bit()}) {
                var derived=LinkedPose.resolve(new Frame(mask,f.points()),true,0);
                check((derived.estimated()&mask)==0,"real part overwritten");
                for(Joint j:JOINTS) {
                    var p=derived.pose().point(j);
                    check(Double.isFinite(p.pos().length()+p.rotation().length()),"finite result");
                    if((mask&j.bit())!=0)check(f.point(j).equals(p),"measured joint invariant");
                }
                checks++;
            }
        }
        roundTrip();
        if(args.length>0)model(Path.of(args[0]));
        System.out.println("ReplayChecks: "+checks+" IK cases, V2 timing, masks, rotation and corruption checks passed");
    }
    static void roundTrip()throws Exception {
        var sample=new ViveTake.Pose(.2,1.55,-.3,0,0,0,1);
        near(sample.preview().pos(),new V(-.2,1.55,.3),"room basis");
        double half=Math.sqrt(.5);
        Point yaw=new ViveTake.Pose(0,1,0,0,(float)half,0,(float)half).preview();
        near(V.Z.rotate(yaw.rotation()),V.X,"yaw");
        Point lying=new ViveTake.Pose(0,1,0,(float)half,0,0,(float)half).preview();
        near(V.Z.rotate(lying.rotation()),V.Y,"supine");
        check(!new ViveTake.Pose(0,0,0,0,0,0,0).valid(),"bad quaternion");
        var rec=new ViveTake(100,20);
        rec.add(new ViveTake.Sample(0,3,true,false,Map.of(HEAD,sample,LEFT_FOOT,sample)));
        check(!rec.due(3000100)&&rec.due(10000100),"rate limit");
        rec.add(new ViveTake.Sample(19_555,3,true,false,Map.of(HEAD,sample)));
        rec.add(new ViveTake.Sample(201_000,3,true,false,Map.of(HEAD,sample,LEFT_FOOT,sample)));
        rec.add(new ViveTake.Sample(250_000,0,false,false,Map.of()));
        check(rec.finished(20_000_000_100L)&&rec.duration(20_100_000_100L)==20_000_000L,"duration cap");
        var folder=Files.createTempDirectory("ysmvr-v2-");
        try {
            var path=rec.save(folder,270_000);
            check(Recording.list(folder).get(0).equals(path),"shared library");
            var clip=Recording.read(path);
            check(clip.size()==14 && clip.leftHanded(),"real replay length");
            check(clip.frames().get(0).has(LEFT_FOOT)&&!clip.frames().get(1).has(LEFT_FOOT),"timestamps");
            check(clip.frames().get(7).mask()==0&&clip.frames().get(11).has(LEFT_FOOT)&&
                    clip.frames().get(13).mask()==0,"gap recovery and outage");
            byte[] src=Files.readAllBytes(path);
            for(int n:new int[]{1,5,17,src.length-1,src.length+1}) {
                Files.write(path,Arrays.copyOf(src,n));
                try { Recording.read(path); throw new AssertionError("corrupt VR stream accepted"); }
                catch(IOException expected) {}
            }
            Files.delete(path);
        } finally { Files.delete(folder); }
    }
    static void model(Path src)throws Exception {
        var avatar=YsmAvatar.open(src);
        var scene=new BodyScene();
        scene.model=avatar;scene.showModel=true;
        var digests=new HashSet<Integer>();
        var canvas=new LabCanvas(){
            public void quad(double a,double b,double c,double d,double e,double f,int color){}
            public void text(String t,double a,double b,double c,double d,int e,boolean center){}
            public void clip(int a,int b,int c,int d){}
            public void unclip(){}
            public void model(int x,int y,int w,int h,YsmAvatar.Surface s){
                check(Arrays.stream(s.colors()).filter(i->i!=0).count()>2500,"visible avatar");
                digests.add(Arrays.hashCode(s.colors()));
            }
        };
        for(var motion:MotionLibrary.values()) {
            var clip=motion.build();
            scene.reset(clip.frames().get(0));
            for(int i=0;i<clip.size();i+=25) {
                var frame=clip.frames().get(i);
                scene.draw(canvas,LinkedPose.resolve(frame,true,0),0);
                scene.draw(canvas,LinkedPose.resolve(new Frame(63,frame.points()),true,0),0);
            }
        }
        check(digests.size()>45,"animated geometry");
        System.out.println("YSM model rasterized with "+digests.size()+" distinct outputs");
    }
}
