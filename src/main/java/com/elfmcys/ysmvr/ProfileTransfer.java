package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.io.IOException;

import static com.elfmcys.ysmvr.ModelProfileStore.Profile;

/** Share only per-model rig, camera, offset and size values. Preserve the destination's tracking configuration. */
final class ProfileTransfer {
    static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final int LIMIT=1<<20;
    static Profile copy(Profile profile) throws IOException {return decode(encode(profile));}
    private static String encode(Profile p) {
        JsonObject o=GSON.toJsonTree(p).getAsJsonObject();
        o.remove("bodyConfig");
        return GSON.toJson(o);
    }
    static Profile decode(String json)throws IOException {
        try {
            if(json.length()>LIMIT)throw new IOException(tr("ysmvr.profile.profile_too_large"));
            JsonObject o=JsonParser.parseString(json).getAsJsonObject();
            if(!o.has("offsetX")||!o.has("animationOffsets")||!o.has("mainArmBone"))
                throw new IOException(tr("ysmvr.profile.choose_a_ysmvr_model_profile"));
            o.remove("bodyConfig");
            for(var field:Profile.class.getFields()){
                var item=o.get(field.getName());
                if(item==null)continue;
                Class<?> type=field.getType();
                if(type==Float.class&&item.isJsonNull())continue;
                if(type==Map.class) {
                    if(!item.isJsonObject())throw new IOException(tr("ysmvr.profile.missing_animation_map"));
                    for(var entry:item.getAsJsonObject().entrySet()) {
                        var values=entry.getValue().getAsJsonArray();
                        if(values.size()!=3)throw new IOException(tr("ysmvr.profile.animation_offset_needs_three_axes"));
                        for(var v:values)if(!v.getAsJsonPrimitive().isNumber())throw new IOException(tr("ysmvr.profile.animation_offsets_must_be_numeric"));
                    }
                } else {
                    var value=item.getAsJsonPrimitive();
                    if(!(type==String.class?value.isString():type==boolean.class?value.isBoolean():value.isNumber()))
                        throw new IOException(tr("ysmvr.profile.wrong_field_type")+field.getName());
                }
            }
            Profile p=GSON.fromJson(o,Profile.class);
            if(p.mainArmBone==null||p.offArmBone==null||p.mainArmBone.length()>256||p.offArmBone.length()>256
                    ||p.standingEyeLimitCm< -1||p.standingEyeLimitCm>100)throw new IOException(tr("ysmvr.profile.invalid_bone_name_or_eye_height"));
            for(var field:Profile.class.getFields()){
                String key=field.getName();
                if(field.getType()==float.class) {
                    float v=field.getFloat(p);
                    if(key.equals("eyeDepth"))range(v,0,1);
                    else if(key.toLowerCase(Locale.ROOT).contains("rot"))range(v,-180,180);
                    else range(v,-32,32);
                }
            }
            if(p.playerSizeOverride!=null)range(p.playerSizeOverride,.1f,5);
            if(p.modelScaleOverride!=null)range(p.modelScaleOverride,.1f,5);
            triples(p.animationOffsets,32);triples(p.animationRotOffsets,180);
            return p;
        } catch(RuntimeException|ReflectiveOperationException|StackOverflowError e) {
            throw new IOException(tr("ysmvr.profile.incompatible_profile"),e);
        }
    }
    private static void range(float x,float lo,float hi)throws IOException {
        if(!Float.isFinite(x)||x<lo||x>hi)throw new IOException(tr("ysmvr.profile.value_out_of_range"));
    }
    private static void triples(Map<String,float[]> map,int limit)throws IOException {
        if(map==null||map.size()>2048)throw new IOException(tr("ysmvr.profile.invalid_animation_count"));
        for(var entry:map.entrySet()) {
            float[] values=entry.getValue();
            if(entry.getKey()==null||entry.getKey().length()>4096||values==null||values.length!=3)
                throw new IOException(tr("ysmvr.profile.animation_offset_needs_three_axes"));
            for(float v:values)range(v,-limit,limit);
        }
    }
    static List<Path> list(Path folder)throws IOException {
        Files.createDirectories(folder);
        try(var files=Files.list(folder)) {
            return files.filter(p->p.getFileName().toString().endsWith(".json")&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
                    .sorted(Comparator.comparingLong((Path p)->p.toFile().lastModified()).reversed()).limit(500).toList();
        }
    }
    static Profile read(Path file)throws IOException {
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>LIMIT)throw new IOException(tr("ysmvr.profile.profile_too_large_or_unavailable"));
        return decode(Files.readString(file));
    }
    static Path export(Path folder,String key,Profile p,boolean backup)throws IOException {
        String name=key.replaceAll("[^a-zA-Z0-9_一-龥.-]","_");
        if(name.length()>48)name=name.substring(0,48);
        String stamp=LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"));
        String json=encode(copy(p));
        if(json.getBytes(StandardCharsets.UTF_8).length>LIMIT)throw new IOException(tr("ysmvr.profile.profile_too_large"));
        Files.createDirectories(folder);
        Path file=folder.resolve((backup?"backup-":"model-")+stamp+"-"+name+"-"+UUID.randomUUID().toString().substring(0,6)+".json");
        return Files.writeString(file,json,StandardOpenOption.CREATE_NEW);
    }

    static void commit(Path folder,Path archive,String key,Profile existing,Profile replacement)throws IOException {
        Files.createDirectories(folder);
        Path file=folder.resolve(key.replaceAll("[\\\\/:*?\"<>|]","_")+".json");
        if(Files.isSymbolicLink(file))throw new IOException(tr("ysmvr.profile.cannot_write_to_a_link"));
        Path temp=Files.createTempFile(folder,".profile-",".tmp");
        try {
            Files.writeString(temp,GSON.toJson(replacement),StandardCharsets.UTF_8);
            export(archive,key,existing,true);
            try {
                Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } catch(AtomicMoveNotSupportedException e) {
                Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {Files.deleteIfExists(temp);}
    }
    static Profile preset(Profile current,int index)throws IOException {
        var p=copy(current);
        // Eye depth and eye-height allowance alone are adjusted, proportions stay untouched.
        p.eyeDepth=switch(index){case 1->.22f;case 2->.28f;default->1f/3f;};
        p.standingEyeLimitCm=switch(index){case 1->3;case 2->5;default->-1;};
        return p;
    }
}
