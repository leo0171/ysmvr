package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Motion.Joint.*;
import org.vivecraft.api.data.FBTMode;
import org.vivecraft.api.data.VRBodyPart;

/** Check the actual API adapter against the same VRPose contract as Vivecraft. */
public final class VrRecordingChecks {
    private static void require(boolean pass) {if(!pass)throw new AssertionError("VR recording adapter");}
    public static void main(String[] args) {
        var pose=new SimulatedVRPose();
        for(var part:VRBodyPart.values())pose.getOrCreate(part).setPos(0,1,0);
        pose.getOrCreate(VRBodyPart.MAIN_HAND).setPos(.2,1,-.4);
        pose.getOrCreate(VRBodyPart.OFF_HAND).setPos(-.2,1,-.4);
        var all=VrRecording.Source.from(pose,0);
        require(all.mask()==1023 && all.data().get(RIGHT_HAND).x()==.2 && all.data().get(LEFT_HAND).x()==-.2);
        pose.setLeftHanded(true);pose.setSeated(true);
        var swapped=VrRecording.Source.from(pose,1);
        require(swapped.leftHanded()&&swapped.seated()&&swapped.data().get(LEFT_HAND).x()==.2);
        pose.getOrCreate(VRBodyPart.RIGHT_FOOT).setPos(Double.NaN,0,0);
        require(VrRecording.Source.from(pose,2).mask()==991);
        pose.setFbtMode(FBTMode.ARMS_LEGS);
        require(VrRecording.Source.from(pose,3).mask()==31);
        pose.setFbtMode(FBTMode.ARMS_ONLY);
        require(VrRecording.Source.from(pose,4).mask()==7);
        require(VrRecording.Source.from(null,5)==null);
        System.out.println("VrRecordingChecks: room input, handedness, role availability and invalid point passed");
    }
}
