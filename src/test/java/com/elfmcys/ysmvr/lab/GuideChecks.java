package com.elfmcys.ysmvr.lab;

import java.util.*;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

public final class GuideChecks implements LabCanvas,GuideView.Actions {
    final StringBuilder labels=new StringBuilder();
    boolean close;
    int requests,commits;
    double scale;
    final GuideView guide=new GuideView(this,()->close=true);
    final Frame standing=MotionLibrary.TPOSE.build().frames().get(0);
    long now=50_000_000L;
    private static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);}
    @Override public boolean calibrate(){requests++;return true;}
    @Override public boolean apply(double newScale){scale=newScale;commits++;return true;}
    @Override public void text(String s,double x,double y,double size,double max,int c,boolean center){
        check(x>=0&&y>=0&&x<MotionLab.WIDTH&&y<MotionLab.HEIGHT,"text out of viewport");
        labels.append(s).append('|');
    }
    @Override public void quad(double x,double y,double ux,double uy,double vx,double vy,int c){
        check(Double.isFinite(x+y+ux+uy+vx+vy),"bad geometry");
    }
    @Override public void clip(int x,int y,int w,int h){}
    @Override public void unclip(){}
    void render(){labels.setLength(0);guide.draw(this,-1,-1);}
    void press(int x,int y){guide.click(x,y);render();}
    void sample(Frame input,boolean pending,boolean success) {
        guide.sample(input,ALL,"default",new String[10],.94,pending,success,now+=50_000_000);render();
    }
    void expect(String value){check(labels.indexOf(value)>=0,value+" missing");}
    void run() {
        guide.calibrationState(63,0);
        sample(new Frame(7,standing.points()),false,false);
        press(256,68);expect("等待腰部和双脚");press(410,320);check(requests==0,"guard incomplete setup");
        sample(standing,false,false);press(410,320);expect("确认并开始倒计时");
        press(611,320);check(requests==0,"cancel safe");
        press(410,320);press(410,320);check(requests==1,"single calibration");
        guide.calibrationState(63,2);sample(standing,true,false);expect("2 秒");
        press(410,320);check(requests==1,"busy disabled");
        sample(standing,false,true);expect("校准已写入");
        press(389,68);
        for(int i=0;i<22;i++)sample(standing,false,false);
        expect("双脚位置稳定");
        var moved=new ArrayList<>(standing.points());
        var foot=moved.get(LEFT_FOOT.ordinal());
        moved.set(LEFT_FOOT.ordinal(),new Point(foot.pos().add(new V(.035,0,0)),foot.rotation()));
        sample(new Frame(ALL,moved),false,false);expect("等待稳定");
        press(492,68);press(562,315);press(619,68);check(commits==0,"staged only");
        press(444,344);press(444,344);
        check(commits==1&&Math.abs(scale-.95)<1e-6,"confirmed scale");
        press(640,20);check(close,"exit");
        GuideView demo=new GuideView(null,()->{});
        demo.demo(standing,standing.mask(),now);
        for(int i=0;i<6;i++){
            demo.draw(this,0,0);demo.click(48+i*112,69);demo.draw(this,0,0);
            demo.click(401,316);
        }
        check(requests==1&&commits==1,"demo isolated");
        System.out.println("GuideChecks: 6 steps, hardware prerequisites, countdown, stability, save and read-only demo passed");
    }
    public static void main(String[] a){new GuideChecks().run();}
}
