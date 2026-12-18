package com.elfmcys.ysmvr;

import com.elfmcys.ysmvr.ModelProfileStore.Profile;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public final class ProfileTransferChecks {
    private static void check(boolean ok,String test){if(!ok)throw new AssertionError(test);}
    public static void main(String[] args)throws Exception {
        var base=Files.createTempDirectory("ysmvr-fit-tests");
        var share=base.resolve("share");
        try {
            Profile source=new Profile();
            source.mainArmBone="RightForeArm";
            source.animationOffsets.put("walk",new float[]{1,-2,3});
            source.modelScaleOverride=.98f;
            source.playerSizeOverride=.94f;
            source.bodyConfig.put("trackingMode",5);
            var name=ProfileTransfer.export(share,"user/test",source,false);
            check(name.getParent().equals(share)&&!Files.readString(name).contains("trackingMode"),"portable export");
            var copied=ProfileTransfer.read(name);
            copied.animationOffsets.get("walk")[0]=2;
            check(source.animationOffsets.get("walk")[0]==1,"independent copy");
            check(ProfileTransfer.decode(ProfileTransfer.GSON.toJson(source)).bodyConfig.isEmpty(),"ignore global settings");
            Profile replacement=ProfileTransfer.preset(source,1);
            check(replacement.eyeDepth==.22f&&replacement.standingEyeLimitCm==3&&replacement.playerSizeOverride==.94f,"preset");
            replacement.bodyConfig.put("trackingMode",3);
            Path file=base.resolve("model.json");
            Files.writeString(file,ProfileTransfer.GSON.toJson(source));
            ProfileTransfer.commit(base,share,"model",source,replacement);
            var backups=ProfileTransfer.list(share).stream().filter(p->p.getFileName().toString().startsWith("backup-")).toList();
            check(backups.size()==1&&ProfileTransfer.read(backups.get(0)).eyeDepth==source.eyeDepth,"restorable backup");
            var saved=ProfileTransfer.GSON.fromJson(Files.readString(file),Profile.class);
            check(saved.eyeDepth==.22f&&((Number)saved.bodyConfig.get("trackingMode")).intValue()==3,"preserve destination mode");
            byte[] before=Files.readAllBytes(file);
            try {
                ProfileTransfer.commit(base,file,"model",replacement,source);
                throw new AssertionError("commit without a backup");
            } catch(IOException expected){}
            check(Arrays.equals(before,Files.readAllBytes(file)),"backup failure is safe");
            for(String bad:List.of("{}","[]","null","{",
                    "{'mainArmBone':'','animationOffsets':{},'offsetX':999}",
                    "{'mainArmBone':'','animationOffsets':{},'offsetX':0,'headsetHandsOnly':'false'}",
                    "{'mainArmBone':'','animationOffsets':{},'offsetX':0,'modelScaleOverride':0}",
                    "{'mainArmBone':'','animationOffsets':{'x':[0,1]},'offsetX':0}",
                    "{'mainArmBone':'','animationOffsets':{'x':[0,1,null]},'offsetX':0}")){
                try{ProfileTransfer.decode(bad);throw new AssertionError("invalid fit accepted");}
                catch(IOException expected){}
            }
            if(args.length>0) {
                int count=0;
                try(var files=Files.list(Path.of(args[0]))) {
                    for(var input:files.filter(p->p.toString().endsWith(".json")).toList()){
                        var profile=ProfileTransfer.read(input);
                        var load=ProfileTransfer.read(ProfileTransfer.export(share,"test",profile,false));
                        check(ProfileTransfer.GSON.toJson(profile).equals(ProfileTransfer.GSON.toJson(load)),"disk profile round trip");
                        count++;
                    }
                }
                System.out.println("Local fits read without writes to the game: "+count);
            }
            System.out.println("ProfileTransferChecks: validated imports, presets, backup, failed write and restoration passed");
        } finally {
            try(var tree=Files.walk(base)){
                for(var path:tree.sorted(Comparator.reverseOrder()).toList())Files.delete(path);
            }
        }
    }
}
