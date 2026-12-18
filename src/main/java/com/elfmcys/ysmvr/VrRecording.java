package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.elfmcys.ysmvr.lab.Motion.Joint;
import com.elfmcys.ysmvr.lab.MotionLab;
import com.elfmcys.ysmvr.lab.ViveTake;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;

/** User-initiated, local room-space capture. The live pose store is deliberately not involved. */
final class VrRecording {
    private static ViveTake active,unsaved;
    private static long duration,lastStatus;
    private static int seconds;
    private static boolean saving;

    // A client-only command avoids sending a request through an integrated or remote server.
    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ysmvrrec")
                .executes(ctx->{status();return 1;})
                .then(Commands.argument("seconds",IntegerArgumentType.integer(1,ViveTake.MAX_SECONDS)).executes(ctx->{
                    start(IntegerArgumentType.getInteger(ctx,"seconds"));return 1;
                }))
                .then(Commands.literal("stop").executes(ctx->{stop();return 1;}))
                .then(Commands.literal("retry").executes(ctx->{retry();return 1;})));
    }

    private static void message(String text,boolean overlay) {
        var player=Minecraft.getInstance().player;
        if(player!=null)player.displayClientMessage(Component.literal("[YSMVR] "+text),overlay);
        if(!overlay)YsmVrMod.LOGGER.info("[ysmvr] {}",text);
    }
    static String button() {
        return active!=null?tr("ysmvr.record.stop_and_save_vr"):saving?tr("ysmvr.record.saving_vr_recording"):unsaved!=null?tr("ysmvr.record.retry_saving_vr"):tr("ysmvr.record.record_live_vr_30_s");
    }
    static void toggle() {
        if(active!=null)stop();
        else if(unsaved!=null)retry();
        else start(30);
    }
    static void start(int length) {
        if(active!=null||unsaved!=null||saving) { status();return; }
        if(Minecraft.getInstance().player==null||!ModList.get().isLoaded("vivecraft") || VrSimulator.isEnabled()) {
            message(tr("ysmvr.record.connect_vivecraft_and_turn_off_legacy_simulation"),false);return;
        }
        long now=System.nanoTime();
        ViveTake.Sample first=read(0);
        if(!first.data().containsKey(Joint.HEAD)) {
            message(tr("ysmvr.record.no_room_pose_from_hmd_recording_did"),false);return;
        }
        active=new ViveTake(now,length);
        active.add(first);
        seconds=length;
        lastStatus=now;
        message(tr("ysmvr.record.recording_vr_for")+seconds+tr("ysmvr.record.s_with")+first.data().size()+tr("ysmvr.record.points_save_early_with_ysmvrrec_stop"),false);
    }
    static void status() {
        if(active==null) {
            message(saving?tr("ysmvr.record.saving_vr_capture"):unsaved==null?tr("ysmvr.record.no_active_vr_recording"):tr("ysmvr.record.save_failed_try_ysmvrrec_retry"),false);
        } else message(progress(System.nanoTime()),false);
    }
    private static String progress(long now) {
        return tr("ysmvr.record.vr_recording")+active.time(now)/1_000_000+" / "+seconds+tr("ysmvr.record.s")+active.last().data().size()+tr("ysmvr.record.active_points");
    }
    static void tick() {
        if(active==null)return;
        long now=System.nanoTime();
        if(active.finished(now)||Minecraft.getInstance().player==null||VrSimulator.isEnabled()) {stop();return;}
        if(active.due(now))active.add(read(active.time(now)));
        if(now-lastStatus>=1_000_000_000L) {
            lastStatus=now;
            message(progress(now),true);
        }
    }
    static void stop() {
        if(active==null){status();return;}
        duration=active.duration(System.nanoTime());
        unsaved=active;
        active=null;
        retry();
    }
    static void logout() { if(active!=null)stop(); }
    static void retry() {
        if(unsaved==null||saving){status();return;}
        saving=true;
        var take=unsaved;
        long length=duration;
        message(tr("ysmvr.record.recording_stopped_saving")+take.count()+tr("ysmvr.record.samples"),false);
        Minecraft client=Minecraft.getInstance();
        // Complete an already requested disk write even if the client is closing.
        Thread writer=new Thread(()->{
            try {
                var path=take.save(MotionLab.defaultFolder(),length);
                YsmVrMod.LOGGER.info("[ysmvr] VR recording saved {}",path.getFileName());
                client.execute(()->{
                    unsaved=null;
                    saving=false;
                    message(tr("ysmvr.record.vr_recording_saved")+path.getFileName()+tr("ysmvr.record.open_replays_in_the_simulator"),false);
                });
            } catch(IOException|RuntimeException e) {
                YsmVrMod.LOGGER.warn("[ysmvr] VR 录制保存失败",e);
                client.execute(()->{
                    saving=false;
                    message(tr("ysmvr.record.save_failed_capture_held_in_memory_run"),false);
                });
            }
        },"YSMVR recording writer");
        writer.setDaemon(false);
        writer.start();
    }
    static ViveTake.Sample read(long time) {
        try {
            var sample=Source.latest(time);
            if(sample!=null)return sample;
        } catch(RuntimeException|LinkageError ignored) { }
        return new ViveTake.Sample(time,0,false,false,Map.of());
    }
    static final class Source {
        static ViveTake.Sample latest(long time) {
            var api=VRClientAPI.instance();
            if(api==null||!api.isVRActive())return null;
            return from(api.getLatestRoomPose(),time);
        }
        static ViveTake.Sample from(VRPose room,long time) {
            if(room==null||room.getFBTMode()==null)return null;
            boolean left=room.isLeftHanded();
            var result=new EnumMap<Joint,ViveTake.Pose>(Joint.class);
            for(Joint joint:Joint.values()) {
                VRBodyPart part=switch(joint) {
                    case LEFT_HAND -> left?VRBodyPart.MAIN_HAND:VRBodyPart.OFF_HAND;
                    case RIGHT_HAND -> left?VRBodyPart.OFF_HAND:VRBodyPart.MAIN_HAND;
                    default -> VRBodyPart.valueOf(joint.name());
                };
                if(!part.availableInMode(room.getFBTMode()))continue;
                try {
                    var data=room.getBodyPartData(part);
                    if(data==null)continue;
                    var pos=data.getPos();
                    var q=data.getRotation();
                    if(pos==null||q==null)continue;
                    var pose=new ViveTake.Pose(pos.x,pos.y,pos.z,q.x(),q.y(),q.z(),q.w());
                    if(pose.valid())result.put(joint,pose);
                } catch(RuntimeException ignored) { /* One lost role must not erase the remaining sensors. */ }
            }
            int mode=switch(room.getFBTMode()) {
                case ARMS_ONLY -> 1;
                case ARMS_LEGS -> 2;
                case WITH_JOINTS -> 3;
            };
            return new ViveTake.Sample(time,mode,left,room.isSeated(),result);
        }
    }
}
