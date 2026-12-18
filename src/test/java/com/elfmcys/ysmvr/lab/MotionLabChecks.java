package com.elfmcys.ysmvr.lab;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;
import static com.elfmcys.ysmvr.lab.MotionLibrary.*;

public final class MotionLabChecks {
    private static void require(boolean pass,String description) {
        if (!pass) throw new AssertionError(description);
    }
    private static void length(V a,V b,double expected,String message) {
        require(Math.abs(a.sub(b).length()-expected)<1e-6, message+" length="+a.sub(b).length());
    }
    public static void main(String[] args) throws Exception {
        int frames=0;
        for(var preset:MotionLibrary.values()) {
            var clip=preset.build();
            require(clip.size()==preset.seconds*FPS,"duration");
            int frameIndex=0;
            for (Frame f:clip.frames()) {
                frames++;
                require(f.mask()==ALL||(preset==LOST&&f.mask()==(ALL^RIGHT_FOOT.bit())),"valid input or designated outage");
                for(Point point:f.points()) {
                    require(Double.isFinite(point.rotation().length()+point.pos().length()),"finite tracker pose");
                    require(point.pos().y()>=-1e-6,preset+" below floor "+point);
                }
                for(int side:new int[]{-1,1}) {
                    Point waist=f.point(WAIST);
                    Point foot=f.point(side==1?LEFT_FOOT:RIGHT_FOOT);
                    V knee=f.point(side==1?LEFT_KNEE:RIGHT_KNEE).pos();
                    V elbow=f.point(side==1?LEFT_ELBOW:RIGHT_ELBOW).pos();
                    length(hip(waist,side),knee,.445,preset+" thigh");
                    length(ankle(foot),knee,.445,preset+" shin");
                    length(shoulder(waist,side),elbow,.31,preset+" upper arm");
                    var hand=f.point(side==1?LEFT_HAND:RIGHT_HAND).pos();
                    if(preset==DRIFT&&side==-1) {
                        var origin=clip.frames().get(0);
                        length(origin.point(RIGHT_ELBOW).pos(),elbow,0,"fixed elbow");
                        length(origin.point(RIGHT_HAND).pos(),hand,.24*frameIndex/clip.size(),"injected drift");
                    } else length(hand,elbow,.31,preset+" forearm");
                    if (preset==SQUAT || preset==DEEP)
                        require(foot.pos().y()==0 && knee.z()>hip(waist,side).z(),"planted squat with forward knees");
                }
                frameIndex++;
            }
        }
        var steps=STEPS.build();
        require(steps.frames().get(50).point(LEFT_FOOT).pos().y()==0 &&
                steps.frames().get(50).point(RIGHT_FOOT).pos().y()>.20,"right lift");
        require(steps.frames().get(150).point(RIGHT_FOOT).pos().y()==0 &&
                steps.frames().get(150).point(LEFT_FOOT).pos().y()>.20,"left lift");
        require(BEND.build().frames().get(75).point(RIGHT_KNEE).pos().y()>.40,"supine knee up");
        require(SIDE.build().frames().get(0).point(HEAD).pos().z()<-.6,"side pose keeps head-to-foot axis");
        var hands=WRIST.build();
        length(hands.frames().get(0).point(RIGHT_HAND).pos(),hands.frames().get(50).point(RIGHT_HAND).pos(),0,"fixed wrist");
        require(hands.frames().get(50).point(RIGHT_HAND).rotation().z()>90,"wrist rotates");
        var session=new MotionSession();
        session.advance(.5);
        require(session.index==25,"independent clock");
        session.seek(42);session.advance(3);
        require(session.index==42&&!session.playing,"pause by seeking");
        session.seek(199);session.loop=false;session.playPause();
        require(session.index==0,"restart at end");
        session.advance(6);
        require(session.index==199&&!session.playing,"stop on last sample");
        session.loop=true;session.speed=0;session.playPause();session.advance(4.0);
        require(session.index==50,"quarter speed");
        session.advance(12);
        require(session.index==0,"loop");
        for (int n:new int[]{3,6,8,10}) {
            session.cycleProfile();
            require(Integer.bitCount(session.current().mask())==n,"point profiles");
        }
        session.toggle(LEFT_ELBOW.ordinal());
        session.selected=RIGHT_HAND.ordinal();
        session.edit(2,.15);session.edit(5,-33);session.fault();
        require(session.current().equals(session.current()),"repeatable jitter");
        session.fault();
        require(session.frame(199).point(RIGHT_HAND).pos().x()>session.clip.frames().get(199).point(RIGHT_HAND).pos().x(),"drift");
        session.fault();
        require(session.frame(29).has(RIGHT_HAND) && !session.frame(30).has(RIGHT_HAND)
                && session.frame(50).has(RIGHT_HAND),"drop and recover");
        session.leftHanded=true;
        Path dir=Files.createTempDirectory("ysmvr-lab-test");
        try {
            roundTrip(session,dir);
            session.start(100);
            session.capture(20_000_100);
            session.toggle(HEAD.ordinal());
            Clip rec=session.stop(80_000_100);
            require(rec.size()==5 && rec.frames().get(3).has(HEAD)&&!rec.frames().get(4).has(HEAD),"manual capture with late frame");
            session.start(0);
            require(session.capture(305_000_000_000L)&&session.stop(305_000_000_000L).size()==LIMIT,"capture limit");
            smokeUi(dir);
        } finally {
            try(var stream=Files.list(dir)) {
                for(var file:stream.toList()) Files.deleteIfExists(file);
            }
            Files.delete(dir);
        }
        System.out.println("MotionLabChecks: "+MotionLibrary.values().length+" motions, "+frames+" frames, editor and replay passed");
    }

    private static void roundTrip(MotionSession session,Path dir) throws IOException {
        var clip=session.exportClip();
        var path=Recording.save(dir,clip);
        require(Recording.list(dir).equals(List.of(path)),"recording list");
        Clip read=Recording.read(path);
        require(read.size()==clip.size() && read.leftHanded() && read.name().equals(clip.name()),"metadata");
        for(int i=0;i<clip.size();i++) {
            var a=clip.frames().get(i);var b=read.frames().get(i);
            require(a.mask()==b.mask(),"mask");
            for(Joint j:JOINTS) {
                require(a.point(j).pos().sub(b.point(j).pos()).length()<.00001,"position fidelity");
                require(a.point(j).rotation().sub(b.point(j).rotation()).length()<.00001,"rotation fidelity");
            }
        }
        String raw=Files.readString(path);
        int p=raw.indexOf('\n',raw.indexOf('\n',raw.indexOf('\n')+1)+1)+1;
        String header=raw.substring(0,p);
        String row=raw.substring(raw.indexOf('\n',p)+1).lines().findFirst().orElseThrow();
        for(String bad:Arrays.asList("not a clip",raw.replace("REC 1 ","REC 2 "),header+"0\n",
                header+"15001\n",header+"2\n"+row,header+"1\n"+row+"\n"+row,
                header+"1\n"+row.replaceFirst("^[0-9]+","1024"),header+"1\n"+row.replaceFirst(" [^ ]+"," NaN"),
                header+"1\n"+row.replaceFirst(" [^ ]+"," 1000"))) {
            Files.writeString(path,bad);
            try { Recording.read(path); throw new AssertionError("bad recording accepted"); }
            catch(IOException expected) { /* reject incomplete, corrupt or unsupported files */ }
        }
        Files.delete(path);
    }

    private static void smokeUi(Path dir) throws Exception {
        var closed=new AtomicBoolean();
        var ui=new MotionLab(dir,()->closed.set(true));
        var labels=new java.util.ArrayList<String>();
        LabCanvas canvas=new LabCanvas() {
            public void rect(double x,double y,double w,double h,int c) {
                require(Double.isFinite(x+y+w+h),"finite layout");
            }
            public void quad(double x,double y,double u,double v,double a,double b,int c) {
                require(Double.isFinite(x+y+u+v+a+b),"finite projection");
            }
            public void text(String text,double x,double cy,double size,double width,int color,boolean center) {
                labels.add(text);
                require(x>=0&&cy>=0&&cy<=MotionLab.HEIGHT&&x<=MotionLab.WIDTH,"label on screen");
            }
            public void clip(int x,int y,int w,int h) {}
            public void unclip() {}
        };
        ui.advance(1);
        for (int i=0;i<MotionLibrary.values().length;i++) {
            if(i>0&&i%14==0)ui.scroll(42,130,-1);
            ui.render(canvas,-1,-1);ui.down(52,82+19*(i%14),0);
            ui.advance((i+1)*345_000_000L);ui.render(canvas,-1,-1);
        }
        ui.down(512,80,0);ui.down(588,201,0);ui.move(611,201);ui.up();
        ui.render(canvas,0,0);ui.down(52,82,0);
        ui.render(canvas,0,0);ui.down(400,236,0);
        ui.render(canvas,0,0);
        ui.down(116,392,0);ui.down(26,367,0);ui.up();
        ui.key("s");
        for (int i=0;i<500&&Recording.list(dir).isEmpty();i++) {
            Thread.sleep(10);
            ui.advance(System.nanoTime());
        }
        var clip=Recording.read(Recording.list(dir).get(0));
        require(clip.name().equals(DRIFT.label())&&Math.abs(clip.frames().get(0).point(HEAD).pos().x()-.5)<1e-6,
                "pointer selection, timeline, offset and complete export");
        ui.down(588,201,0);ui.up();ui.escape();
        require(!closed.get(),"dirty exit guarded");
        ui.render(canvas,0,0);ui.down(233,235,0);
        require(closed.get(),"explicit discard");

        var editor=new MotionLab(dir,()->{throw new AssertionError("editor closed");});
        editor.choose(LOST);
        editor.key("home");
        for(int i=1;i<=200;i++)editor.advance(i*1000000L);
        editor.render(canvas,0,0);
        editor.down(650,434,0);
        labels.clear();editor.render(canvas,0,0);
        require(labels.contains("第 73 / 200 帧")&&labels.stream().anyMatch(t->t.contains("73–122 帧   右脚输入中断")),
                "navigate to whole outage "+labels);
        editor.key("end");editor.down(327,360,0);
        labels.clear();editor.render(canvas,0,0);
        require(labels.contains("第 73 / 200 帧"),"click middle of marked interval");
        editor.down(150,20,0);editor.render(canvas,0,0);editor.down(265,68,0);
        labels.clear();editor.render(canvas,0,0);
        require(labels.contains("实机时可进行 T 字校准"),"guide demo");
        editor.escape();
        editor.choose(DRIFT);
        editor.key("home");editor.key("k");editor.key("end");editor.key("k");
        for(int i=1;i<=200;i++)editor.advance(200000000L+i*1000000L);
        labels.clear();editor.render(canvas,0,0);
        require(labels.contains("2 / 48"),"two keyframes");
        editor.down(557,460,0);
        for(int i=0;i<500;i++) {
            Thread.sleep(10);
            editor.advance(System.nanoTime());
            labels.clear();editor.render(canvas,0,0);
            if(labels.stream().anyMatch(t->t.startsWith("已保存  ")))break;
        }
        require(labels.stream().anyMatch(t->t.startsWith("已保存  ")),"custom export");
        var paths=Recording.list(dir);
        require(paths.size()==2,"custom export preserves original");
        var custom=Recording.read(paths.get(0));
        if(custom.size()!=51)custom=Recording.read(paths.get(1));
        require(custom.size()==51,"one second custom motion");
        // V1 rounds each axis independently to five decimal places.
        var original=DRIFT.build().frames();
        for(int i=0;i<2;i++) {
            V delta=custom.frames().get(i*50).point(RIGHT_HAND).pos().sub(original.get(i*199).point(RIGHT_HAND).pos());
            for(int axis=0;axis<3;axis++)require(Math.abs(delta.at(axis))<=.00000501,"saved keys");
        }
        editor.down(650,434,0);labels.clear();editor.render(canvas,0,0);
        require(labels.stream().anyMatch(t->t.contains("右手超出臂长")),"drifting wrist caught");
    }
}
