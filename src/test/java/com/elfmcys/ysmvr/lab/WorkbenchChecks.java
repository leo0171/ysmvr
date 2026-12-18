package com.elfmcys.ysmvr.lab;

import java.util.*;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

public final class WorkbenchChecks {
    static void require(boolean value,String name) {
        if(!value)throw new AssertionError(name);
    }
    static void length(double d,double target,String label) {
        require(Math.abs(d-target)<.0001,label+" "+d);
    }
    public static void main(String[] args) {
        int frames=0,chains=0;
        for(var preset:MotionLibrary.values()) {
            var clip=preset.build();
            for(Frame input:clip.frames()) {
                frames++;
                var linked=LinkedPose.resolve(input,true,0);
                for(var body:List.of(LabSolver.Body.DEFAULT,new LabSolver.Body(1.52,1.41,.76,.31,true,true,true))) {
                    var result=LabSolver.solve(linked,body);
                    Frame f=result.frame();
                    for(Point pt:f.points())require(Double.isFinite(pt.pos().length()),preset.name());
                    for(int side:new int[]{-1,1}){
                        boolean l=side==1;
                        Joint h=l?LEFT_HAND:RIGHT_HAND,e=l?LEFT_ELBOW:RIGHT_ELBOW;
                        Joint foot=l?LEFT_FOOT:RIGHT_FOOT,k=l?LEFT_KNEE:RIGHT_KNEE;
                        if(result.solved(h)){
                            chains++;
                            length(result.shoulder(l).sub(f.point(e).pos()).length(),body.arm()*.5,"arm");
                            length(f.point(e).pos().sub(f.point(h).pos()).length(),body.arm()*.5,"forearm");
                        }
                        if(result.solved(foot)){
                            chains++;
                            length(MotionLibrary.hip(f.point(WAIST),side).sub(f.point(k).pos()).length(),body.leg()*.5,"thigh");
                            length(f.point(k).pos().sub(MotionLibrary.ankle(f.point(foot))).length(),body.leg()*.5,"shin");
                        }
                    }
                }
            }
        }
        require(chains>frames*7,"missing chains");
        var neutral=MotionLibrary.IDLE.build().frames().get(0);
        var keys=new KeySequence();keys.add(neutral);
        var edited=new ArrayList<>(neutral.points());
        edited.set(RIGHT_HAND.ordinal(),new Point(new V(1.7,1,0),V.ZERO));
        edited.set(LEFT_KNEE.ordinal(),new Point(new V(.11,.5,-.24),V.ZERO));
        Frame bad=new Frame(ALL,edited);keys.add(bad);
        Clip c=keys.build(false);
        require(c.size()==51&&c.frames().get(0).equals(neutral)&&c.frames().get(50).equals(bad),"keys");
        var review=new MotionReview();
        for(Frame item:List.of(neutral,bad,new Frame(7,bad.points()))) {
            review.inspect(item,LabSolver.solve(LinkedPose.resolve(item,true,0),LabSolver.Body.DEFAULT),0);
        }
        for(String label:new String[]{"输入中断","反折","跳动","臂长"})
            require(review.findings.stream().anyMatch(e->e.message().contains(label)),label);
        var shortLeg=new LabSolver.Body(1.75,1.63,.72,.39,false,false,false);
        review.inspect(neutral,LabSolver.solve(LinkedPose.resolve(neutral,true,0),shortLeg),0);
        require(review.findings.stream().anyMatch(e->e.message().contains("解算抬高")),"floating feet");
        review.reset();
        var source=new MotionSession();
        source.preset(MotionLibrary.DRIFT);
        while(review.progress()<100)review.advance(source,true,0,LabSolver.Body.DEFAULT);
        var reach=review.findings.stream().filter(e->e.label().contains("右手超出臂长")).findFirst().orElseThrow();
        require(reach.start()>0&&reach.end()==199&&reach.peak()>.21&&reach.peak()<.24,"drift interval and peak");
        source.preset(MotionLibrary.LOST);
        source.toggle(RIGHT_FOOT.ordinal());
        review.reset();
        while(review.progress()<100)review.advance(source,true,0,LabSolver.Body.DEFAULT);
        require(review.findings.stream().noneMatch(e->e.label().contains("输入中断")),"disabled input is not a dropout");
        keys.undo();keys.add(new Frame(7,bad.points()));
        require(keys.build(true).frames().get(1).mask()==7,"missing input stays missing");
        require(LabSolver.solve(LinkedPose.resolve(new Frame(0,neutral.points()),true,0),shortLeg).solved()==0,"empty");
        System.out.println("WorkbenchChecks: "+frames+" frames, "+chains+" solved chains, alerts and interpolation passed");
    }
}
