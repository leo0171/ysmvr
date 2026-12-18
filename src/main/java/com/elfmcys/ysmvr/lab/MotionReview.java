package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.*;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

/** Incremental scan of the current editor state, isolated from hardware and the live controller. */
final class MotionReview {
    record Finding(int start,int end,String label,double peak) {
        String message() {
            return peak>0?label+String.format(Locale.ROOT,tr("ysmvr.review.max_1f_cm"),peak*100):label;
        }
    }
    final List<Finding> findings=new ArrayList<>();
    private final Map<String,Integer> last=new HashMap<>();
    private int cursor,seen;
    private Frame previous,previousOutput;
    private int total;
    int progress() {return total==0?0:100*cursor/total;}
    void reset() {cursor=total=seen=0;previous=previousOutput=null;last.clear();findings.clear();}
    void advance(MotionSession session,boolean linked,int shins,LabSolver.Body spec) {
        total=session.clip.size();
        long limit=System.nanoTime()+2_000_000L;
        int steps=0;
        while(cursor<total&&steps++<128) {
            var raw=session.frame(cursor);
            var pose=LinkedPose.resolve(raw,linked,shins);
            inspect(raw,LabSolver.solve(pose,spec),shins);
            if(System.nanoTime()>limit)break;
        }
    }
    private void report(String key,String label,double value) {
        Integer tail=last.get(key);
        if(tail!=null) {
            var event=findings.get(tail);
            if(cursor-event.end<=3){
                findings.set(tail,new Finding(event.start,cursor,event.label(),Math.max(event.peak,value)));
                return;
            }
        }
        if(findings.size()>=2000)return;
        last.put(key,findings.size());
        findings.add(new Finding(cursor,cursor,label,value));
    }
    void inspect(Frame raw,LabSolver.Output solved,int shins) {
        Frame out=solved.frame();
        if(previous!=null)for(Joint j:JOINTS) {
            if((seen&j.bit())!=0&&!raw.has(j))report("missing"+j,j.label()+tr("ysmvr.review.input_lost"),0);
            if(!previous.has(j)||!raw.has(j))continue;
            double jump=raw.point(j).pos().sub(previous.point(j).pos()).length();
            if(jump>.16)report("jump"+j,j.label()+tr("ysmvr.review.frame_jump"),jump);
            if(out.has(j)&&previousOutput.has(j)&&j.ordinal()>=6) {
                double shift=out.point(j).pos().sub(previousOutput.point(j).pos()).length();
                if(shift>.16)report("ik"+j,j.label()+tr("ysmvr.review.ik_jump"),shift);
            }
        }
        if(out.has(WAIST))for(int side:new int[]{1,-1}) {
            Joint hand=side==1?LEFT_HAND:RIGHT_HAND,foot=side==1?LEFT_FOOT:RIGHT_FOOT;
            Joint knee=side==1?LEFT_KNEE:RIGHT_KNEE;
            var waist=out.point(WAIST);
            if(solved.solved(hand)) {
                double gap=raw.point(hand).pos().sub(out.point(hand).pos()).length();
                if(gap>.06)report("reach"+hand,hand.label()+tr("ysmvr.review.beyond_reach"),gap);
            }
            if(V.Y.rotate(waist.rotation()).y()<.65)continue;
            if(solved.solved(foot)&&(shins&foot.bit())==0) {
                double in=raw.point(foot).pos().y(),y=out.point(foot).pos().y();
                if(Math.abs(in)<=.035&&y>.045)report("float"+foot,foot.label()+tr("ysmvr.review.lifted_instead_of_planted"),y);
                if(y<-.04)report("sink"+foot,foot.label()+tr("ysmvr.review.below_floor"),-y);
            }
            if(raw.has(knee)&&raw.has(foot)&&raw.has(WAIST)) {
                V hip=MotionLibrary.hip(raw.point(WAIST),side);
                V mid=hip.add(MotionLibrary.ankle(raw.point(foot))).mul(.5);
                double backward=mid.sub(raw.point(knee).pos()).dot(V.Z.rotate(waist.rotation()));
                if(backward>.065)report("reverse"+knee,knee.label()+tr("ysmvr.review.possible_reversal"),backward);
            }
        }
        seen|=raw.mask();
        previous=raw;previousOutput=out;cursor++;
    }
    Finding nearest(int frame) {
        Finding match=null;
        for(Finding event:findings) {
            if(event.start>frame)break;
            if(event.end>=frame)match=event;
        }
        return match;
    }
}
