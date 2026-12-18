package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static com.elfmcys.ysmvr.lab.Motion.*;

/** V2 preserves Vivecraft room samples and their actual client observation times before preview IK. */
public final class ViveTake {
    private static final int MAGIC=0x59565232; // YVR2
    private static final int MAX_SAMPLES=36001;
    public static final int MAX_SECONDS=300;
    private static final long MAX_US=MAX_SECONDS*1_000_000L;
    private static final long STEP=1_000_000L/FPS;
    private static final long STALE=100_000;
    private final List<Sample> samples=new ArrayList<>();
    private final long origin,limit;
    public ViveTake(long now,int seconds) {
        if(seconds<1||seconds>MAX_SECONDS)throw new IllegalArgumentException(tr("ysmvr.file.duration_out_of_range"));
        origin=now;
        limit=seconds*1_000_000L;
    }

    public record Pose(double x,double y,double z,float qx,float qy,float qz,float qw) {
        public boolean valid() {
            double length=qx*qx+qy*qy+qz*qz+qw*qw;
            return Math.abs(x)<=16 && Math.abs(y)<=16 && Math.abs(z)<=16 && length>1e-8 && length<16;
        }
        // Change both local and room coordinates from Vivecraft (-Z forward) to lab (+Z).
        Point preview() {
            double a=-qx,b=qy,c=-qz,d=qw;
            double s=2/(a*a+b*b+c*c+d*d);
            double pitch=Math.asin(Math.max(-1,Math.min(1,s*(a*d-b*c))));
            boolean singular=Math.abs(Math.cos(pitch))<1e-6;
            double yaw=singular?Math.atan2(s*(a*c-b*d),1-s*(b*b+c*c)):
                    Math.atan2(-s*(a*c+b*d),1-s*(a*a+b*b));
            double roll=singular?0:Math.atan2(s*(a*b+c*d),1-s*(a*a+c*c));
            return new Point(new V(-x,y,-z),new V(Math.toDegrees(pitch),Math.toDegrees(yaw),Math.toDegrees(roll)));
        }
    }

    public record Sample(long micros,int mode,boolean leftHanded,boolean seated,Map<Joint,Pose> data) {
        public Sample {
            data=Map.copyOf(data);
            if(mode<0||mode>3||micros<0||micros>MAX_US||data.values().stream().anyMatch(p->!p.valid()))
                throw new IllegalArgumentException(tr("ysmvr.file.invalid_vr_sample"));
        }
        public int mask() {
            int mask=0;
            for(var j:data.keySet())mask|=j.bit();
            return mask;
        }
        public Frame frame() {
            var points=new ArrayList<Point>(JOINTS.length);
            for(var j:JOINTS)points.add(data.containsKey(j)?data.get(j).preview():new Point(V.ZERO,V.ZERO));
            return new Frame(mask(),points);
        }
    }
    public long time(long now) { return Math.max(0,(now-origin)/1000); }
    public boolean finished(long now) { return time(now)>=limit || samples.size()>=MAX_SAMPLES; }
    public boolean due(long now) {
        return !finished(now) && (samples.isEmpty()||time(now)-last().micros()>=8334);
    }
    public int count() { return samples.size(); }
    public Sample last() { return samples.get(samples.size()-1); }
    public void add(Sample sample) {
        if(samples.size()>=MAX_SAMPLES||sample.micros>=limit||
                (samples.isEmpty()?sample.micros!=0:sample.micros<=last().micros))
            throw new IllegalArgumentException(tr("ysmvr.file.invalid_sample_time"));
        samples.add(sample);
    }
    public long duration(long now) {
        return Math.min(limit,Math.max(last().micros+1,time(now)));
    }
    public Path save(Path folder,long duration) throws IOException {
        if(samples.isEmpty()||duration<=last().micros||duration>limit)throw new IOException(tr("ysmvr.file.invalid_recording_duration"));
        Files.createDirectories(folder);
        Path file=Files.createTempFile(folder,".vr-",".part");
        try {
            try(var out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
                out.writeInt(MAGIC);
                out.writeLong(duration);
                out.writeInt(count());
                for(var sample:samples) {
                    out.writeInt((int)sample.micros);
                    out.writeByte(sample.mode | (sample.leftHanded?4:0) | (sample.seated?8:0));
                    out.writeShort(sample.mask());
                    for(var j:JOINTS) {
                        var p=sample.data.get(j);
                        if(p==null)continue;
                        out.writeDouble(p.x); out.writeDouble(p.y); out.writeDouble(p.z);
                        out.writeFloat(p.qx);out.writeFloat(p.qy);out.writeFloat(p.qz);out.writeFloat(p.qw);
                    }
                }
            }
            return Files.move(file,folder.resolve("VR-"+java.time.LocalDateTime.now().format(
                    java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))+".ysmvrrec"));
        } finally { Files.deleteIfExists(file); }
    }

    static Clip decode(DataInputStream in) throws IOException {
        if(in.readInt()!=MAGIC)throw new IOException(tr("ysmvr.file.invalid_vr_file_header"));
        long duration=in.readLong();
        int count=in.readInt();
        if(duration<1||duration>MAX_US||count<1||count>MAX_SAMPLES)
            throw new IOException(tr("ysmvr.file.vr_clip_empty_or_too_long"));
        var take=new ViveTake(0,MAX_SECONDS);
        try {
            for(int i=0;i<count;i++) {
                int us=in.readInt(),flags=in.readUnsignedByte(),mask=in.readUnsignedShort();
                if(flags>15||(mask&~ALL)!=0||us>=duration)throw new IOException(tr("ysmvr.file.invalid_vr_frame"));
                var map=new EnumMap<Joint,Pose>(Joint.class);
                for(var j:JOINTS)if((mask&j.bit())!=0)map.put(j,new Pose(in.readDouble(),in.readDouble(),
                        in.readDouble(),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat()));
                take.add(new Sample(us,flags&3,(flags&4)!=0,(flags&8)!=0,map));
            }
        } catch(IllegalArgumentException e) { throw new IOException(e.getMessage(),e); }
        if(in.read()!=-1)throw new IOException(tr("ysmvr.file.extra_vr_file_data"));
        return take.playback(duration);
    }

    Clip playback(long duration) {
        var result=new ArrayList<Frame>();
        int cursor=0;
        var blank=new Point(V.ZERO,V.ZERO);
        for(long time=0;time<duration;time+=STEP) {
            while(cursor+1<count()&&samples.get(cursor+1).micros<=time)cursor++;
            Sample s=samples.get(cursor);
            int mask=time-s.micros<STALE?s.mask():0;
            var points=new ArrayList<Point>(JOINTS.length);
            for(var j:JOINTS)points.add((mask&j.bit())!=0?s.data.get(j).preview():blank);
            result.add(new Frame(mask,points));
        }
        return new Clip(tr("ysmvr.file.vr_capture"),samples.get(0).leftHanded,result);
    }
}
