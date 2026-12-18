package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.util.*;
import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

/** Shared monitor and six steps. All writes require the game-only action callbacks. */
public final class GuideView {
    public interface Actions {
        boolean calibrate();
        boolean apply(double scale);
    }
    private static final String[] STEPS={"ysmvr.guide.devices","ysmvr.guide.bindings","ysmvr.motion.t_pose","ysmvr.guide.stance","ysmvr.guide.model_fit","ysmvr.guide.verify_save"};
    private static final int TEXT=0xffeff6ff, DIM=0xffa5bdd5, BG=0xff0b1321, PANEL=0xff152337, ON=0xff59e3bf,
            OFF=0xff697e95, RED=0xffff8380, GOLD=0xffffc364;
    private final Actions actions;
    private final Runnable close;
    private record Hit(int x,int y,int w,int h,Runnable event) {}
    private final List<Hit> hits=new ArrayList<>();
    private int step,expected,warnings,selected=0,required=7,countdown;
    private long steadySince;
    private V footL,footR;
    private double stable;
    private boolean busy,calibrated,waiting,confirm,saved,edited;
    private final long[] yellow=new long[10];
    private String model=tr("ysmvr.guide.disconnected"),status="";
    private String[] bindings=new String[10];
    private Frame frame;
    private double scale=1.0,prevLeft,prevRight,mx,my;
    private long last;
    public GuideView(Actions actions,Runnable close) {this.actions=actions;this.close=close;}
    void clearStatus(){status="";}
    public boolean demoMode(){return actions==null;}
    public void calibrationState(int mask,int seconds){required=mask;countdown=seconds;}
    public void sample(Frame next,int configured,String key,String[] names,double currentScale,boolean pending,
                       boolean success,long now) {
        if(frame!=null&&now-last<40_000_000)return;
        model=key;
        bindings=names;
        if(!edited)scale=currentScale;
        if(waiting&&!pending) {
            calibrated=success;waiting=false;
            status=success?tr("ysmvr.guide.calibration_saved_check_your_stance"):tr("ysmvr.guide.capture_failed_check_devices_and_bindings_then");
        }
        busy=pending;
        if(demoMode())expected=configured;else expected|=configured;
        if((next.mask()&required)!=required&&confirm){confirm=false;status=tr("ysmvr.guide.restore_tracking_and_confirm_again");}
        warnings=0;
        for(Joint j:JOINTS) {
            if(frame!=null&&now-last<150_000_000&&next.has(j)&&frame.has(j)
                    &&next.point(j).pos().sub(frame.point(j).pos()).length()>.32)yellow[j.ordinal()]=now+600_000_000;
            if(yellow[j.ordinal()]>now)warnings|=j.bit();
        }
        if(step==3&&next.has(LEFT_FOOT)&&next.has(RIGHT_FOOT)) {
            V l=next.point(LEFT_FOOT).pos(),r=next.point(RIGHT_FOOT).pos();
            prevLeft=l.y();prevRight=r.y();
            if(steadySince==0 || now-last>=180_000_000 || Math.abs(l.y()-r.y())>.075 ||
                    l.sub(footL).length()>.025 || r.sub(footR).length()>.025) {
                steadySince=now;footL=l;footR=r;
            }
            stable=Math.min(1,(now-steadySince)/1e9);
        } else {stable=0;steadySince=0;}
        frame=next;last=now;
    }
    void demo(Frame input,int enabled,long now) {
        String[] names={"Head","LeftHand","RightHand","AllBody","LeftFoot","RightFoot","LeftLeg","RightLeg","LeftArm","RightArm"};
        sample(input,enabled,tr("ysmvr.guide.default_simulation"),names,1,false,false,now);
    }
    public void click(double x,double y) {
        for(Hit h:hits)if(x>=h.x&&y>=h.y&&x<h.x+h.w&&y<h.y+h.h){h.event.run();return;}
    }
    private void button(LabCanvas g,int x,int y,int w,int h,String title,boolean active,Runnable task) {
        boolean hover=mx>=x&&my>=y&&mx<x+w&&my<y+h;
        g.box(x,y,w,h,task==null?0xff1e2c3d:active?ON:hover?0xff34536f:0xff243954);
        g.center(title,x+w*.5,y+h*.5,12,w-8,task==null?OFF:active?BG:TEXT);
        if(task!=null)hits.add(new Hit(x,y,w,h,task));
    }
    private void page(int index) {step=index;confirm=false;status="";steadySince=0;stable=0;}
    private void calibrate() {
        if(!confirm){confirm=true;status=tr("ysmvr.guide.confirm_to_update_binding_offsets_and_calibration");return;}
        confirm=false;
        if(actions.calibrate()){waiting=busy=true;calibrated=false;status=tr("ysmvr.guide.hold_the_t_pose_go_back_to");}
        else status=tr("ysmvr.guide.devices_or_model_changed_reopen_the_guide");
    }
    private void save(){
        if(actions.apply(scale)) {saved=true;status=tr("ysmvr.guide.current_model_saved");edited=false;}
        else status=tr("ysmvr.guide.not_saved_check_model_and_devices");
    }
    private static String metres(double value){return String.format(Locale.ROOT,"%.3f m",value);}
    public void draw(LabCanvas g,double x,double y) {
        hits.clear();mx=x;my=y;
        if(frame==null)return;
        boolean live=actions!=null;
        g.rect(0,0,706,498,BG);
        g.rect(0,0,706,2,ON);
        g.left(tr("ysmvr.guide.ysmvr_calibration"),21,26,17,290,TEXT);
        g.left(live?tr("ysmvr.guide.live_input"):tr("ysmvr.guide.demo_game_unchanged"),353,26,12,218,live?ON:GOLD);
        button(g,593,12,93,28,waiting?tr("ysmvr.guide.abort_back"):tr("ysmvr.lab.back"),false,close);
        for(int i=0;i<6;i++){
            int n=i;
            button(g,20+i*112,54,106,32,(i+1)+"  "+tr(STEPS[i]),i==step,busy?null:()->page(n));
        }
        g.box(20,99,288,323,PANEL);
        g.box(319,99,367,323,PANEL);
        g.left(tr("ysmvr.guide.tracking"),36,122,14,124,TEXT);
        g.left(tr("ysmvr.guide.active")+Integer.bitCount(frame.mask())+" / 10",205,122,12,89,ON);
        int[] px={164,284,44,164,199,129,192,136,241,87};
        int[] py={158,226,226,279,366,366,323,323,212,212};
        g.line(164,176,164,279,37,0xff34536d);
        g.box(140,140,48,43,0xff45627c);
        g.line(122,204,206,204,19,0xff3e5c77);
        g.line(144,278,184,278,20,0xff3e5c77);
        for(int s:new int[]{-1,1}) {
            g.line(164+42*s,204,164+77*s,212,14,0xff45647e);
            g.line(164+77*s,212,164+120*s,226,12,0xff45647e);
            g.line(164+19*s,278,164+28*s,323,19,0xff46647b);
            g.line(164+28*s,323,164+35*s,366,16,0xff38546e);
        }
        var link=LinkedPose.resolve(frame,true,0);
        for(int i=0;i<10;i++) {
            var j=JOINTS[i];int n=i;
            int color=frame.has(j)?((warnings&j.bit())!=0?GOLD:ON):((expected&j.bit())!=0?RED:link.inferred(j)?LinkedPose.COLOR:OFF);
            if(i==selected)g.dot(px[i],py[i],11,TEXT);
            g.dot(px[i],py[i],8,BG);g.dot(px[i],py[i],5.5,color);
            hits.add(new Hit(px[i]-15,py[i]-15,30,30,()->selected=n));
        }
        int[] colors={ON,GOLD,LinkedPose.COLOR,RED,OFF};
        String[] legend={tr("ysmvr.guide.live"),tr("ysmvr.guide.jump"),tr("ysmvr.guide.est"),tr("ysmvr.lab.lost"),tr("ysmvr.guide.idle")};
        for(int i=0;i<5;i++){g.dot(36+i*54,401,3.8,colors[i]);g.left(legend[i],44+i*54,401,10,39,DIM);}
        g.left(tr(STEPS[step]),339,127,17,139,TEXT);
        g.left(model,477,127,11,188,DIM);
        String[] lines=switch(step){
            case 0 -> new String[]{tr("ysmvr.guide.check_the_hmd_controllers_and_body_trackers"),tr("ysmvr.guide.move_gently_and_watch_the_points_and"),tr("ysmvr.guide.only_three_active_points_check_vivecraft")};
            case 1 -> new String[]{tr("ysmvr.guide.select_a_point_on_the_figure_to"),tr("ysmvr.guide.raise_your_left_hand_check_its_coordinates"),tr("ysmvr.guide.edit_bindings_in_menus_under_bone_bindings")};
            case 2 -> new String[]{tr("ysmvr.guide.stand_still_arms_out_to_the_sides"),tr("ysmvr.guide.get_ready_in_3_s_success_saves"),required==63?tr("ysmvr.guide.mode_5_also_fits_reach_and_available"):tr("ysmvr.guide.keep_the_hmd_and_both_controllers_connected")};
            case 3 -> new String[]{tr("ysmvr.guide.stand_naturally_feet_still_for_about_a"),tr("ysmvr.guide.check_stability_and_the_height_difference"),tr("ysmvr.guide.foot_height_depends_on_tracker_placement")};
            case 4 -> new String[]{tr("ysmvr.guide.resize_the_model_without_changing_proportions"),tr("ysmvr.guide.scale_applies_after_saving_on_the_last"),tr("ysmvr.guide.hands_need_not_exactly_match_the_controllers")};
            default -> new String[]{tr("ysmvr.guide.turn_your_head_lift_each_foot_and"),tr("ysmvr.guide.watch_the_signals_before_saving_the_scale"),tr("ysmvr.guide.a_completed_t_pose_is_saved_separately")};
        };
        for(int i=0;i<3;i++)g.left(lines[i],339,164+23*i,12,328,DIM);
        g.rect(337,231,330,1,0xff30445b);
        Joint j=JOINTS[selected];
        String binding=bindings[selected];
        g.left(j.label()+"   /   "+(binding==null||binding.isBlank()?tr("ysmvr.guide.no_binding"):binding),339,254,13,327,TEXT);
        V v=frame.point(j).pos();
        String value=frame.has(j)?String.format(Locale.ROOT,"X %.3f    Y %.3f    Z %.3f  m",v.x(),v.y(),v.z()):tr("ysmvr.guide.no_input_for_this_part_in_this");
        g.left(value,339,279,12,327,DIM);
        boolean ready=(frame.mask()&7)==7;
        if(step==2) {
            boolean canStart=(frame.mask()&required)==required;
            String title=!live?tr("ysmvr.guide.calibrate_with_vr_in_game"):busy?(countdown>0?tr("ysmvr.guide.hold_t_pose")+countdown+tr("ysmvr.guide.s"):tr("ysmvr.guide.capturing_calibration")):
                    !canStart?(ready?tr("ysmvr.guide.waiting_for_waist_and_feet"):tr("ysmvr.guide.waiting_for_hmd_and_hands")):confirm?tr("ysmvr.guide.confirm_and_count_down"):tr("ysmvr.guide.prepare_calibration");
            button(g,339,305,224,34,title,true,live&&canStart&&!busy?this::calibrate:null);
            if(confirm)button(g,574,305,90,34,tr("ysmvr.guide.cancel"),false,()->page(2));
        } else if(step==3) {
            g.left((frame.mask()&48)==48?tr("ysmvr.guide.left_foot")+metres(prevLeft)+tr("ysmvr.guide.right_foot")+metres(prevRight):tr("ysmvr.guide.foot_data_incomplete_floor_check_skipped"),339,312,12,327,TEXT);
            g.rect(339,334,317,5,OFF);g.rect(339,334,317*stable,5,stable>=1?ON:GOLD);
            g.left(stable>=1?tr("ysmvr.guide.feet_stable"):tr("ysmvr.guide.waiting_for_steady_feet"),339,359,12,290,stable>=1?ON:DIM);
        } else if(step==4) {
            button(g,339,304,56,34,"−",false,()->{scale=Math.max(.1,scale-.01);edited=true;saved=false;});
            button(g,546,304,56,34,"+",false,()->{scale=Math.min(5,scale+.01);edited=true;saved=false;});
            g.center(String.format(Locale.ROOT,"%.2f ×",scale),470,321,15,120,ON);
        } else if(step==5) {
            g.left(String.format(Locale.ROOT,tr("ysmvr.guide.model_2f_t_pose_s"),scale,calibrated?tr("ysmvr.guide.done"):tr("ysmvr.guide.not_calibrated_here")),339,311,12,325,TEXT);
            button(g,339,331,234,31,saved?tr("ysmvr.guide.saved"):!live?tr("ysmvr.guide.end_demo_and_return"):edited?tr("ysmvr.guide.back_up_and_save_scale"):tr("ysmvr.guide.scale_unchanged"),true,
                live?(ready&&edited&&!saved&&!busy?this::save:null):close);
        } else {
            g.left(ready?tr("ysmvr.guide.hmd_and_hands_ready"):tr("ysmvr.guide.waiting_for_valid_hmd_and_hands"),339,322,13,313,ready?ON:GOLD);
        }
        g.left(status.isEmpty()?live?tr("ysmvr.guide.live_readings_stay_on_this_device"):tr("ysmvr.guide.simulated_input_use_the_in_game_guide"):status,339,394,11,328,DIM);
        button(g,20,438,107,35,tr("ysmvr.guide.previous"),false,busy||step==0?null:()->page(step-1));
        g.center(tr("ysmvr.guide.step")+(step+1)+tr("ysmvr.guide.step_count"),353,456,12,178,DIM);
        button(g,572,438,114,35,step==5?tr("ysmvr.lab.back"):tr("ysmvr.guide.next"),true,busy?null:step==5?close:()->page(step+1));
    }
}
