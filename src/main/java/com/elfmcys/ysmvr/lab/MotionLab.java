package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.MotionSession.clamp;

/** The same editor is used by the desktop program and Minecraft. Coordinates are logical pixels. */
public final class MotionLab {
    public static final int WIDTH=706, HEIGHT=498;
    private static final int BG=0xff0b1321, PANEL=0xff152337, LINE=0xff2c4158, TEXT=0xffeef5ff,
            MUTED=0xffa1b6ce, TEAL=0xff59e3bf, ACTIVE=0xff1c4649, HOVER=0xff294259, RED=0xffff827f;
    private static final String[] AXES={"X","Y","Z","ysmvr.lab.pitch","ysmvr.lab.yaw","ysmvr.lab.roll"};
    private static final int[] AXIS_COLORS={0xffff938c,0xff7be5a2,0xff80bdff};
    private static final MotionLibrary[] PRESETS=MotionLibrary.values();
    private final MotionSession session=new MotionSession();
    private final BodyScene scene=new BodyScene();
    private final LabFiles files;
    private final Runnable close;
    private final List<Target> targets=new ArrayList<>();
    private record Target(int x,int y,int w,int h,Runnable trigger) {
        boolean inside(double u,double v) { return u>=x && u<x+w && v>=y && v<y+h; }
    }
    private double mx,my,x0,y0,angle0,pitch0;
    private V offset0;
    private int drag=-1;
    private long lastTime, now, messageUntil;
    private List<Path> recordings;
    private int page;
    private String message="";
    private Runnable pending;
    private boolean dirty;
    private boolean linked=true;
    private int shins;
    private final MotionReview review=new MotionReview();
    private final KeySequence keys=new KeySequence();
    private LabSolver.Body spec=LabSolver.Body.DEFAULT;
    private int display=2, motionPage, panel, eventIndex=-1;
    private GuideView guide;
    public void guide(GuideView view) {guide=view;drag=-1;targets.clear();}
    private boolean keyChanges;
    private void invalidate(){review.reset();eventIndex=-1;}
    private LinkedPose preview() {return LinkedPose.resolve(session.current(),linked,shins);}
    private long changes;
    private void modified() { dirty=true; changes++;invalidate(); }

    public static Path defaultFolder() {
        return Path.of(System.getProperty("user.home"),"YSMVR","recordings");
    }

    public MotionLab(Path folder,Runnable close) {
        this.close=close;
        this.files=new LabFiles(folder,this::notice);
        scene.reset(session.current());
    }

    public void languageChanged() {
        messageUntil=0;
        invalidate();
        if(guide!=null)guide.clearStatus();
    }

    public void avatar(YsmAvatar model) {
        scene.model=model;
        scene.showModel=model!=null;
        scene.markersOn=model==null;
    }

    public void load(Clip clip) {
        session.load(clip);
        invalidate();
        shins=0;
        scene.reset(preview().pose());
        recordings=null;
        dirty=false;
    }

    public void advance(long nanos) {
        now=nanos;
        files.update();
        if(drag<0 && !session.recording())review.advance(session,linked,shins,spec);
        if (lastTime!=0 && pending==null && recordings==null) session.advance(Math.max(0,nanos-lastTime)/1e9);
        lastTime=nanos;
        if (session.capture(nanos)) finishRecording();
    }

    private void notice(String text) {
        message=text;
        messageUntil=now+6_000_000_000L;
    }

    public void escape() {
        if(guide!=null){guide=null;return;}
        if (pending!=null) { pending=null; targets.clear(); return; }
        if (files.busy()) { notice(tr("ysmvr.lab.file_busy_please_wait")); return; }
        if (recordings!=null) { recordings=null; targets.clear(); return; }
        if (session.recording()) { finishRecording(); return; }
        replace(close);
    }

    private void replace(Runnable next) {
        if (files.busy()) { notice(tr("ysmvr.lab.file_busy_please_wait")); return; }
        if ((dirty || (next==close && keyChanges)) && !session.recording()) {
            pending=next;
            drag=-1;
            targets.clear();
        } else next.run();
    }

    private void finishRecording() {
        Clip clip=session.stop(now);
        load(clip);
        session.seek(0);
        modified();
        save(clip);
    }
    private void record() {
        if (files.busy()) return;
        if (session.recording()) finishRecording();
        else { session.start(now); notice(tr("ysmvr.lab.recording_simulated_input_drag_points_or_switch")); }
    }
    private void library() {
        if (session.recording() || files.busy()) return;
        files.list(list -> {
            recordings=list;
            page=0;
            messageUntil=0;
        });
    }

    private void export() {
        if (!session.recording() && !files.busy()) save(session.exportClip());
    }
    private void save(Clip clip) {
        long revision=changes;
        files.save(clip,()->{ if (changes==revision) dirty=false; });
    }

    public void key(String key) {
        if (key.equals("escape")) { escape(); return; }
        if (recordings!=null || pending!=null || guide!=null) return;
        switch(key) {
            case "space" -> session.playPause();
            case "left" -> session.seek(session.index-1);
            case "right" -> session.seek(session.index+1);
            case "home" -> session.seek(0);
            case "end" -> session.seek(session.clip.size()-1);
            case "r" -> scene.reset(preview().pose());
            case "s" -> export();
            case "o" -> library();
            case "k" -> addKey();
        }
    }

    public void down(double x,double y,int button) {
        drag=-1;
        if(guide!=null){if(button==0)guide.click(x,y);return;}
        if (button==0) {
            for (var t:targets) if (t.inside(x,y)) { t.trigger.run(); return; }
        }
        if (recordings!=null || pending!=null) return;
        x0=x; y0=y;
        if (button==0 && x>=25 && x<=681 && y>=356 && y<379) drag=6;
        else if (button==0 && x>=540 && x<=635 && y>=192 && y<300 && session.current().has(JOINTS[session.selected])) {
            drag=(int)((y-192)/18);
            session.playing=false;
        } else if (x>=BodyScene.X && x<BodyScene.X+BodyScene.W && y>=BodyScene.Y && y<BodyScene.Y+BodyScene.H) {
            int picked=button==0 ? scene.hit(x,y) : -1;
            if (picked>=0) {
                session.selected=picked;
                session.playing=false;
                offset0=session.offset();
                drag=7;
            } else {
                angle0=scene.yaw;
                pitch0=scene.pitch;
                drag=8;
            }
        }
        if (drag>=0 && drag<=6) move(x,y);
    }

    public void move(double x,double y) {
        if (drag<0) return;
        if (drag<6) {
            double fraction=clamp((x-588)/46,-1,1);
            session.edit(drag,drag<3?Math.rint(fraction*100)/100:Math.rint(fraction*180));
            modified();
        } else if (drag==6) {
            session.seek((int)Math.round((session.clip.size()-1)*clamp((x-26)/654,0,1)));
        } else if (drag==7) {
            V v=offset0.add(scene.drag(x-x0,y-y0));
            for(int i=0;i<3;i++) session.edit(i,v.at(i));
            modified();
        } else {
            scene.yaw=angle0-(x-x0)*.72;
            scene.pitch=clamp(pitch0+(y-y0)*.58,-80,89);
        }
    }
    public void up() { drag=-1; }
    public void scroll(double x,double y,double delta) {
        if(guide!=null)return;
        if (pending!=null) return;
        if (recordings!=null) { changePage(delta>0?-1:1); return; }
        if(x>=12&&x<=151&&y>=44&&y<349) {
            motionPage=Math.floorMod(motionPage+(delta>0?-1:1),(PRESETS.length+13)/14);return;
        }
        if (x>=540 && x<=684 && y>=192 && y<300) {
            if(!session.current().has(JOINTS[session.selected]))return;
            int axis=(int)((y-192)/18);
            session.playing=false;
            V values=axis<3?session.offset():session.turns();
            session.edit(axis,values.at(axis%3)+Math.signum(delta)*(axis<3?.005:1));
            modified();
        } else if (x>=159 && x<485 && y>=80 && y<329) scene.zoom=clamp(scene.zoom*Math.pow(1.1,delta),.55,2.2);
    }
    private void changePage(int d) { page=Math.max(0,Math.min(Math.max(0,recordings.size()-1)/8,page+d)); }

    private boolean target(int x,int y,int w,int h,Runnable task) {
        var t=new Target(x,y,w,h,task);
        if (task!=null) targets.add(t);
        return task!=null && t.inside(mx,my);
    }
    private void button(LabCanvas g,int x,int y,int w,int h,String name,boolean on,Runnable action) {
        boolean hover=target(x,y,w,h,action);
        int fill=action==null?0xff1b293b:on?(hover?0xff98ffe2:TEAL):hover?HOVER:0xff233750;
        g.box(x,y,w,h,fill);
        g.center(name,x+w*.5,y+h*.5,9.7,w-6,action==null?0xff61758d:on?BG:TEXT);
    }
    void choose(MotionLibrary preset) {
        shins=0;
        motionPage=preset.ordinal()/14;
        invalidate();
        session.preset(preset);
        scene.reset(session.current());
        dirty=false;
        messageUntil=0;
    }

    public void render(LabCanvas g,double mouseX,double mouseY) {
        mx=mouseX; my=mouseY;
        targets.clear();
        Frame f=session.current();
        if(guide!=null) {
            if(guide.demoMode())guide.demo(f,session.enabledMask(),now);
            guide.draw(g,mouseX,mouseY);
            return;
        }
        LinkedPose resolved=LinkedPose.resolve(f,linked,shins);
        g.rect(0,0,WIDTH,HEIGHT,BG);
        g.rect(0,0,WIDTH,2,TEAL);
        g.box(13,13,25,19,ACTIVE);
        g.line(19,24,23,19,2,TEAL);
        g.line(23,19,28,26,2,TEAL);
        g.line(28,26,33,20,2,TEAL);
        g.left("YSMVR",46,22,14,62,TEXT);
        button(g,112,10,96,24,tr("ysmvr.lab.guide_demo"),false,session.recording()?null:()->guide(new GuideView(null,()->guide(null))));
        button(g,218,10,60,24,scene.showModel?tr("ysmvr.lab.ysm_model"):tr("ysmvr.lab.blocks"),scene.showModel,()->{
            if(scene.model==null){notice(tr("ysmvr.lab.no_model_check_openysm_or_model_source"));return;}
            scene.showModel=!scene.showModel;
            scene.markersOn=!scene.showModel;
        });
        button(g,283,10,56,24,scene.markersOn?tr("ysmvr.lab.dots_on"):tr("ysmvr.lab.dots_off"),scene.markersOn,()->scene.markersOn=!scene.markersOn);
        String rec=session.recording()?tr("ysmvr.lab.stop_save")+time(session.count()):tr("ysmvr.lab.record");
        button(g,345,10,103,24,session.recording()?rec:tr("ysmvr.lab.record_input"),session.recording(),files.busy()?null:this::record);
        g.dot(355,22,2.4,session.recording()?0xff742325:RED);
        button(g,454,10,82,24,tr("ysmvr.lab.export_clip"),false,files.busy()||session.recording()?null:this::export);
        button(g,542,10,82,24,tr("ysmvr.lab.replays"),false,files.busy()||session.recording()?null:this::library);
        button(g,630,10,64,24,tr("ysmvr.main.close"),false,this::escape);
        g.box(12,44,139,305,PANEL);
        g.left(tr("ysmvr.lab.moves"),21,60,11.4,42,TEXT);
        int pages=(PRESETS.length+13)/14;
        button(g,67,51,20,18,"‹",false,()->motionPage=Math.floorMod(motionPage-1,pages));
        g.center((motionPage+1)+" / "+pages,106,60,9,31,MUTED);
        button(g,125,51,20,18,"›",false,()->motionPage=(motionPage+1)%pages);
        for(int i=motionPage*14;i<Math.min(PRESETS.length,(motionPage+1)*14);i++) {
            var preset=PRESETS[i];
            int y=76+(i%14)*19;
            boolean hover=target(17,y,129,18,()->replace(()->choose(preset)));
            boolean active=session.preset==preset;
            if(active || hover) g.box(17,y,129,18,active?ACTIVE:HOVER);
            if(active) g.rect(17,y+2,2,14,TEAL);
            g.left(i<9?"0"+(i+1):(""+(i+1)),25,y+9,8.6,16,active?TEAL:0xff7994af);
            g.left(preset.label(),46,y+9,10,76,active?TEAL:TEXT);
            g.left(preset.seconds+"s",126,y+9,8.2,17,MUTED);
        }
        g.box(159,44,326,305,PANEL);
        g.left(session.preset==null?session.clip.name():session.preset.label(),169,62,11,115,TEXT);
        for(int i=0;i<4;i++){
            int n=i;
            button(g,291+47*i,52,43,19,new String[]{tr("ysmvr.lab.front"),tr("ysmvr.lab.side"),tr("ysmvr.lab.top"),tr("ysmvr.lab.reset")}[i],false,()->{
                if(n==3) scene.reset(preview().pose());
                else {scene.yaw=n==1?90:0;scene.pitch=n==2?89:0;}
            });
        }
        scene.draw(g,resolved,session.selected,display==0?null:LabSolver.solve(resolved,spec),display==2);
        g.dot(171,339,2.7,BodyScene.GOLD);g.left(tr("ysmvr.lab.head_vr"),179,339,8.5,33,MUTED);
        g.dot(215,339,2.7,TEAL);g.left(tr("ysmvr.lab.body"),223,339,8.5,32,MUTED);
        g.dot(262,339,2.7,LinkedPose.COLOR);g.left(tr("ysmvr.lab.est")+Integer.bitCount(resolved.estimated()),270,339,8.5,45,LinkedPose.COLOR);
        g.dot(321,339,2.7,RED);g.left(tr("ysmvr.lab.lost"),329,339,8.5,35,MUTED);
        g.left(tr("ysmvr.lab.input")+Integer.bitCount(f.mask())+" / 10",402,339,9,78,TEAL);
        inspector(g,f,resolved);
        transport(g);
        tools(g);
        if (recordings!=null || pending!=null) {
            targets.clear();
            g.rect(0,0,WIDTH,HEIGHT,0xee0b1321);
            if (pending!=null) {
                g.box(177,160,352,117,PANEL);
                g.center(pending==close&&keyChanges?tr("ysmvr.lab.discard_unexported_keys_and_edits"):tr("ysmvr.lab.discard_unexported_changes"),353,192,12,312,TEXT);
                button(g,217,222,126,27,pending==close?tr("ysmvr.lab.discard_close"):tr("ysmvr.lab.discard_switch"),false,()->{
                    var next=pending;
                    pending=null;
                    targets.clear();
                    next.run();
                });
                button(g,363,222,126,27,tr("ysmvr.lab.keep_editing"),true,()->{ pending=null; recordings=null; targets.clear(); });
            } else libraryDialog(g);
        }
    }
    private void inspector(LabCanvas g,Frame f,LinkedPose resolved) {
        g.box(493,44,201,305,PANEL);
        g.left(tr("ysmvr.lab.trackers"),503,60,11.3,50,TEXT);
        button(g,551,51,64,18,session.pointCount()+tr("ysmvr.lab.points"),false,()->{session.cycleProfile();shins=0;modified();});
        button(g,621,51,64,18,session.leftHanded?tr("ysmvr.lab.left_lead"):tr("ysmvr.lab.right_lead"),false,session.recording()?null:()->{
            session.leftHanded=!session.leftHanded;modified();
        });
        for (int i=0;i<JOINTS.length;i++) {
            int id=i, x=501+(i/5)*94, y=76+(i%5)*18;
            boolean selected=i==session.selected;
            boolean hover=target(x,y,69,17,()->session.selected=id);
            if (selected || hover) g.box(x,y,69,17,selected?ACTIVE:HOVER);
            boolean valid=f.has(JOINTS[i]);
            g.dot(x+8,y+8,2.5,resolved.inferred(JOINTS[i])?LinkedPose.COLOR:!valid?RED:i<3?BodyScene.GOLD:TEAL);
            g.left(JOINTS[i].label(),x+16,y+8.5,9.4,51,selected?TEAL:TEXT);
            if (i==(session.leftHanded?1:2)) g.left(tr("ysmvr.lab.m"),x+51,y+8.5,8.2,14,BodyScene.GOLD);
            boolean toggle=target(x+69,y,22,17,()->{session.toggle(id);modified();});
            g.box(x+69,y,22,16,toggle?HOVER:0xff1e3047);
            g.center(session.enabled(i)?tr("ysmvr.main.on"):tr("ysmvr.main.off"),x+80,y+8,8.4,18,session.enabled(i)?MUTED:RED);
        }
        g.rect(502,169,182,1,LINE);
        Joint part=JOINTS[session.selected];
        boolean inferred=resolved.inferred(part);
        g.left(part.label()+(inferred?tr("ysmvr.lab.est_226"):f.has(part)?tr("ysmvr.lab.offset"):tr("ysmvr.lab.lost_228")),503,181,10.1,72,inferred?LinkedPose.COLOR:TEAL);
        if(part==Joint.LEFT_FOOT||part==Joint.RIGHT_FOOT) {
            Joint knee=part==Joint.LEFT_FOOT?Joint.LEFT_KNEE:Joint.RIGHT_KNEE;
            boolean shin=(shins&part.bit())!=0;
            button(g,574,173,60,16,shin?tr("ysmvr.lab.shin"):tr("ysmvr.lab.sole"),shin,linked&&f.has(part)&&!f.has(knee)?()->{
                shins^=part.bit();
                invalidate();
                notice(shin?tr("ysmvr.lab.estimate_knee_from_sole"):tr("ysmvr.lab.preview_only_this_point_is_the_ankle"));
            }:null);
        }
        g.left(tr("ysmvr.lab.value"),644,181,8.4,43,MUTED);
        for(int i=0;i<6;i++) {
            int y=201+i*18;
            double offset=(i<3?session.offset():session.turns()).at(i%3);
            Point shown=inferred?resolved.pose().point(part):f.point(part);
            double val=(i<3?shown.pos():shown.rotation()).at(i%3);
            g.left((i<3?AXES[i]:tr(AXES[i])),505,y,9,32,AXIS_COLORS[i%3]);
            if(!f.has(part)) {
                g.left(inferred?tr("ysmvr.lab.preview"):tr("ysmvr.lab.no_data"),543,y,8.5,84,MUTED);
                g.left(inferred?String.format(Locale.ROOT,i<3?"%.3f m":"%.1f°",val):"—",641,y,8.6,47,LinkedPose.COLOR);
                continue;
            }
            g.rect(542,y-1,92,2,0xff3e536c);
            g.rect(587.5,y-3,1,6,MUTED);
            double x=588+offset*46/(i<3?1:180);
            g.rect(Math.min(x,588),y-1,Math.abs(x-588),2,TEAL);
            g.dot(x,y,3.05,drag==i?TEXT:TEAL);
            g.left(String.format(Locale.ROOT,i<3?"%.3f m":"%.1f°",val),641,y,8.6,47,TEXT);
        }
        button(g,502,304,92,18,tr("ysmvr.lab.fault")+tr(MotionSession.FAULTS[session.faultIndex()]),session.faultIndex()!=0,()->{session.fault();modified();});
        button(g,599,304,86,18,tr("ysmvr.lab.reset_point"),false,()->{session.resetPoint();shins&=~part.bit();modified();});
        button(g,502,326,92,17,linked?tr("ysmvr.lab.links_on"):tr("ysmvr.lab.links_off"),linked,()->{
            linked=!linked;
            invalidate();
            notice(linked?tr("ysmvr.lab.purple_joints_are_estimated_raw_data_is"):tr("ysmvr.lab.links_off_using_valid_input_only"));
        });
        button(g,599,326,86,17,tr("ysmvr.lab.reset_all"),false,()->{session.resetEdits();shins=0;modified();});
    }

    private void transport(LabCanvas g) {
        g.box(12,355,682,60,PANEL);
        int n=session.clip.size();
        double progress=session.index/(double)Math.max(1,n-1);
        g.rect(26,366,654,3,0xff344a63);
        g.rect(26,366,654*progress,3,TEAL);
        for(int i=0;i<review.findings.size();i++) {
            var event=review.findings.get(i);
            double scale=654.0/Math.max(1,n-1);
            int x=(int)(26+scale*event.start()),w=Math.max(2,(int)(1+(event.end()-event.start())*scale));
            int id=i;
            boolean hover=target(x-1,356,w+2,9,()->jump(id));
            g.rect(x,359,w,hover?6:4,i==eventIndex||hover?BodyScene.GOLD:RED);
        }
        g.dot(26+654*progress,367,4.2,TEAL);
        button(g,24,380,59,24,tr("ysmvr.lab.prev_frame"),false,()->session.seek(session.index-1));
        button(g,89,380,65,24,session.playing?tr("ysmvr.main.pause"):tr("ysmvr.lab.play"),true,session::playPause);
        button(g,160,380,59,24,tr("ysmvr.lab.next_frame"),false,()->session.seek(session.index+1));
        button(g,229,380,51,24,new String[]{"0.25×","0.5×","1×","1.5×","2×"}[session.speed],false,
                ()->session.speed=(session.speed+1)%MotionSession.SPEEDS.length);
        button(g,286,380,59,24,session.loop?tr("ysmvr.lab.loop_on"):tr("ysmvr.lab.loop_off"),false,()->session.loop=!session.loop);
        g.left(tr("ysmvr.lab.frame")+(session.index+1)+" / "+n+tr("ysmvr.lab.frame_suffix"),376,392,10,156,MUTED);
        g.center(time(session.index)+"  /  "+time(n),607,392,11,140,TEXT);
        String hint=now<messageUntil?message:tr("ysmvr.lab.dots_show_trackers_drag_to_orbit_scroll");
        g.left(hint,17,487,9,570,now<messageUntil?TEAL:MUTED);
        g.left(tr("ysmvr.lab.50_hz_offline"),600,487,8.8,95,MUTED);
    }

    private void jump(int index) {
        if(review.findings.isEmpty())return;
        eventIndex=Math.floorMod(index,review.findings.size());
        session.seek(review.findings.get(eventIndex).start());
        panel=0;
    }
    private void addKey() {
        if(session.recording()||files.busy())return;
        session.playing=false;
        if(!keys.add(session.current())){notice(tr("ysmvr.lab.key_limit_reached_48_per_clip"));return;}
        panel=2;keyChanges=true;
        notice(tr("ysmvr.lab.saved_pose")+keys.keys.size()+tr("ysmvr.lab.switch_moves_or_scrub_the_timeline_to"));
    }
    private void tools(LabCanvas g) {
        g.box(12,419,682,57,PANEL);
        for(int i=0;i<3;i++){
            int id=i;
            button(g,19+i*52,424,48,20,new String[]{tr("ysmvr.lab.input_255"),tr("ysmvr.lab.solve"),tr("ysmvr.lab.compare")}[i],display==i,()->{
                display=id;
                if(id==2 && scene.model!=null)scene.showModel=true;
            });
            button(g,199+i*72,424,68,20,new String[]{tr("ysmvr.lab.issues"),tr("ysmvr.lab.body_lab"),tr("ysmvr.lab.keyframes")}[i],panel==i,()->panel=id);
        }
        int n=review.findings.size();
        g.left(tr("ysmvr.lab.scan")+review.progress()+"%   ·   "+n+(n==2000?"+":"")+tr("ysmvr.lab.events"),425,434,9.6,122,n>0?RED:MUTED);
        button(g,551,424,64,20,tr("ysmvr.lab.previous"),false,n==0?null:()->jump(eventIndex<0?n-1:eventIndex-1));
        button(g,620,424,66,20,tr("ysmvr.lab.next"),false,n==0?null:()->jump(eventIndex+1));
        if(panel==0) {
            var event=review.nearest(session.index);
            if(eventIndex>=0&&eventIndex<n) {
                var e=review.findings.get(eventIndex);
                if(e.start()<=session.index&&e.end()>=session.index)event=e;
            }
            String line=event!=null?tr("ysmvr.lab.frame")+(event.start()+1)+"–"+(event.end()+1)+tr("ysmvr.lab.range_suffix")+event.message():
                    review.progress()<100?tr("ysmvr.lab.scanning_motion"):n==0?tr("ysmvr.lab.no_issue_found_here"):tr("ysmvr.lab.click_a_red_timeline_mark_to_jump");
            g.left(line,23,460,10.3,360,event==null?TEXT:RED);
            g.left(tr("ysmvr.lab.level_floor_no_collisions_or_hardware_calibration"),402,460,9,280,MUTED);
        } else if(panel==1) {
            String[] names={tr("ysmvr.lab.height"),tr("ysmvr.lab.span"),tr("ysmvr.lab.leg"),tr("ysmvr.lab.width")};
            double[] sizes={spec.height(),spec.span(),spec.leg(),spec.shoulders()};
            for(int i=0;i<4;i++) {
                int x=19+i*102,id=i;
                button(g,x,451,17,19,"−",false,()->{spec=spec.adjust(id,-1);invalidate();});
                g.center(names[i]+" "+Math.round(sizes[i]*100),x+49,460,9,59,TEXT);
                button(g,x+81,451,17,19,"+",false,()->{spec=spec.adjust(id,1);invalidate();});
            }
            for(int i=0;i<3;i++) {
                int id=i;
                button(g,433+i*63,451,58,19,new String[]{tr("ysmvr.lab.shrug"),tr("ysmvr.lab.spine"),tr("ysmvr.lab.balance")}[i],
                    new boolean[]{spec.shrug(),spec.spine(),spec.balance()}[i],()->{spec=spec.toggle(id);invalidate();});
            }
            button(g,624,451,62,19,tr("ysmvr.lab.restore"),false,()->{spec=LabSolver.Body.DEFAULT;invalidate();});
        } else {
            boolean ok=!session.recording()&&!files.busy();
            int count=keys.keys.size();
            button(g,19,451,81,19,tr("ysmvr.lab.add_pose_k"),false,ok?this::addKey:null);
            g.center(count+" / 48",134,460,10,58,TEXT);
            button(g,171,451,54,19,tr("ysmvr.lab.undo"),false,ok&&count>0?()->{keys.undo();keyChanges=keys.keys.size()>0;}:null);
            button(g,239,451,21,19,"−",false,ok&&keys.interval>5?()->{keys.interval-=5;keyChanges|=count>1;}:null);
            g.center(String.format(Locale.ROOT,tr("ysmvr.lab.step_1f_s"),keys.interval/50.0),313,460,9.6,95,TEXT);
            button(g,367,451,21,19,"+",false,ok&&keys.interval<250?()->{keys.interval+=5;keyChanges|=count>1;}:null);
            button(g,405,451,96,19,tr("ysmvr.lab.preview_keys"),false,ok&&count>=2?()->replace(()->{
                var clip=keys.build(session.leftHanded);load(clip);
            }):null);
            button(g,510,451,91,19,tr("ysmvr.lab.export_keys"),false,ok&&count>=2?()->{
                var clip=keys.build(session.leftHanded);files.save(clip,()->keyChanges=false);
            }:null);
            button(g,611,451,75,19,tr("ysmvr.lab.clear"),false,ok&&count>0?()->{
                if(keyChanges){notice(tr("ysmvr.lab.export_the_clip_first_or_undo_one"));return;}
                keys.keys.clear();
            }:null);
        }
    }

    private static String time(int index) {
        return String.format(Locale.ROOT,"%02d:%02d.%02d", index/FPS/60,index/FPS%60,(index%FPS)*100/FPS);
    }

    private void libraryDialog(LabCanvas g) {
        g.box(116,42,474,354,PANEL);
        g.left(tr("ysmvr.lab.replays"),134,65,13,180,TEXT);
        g.left(files.folder.toString(),134,87,9,440,MUTED);
        button(g,512,54,61,22,tr("ysmvr.lab.back"),false,this::escape);
        if (recordings.isEmpty()) g.center(tr("ysmvr.lab.no_replays_yet_use_export_clip_to"),353,210,11,430,MUTED);
        for(int i=0;i<8 && i+page*8<recordings.size();i++) {
            var path=recordings.get(i+page*8);
            int y=104+29*i;
            boolean hover=target(132,y,441,26,()->replace(()->files.load(path,clip->{
                load(clip);
                notice(tr("ysmvr.lab.loaded")+path.getFileName());
            })));
            g.box(132,y,441,26,hover?HOVER:0xff203147);
            g.left(path.getFileName().toString(),144,y+13,10.6,350,TEXT);
            g.left(tr("ysmvr.lab.load"),528,y+13,10.2,40,TEAL);
        }
        button(g,133,342,80,22,tr("ysmvr.lab.prev_page"),false,page==0?null:()->changePage(-1));
        button(g,492,342,80,22,tr("ysmvr.lab.next_page"),false,(page+1)*8>=recordings.size()?null:()->changePage(1));
        g.center((page+1)+" / "+Math.max(1,(recordings.size()+7)/8),353,353,10,145,TEXT);
        g.center(now<messageUntil?message:tr("ysmvr.lab.latest_200_replays_newest_first"),353,381,9,436,MUTED);
    }
}
