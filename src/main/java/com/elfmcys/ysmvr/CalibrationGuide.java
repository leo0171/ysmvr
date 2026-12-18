package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.elfmcys.ysmvr.lab.GuideView;
import com.elfmcys.ysmvr.lab.Motion;
import com.elfmcys.ysmvr.lab.ViveTake;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.ModList;
import org.vivecraft.api.data.VRBodyPart;
import java.util.Map;
import java.util.stream.Collectors;

/** The guide observes room samples only while open. No changes until the corresponding confirmation. */
final class CalibrationGuide implements GuideView.Actions {
    final GuideView view;
    private final Minecraft mc=Minecraft.getInstance();
    private final String key;
    private final int startingMode=VrBodyConfig.trackingMode;
    private final Object startingPlayer=mc.player;
    private long lastPoll;
    private boolean leasedPose,original;
    CalibrationGuide(Runnable close) {
        key=ModelProfileStore.currentKey(mc.player,ActiveBridge.get());
        view=new GuideView(this,close);
    }
    private boolean valid() {
        Bridge b=ActiveBridge.get();
        return mc.player!=null&&mc.player==startingPlayer&&b!=null&&b.isModelLoaded(mc.player)&&key.equals(ModelProfileStore.currentKey(mc.player,b));
    }
    private ViveTake.Sample sample() {
        if(valid()&&ModList.get().isLoaded("vivecraft")&&!VrSimulator.isEnabled())
            return VrRecording.read(0);
        return new ViveTake.Sample(0,0,false,false,Map.of());
    }
    void poll(long now) {
        if(lastPoll!=0&&now-lastPoll<45_000_000L)return;
        lastPoll=now;
        boolean pending=VrCalibration.isPending();
        if(leasedPose&&!pending)restore();
        var sample=sample();
        int expected=switch(sample.mode()){case 3->1023;case 2->63;default->7;};
        int required=startingMode==5?63:7;
        view.calibrationState(required,VrCalibration.guideCountdown(this));
        expected|=required;
        String[] names=new String[10];
        if(sample.mode()>0)Bindings.collect(names,sample.leftHanded());
        Float scale=ModelProfileStore.getByKey(key).modelScaleOverride;
        view.sample(sample.frame(),expected,valid()?key+tr("ysmvr.guide.mode")+VrBodyConfig.trackingMode:tr("ysmvr.guide.model_missing_or_changed"),
                names,scale==null?VrBodyConfig.modelScale:scale,pending,VrCalibration.lastSuccess(),now);
    }
    private static final class Bindings {
        static void collect(String[] names,boolean left) {
            for(Motion.Joint joint:Motion.Joint.values()) {
                var part=switch(joint) {
                    case LEFT_HAND -> left?VRBodyPart.MAIN_HAND:VRBodyPart.OFF_HAND;
                    case RIGHT_HAND -> left?VRBodyPart.OFF_HAND:VRBodyPart.MAIN_HAND;
                    default -> VRBodyPart.valueOf(joint.name());
                };
                var list=VrBindings.get(part);
                if(list!=null)names[joint.ordinal()]=list.stream().map(b->b.boneName).limit(3).collect(Collectors.joining(" / "));
            }
        }
    }
    boolean captureReady() {
        var data=sample();
        int required=startingMode==5?63:7;
        return (data.mask()&required)==required&&VrBodyConfig.trackingMode==startingMode&&ClientSetup.isTrackingEnabled();
    }
    @Override public boolean calibrate() {
        if(!captureReady()||VrCalibration.isPending())return false;
        original=VrBodyConfig.calibrationStandingPose;
        leasedPose=true;
        VrBodyConfig.setCalibrationStandingPose(false);
        if(VrCalibration.requestGuided(this))return true;
        restore();
        return false;
    }
    void restore(){
        if(leasedPose) {
            VrCalibration.cancelGuided(this);
            VrBodyConfig.setCalibrationStandingPose(original);
            leasedPose=false;
            if(valid()&&VrCalibration.lastSuccess())ModelProfileStore.saveCurrentBodyConfig(mc.player,ActiveBridge.get());
        }
    }
    @Override public boolean apply(double scale) {
        if(!valid()||VrCalibration.isPending()||(sample().mask()&7)!=7||!Double.isFinite(scale))return false;
        try {
            var draft=ProfileTransfer.copy(ModelProfileStore.getByKey(key));
            draft.modelScaleOverride=(float)scale;
            ModelProfileStore.replaceFit(key,draft,net.minecraftforge.fml.loading.FMLPaths.CONFIGDIR.get().resolve("ysmvr-share"));
            return true;
        } catch(java.io.IOException|RuntimeException e) {
            YsmVrMod.LOGGER.warn("[ysmvr] 无法保存向导模型适配",e);
            return false;
        }
    }
}
