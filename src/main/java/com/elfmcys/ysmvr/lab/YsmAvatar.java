package com.elfmcys.ysmvr.lab;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import com.google.gson.*;
import javax.imageio.ImageIO;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipFile;

import static com.elfmcys.ysmvr.lab.Motion.*;
import static com.elfmcys.ysmvr.lab.Motion.Joint.*;

/** Read only the local Bedrock geometry and diffuse texture. Never execute model code or animations. */
public final class YsmAvatar {
    public static final String DEFAULT = "assets/yes_steve_model/builtin/default/";
    private static final int MAX = 4*1024*1024;
    private static final String[] NAMES = {"north","south","east","west","up","down"};
    private final Map<String,Bone> bones = new LinkedHashMap<>();
    private final int[] pixels;
    private final int width,height;
    private final double su,sv,unit;
    private final V pelvis;
    private final Surface image = new Surface(BodyScene.W*2,BodyScene.H*2);

    public record Surface(int width,int height,int[] colors,float[] depth) {
        Surface(int w,int h) { this(w,h,new int[w*h],new float[w*h]); }
        void clear() { Arrays.fill(colors,0); Arrays.fill(depth,Float.NEGATIVE_INFINITY); }
    }

    private record Basis(V x,V y,V z) {
        static final Basis ID=new Basis(V.X,V.Y,V.Z);
        V apply(V v) { return x.mul(v.x()).add(y.mul(v.y())).add(z.mul(v.z())); }
        Basis compose(Basis b) { return new Basis(apply(b.x),apply(b.y),apply(b.z)); }
        static Basis pose(V r) { return new Basis(V.X.rotate(r),V.Y.rotate(r),V.Z.rotate(r)); }
        // Bedrock faces -Z. The lab mirrors the model's Z coordinate to put its front at +Z.
        static Basis bind(V r) {
            return pose(new V(0,0,-r.z())).compose(pose(new V(0,r.y(),0))).compose(pose(new V(r.x(),0,0)));
        }
        static V swing(V v,V from,V to) {
            V axis=from.cross(to);
            double cos=Math.max(-1,Math.min(1,from.dot(to)));
            if (cos<-.999999) {
                V a=from.cross(Math.abs(from.x())<.8?V.X:V.Z).unit();
                return a.mul(2*a.dot(v)).sub(v);
            }
            return v.add(axis.cross(v)).add(axis.cross(axis.cross(v)).mul(1/(1+cos)));
        }
        Basis aim(V rest,V target) {
            V a=apply(rest).unit(), b=target.unit();
            return a.length()<.5 || b.length()<.5 ? this :
                    new Basis(swing(x,a,b),swing(y,a,b),swing(z,a,b));
        }
    }

    private record Face(V p,V u,V v,V normal,double tx,double ty,double tw,double th) {}
    private static final class Bone {
        final String name,parent;
        final V pivot;
        final Basis rest;
        final List<Face> faces=new ArrayList<>();
        V origin;
        Basis world;
        Bone(JsonObject o) {
            name=o.get("name").getAsString();
            parent=o.has("parent")?o.get("parent").getAsString():"";
            pivot=pos(o,"pivot");
            rest=Basis.bind(vec(o,"rotation"));
        }
    }

    /** A model directory, an unpacked mods directory or an OpenYSM jar. No archive extraction. */
    public static YsmAvatar open(Path source) throws IOException {
        if (Files.isDirectory(source)) {
            if (Files.isRegularFile(source.resolve("models/main.json"))) {
                try (var geo=Files.newInputStream(source.resolve("models/main.json"));
                     var png=Files.newInputStream(source.resolve("textures/default.png"))) {
                    return new YsmAvatar(geo,png);
                }
            }
            try(var files=Files.list(source)) {
                source=files.filter(p->p.getFileName().toString().matches("(?i)(openysm|modernysm).*\\.jar"))
                        .sorted().findFirst().orElseThrow(()->new IOException(tr("ysmvr.avatar.openysm_not_found")));
            }
        }
        try (var zip=new ZipFile(source.toFile())) {
            String base=zip.getEntry(DEFAULT+"models/main.json")!=null?DEFAULT:"";
            var model=zip.getEntry(base+"models/main.json");
            var skin=zip.getEntry(base+"textures/default.png");
            if(model==null || skin==null)throw new IOException(tr("ysmvr.avatar.default_model_or_texture_missing"));
            try(var geo=zip.getInputStream(model);var png=zip.getInputStream(skin)) {
                return new YsmAvatar(geo,png);
            }
        }
    }

    private static byte[] bounded(InputStream in) throws IOException {
        byte[] bytes=in.readNBytes(MAX+1);
        if(bytes.length>MAX) throw new IOException(tr("ysmvr.avatar.model_file_too_large"));
        return bytes;
    }
    private static double finite(double value) {
        if(!Double.isFinite(value)||Math.abs(value)>65536)throw new IllegalArgumentException(tr("ysmvr.avatar.invalid_model_coordinates"));
        return value;
    }
    private static V vec(JsonObject o,String key) {
        if(!o.has(key))return V.ZERO;
        var a=o.getAsJsonArray(key);
        return new V(finite(a.get(0).getAsDouble()),finite(a.get(1).getAsDouble()),finite(a.get(2).getAsDouble()));
    }
    private static V pos(JsonObject o,String key) {
        V v=vec(o,key); return new V(v.x(),v.y(),-v.z());
    }
    private YsmAvatar(InputStream model,InputStream texture) throws IOException {
        byte[] bytes=bounded(texture);
        if(bytes.length<24 || java.nio.ByteBuffer.wrap(bytes).getInt()!=0x89504e47)
            throw new IOException(tr("ysmvr.avatar.png_texture_required"));
        var meta=java.nio.ByteBuffer.wrap(bytes);
        width=meta.getInt(16);height=meta.getInt(20);
        if(width<1||height<1||width>2048||height>2048)throw new IOException(tr("ysmvr.avatar.invalid_texture_size"));
        var bitmap=ImageIO.read(new ByteArrayInputStream(bytes));
        if(bitmap==null)throw new IOException(tr("ysmvr.avatar.cannot_read_texture"));
        pixels=bitmap.getRGB(0,0,width,height,null,0,width);
        JsonObject geometry=JsonParser.parseString(new String(bounded(model),StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var desc=geometry.getAsJsonObject("description");
        su=width/finite(desc.get("texture_width").getAsDouble());
        sv=height/finite(desc.get("texture_height").getAsDouble());
        if(!(su>0&&su<=2048&&sv>0&&sv<=2048))throw new IOException(tr("ysmvr.avatar.invalid_texture_ratio"));
        int count=0;
        for(var element:geometry.getAsJsonArray("bones")) {
            var o=element.getAsJsonObject();
            Bone b=new Bone(o);
            if(bones.size()>=512 || (!b.parent.isEmpty()&&!bones.containsKey(b.parent)) || bones.put(b.name,b)!=null)
                throw new IOException(tr("ysmvr.avatar.unsupported_bone_hierarchy"));
            if(o.has("cubes"))for(var cube:o.getAsJsonArray("cubes")) {
                if(++count>2048)throw new IOException(tr("ysmvr.avatar.too_many_parts"));
                cube(b,cube.getAsJsonObject());
            }
        }
        for(String key:List.of("AllBody","Head","LeftArm","RightArm","LeftForeArm","RightForeArm",
                "LeftHand","RightHand","LeftLeg","RightLeg","LeftLowerLeg","RightLowerLeg","LeftFoot","RightFoot"))
            if(!bones.containsKey(key))throw new IOException(tr("ysmvr.avatar.missing_bone")+key);
        pelvis=bones.get("AllBody").pivot;
        if(pelvis.y()<1||count==0)throw new IOException(tr("ysmvr.avatar.no_body_to_preview"));
        unit=.967/pelvis.y();
    }

    private void cube(Bone bone,JsonObject o) throws IOException {
        V size=vec(o,"size"), pivot=pos(o,"pivot");
        double pad=o.has("inflate")?finite(o.get("inflate").getAsDouble()):0;
        V c=pos(o,"origin").add(new V(size.x(),size.y(),-size.z()).mul(.5));
        Basis rot=Basis.bind(vec(o,"rotation"));
        c=pivot.add(rot.apply(c.sub(pivot))).sub(bone.pivot);
        V x=rot.x.mul(size.x()+2*pad), y=rot.y.mul(size.y()+2*pad), z=rot.z.mul(size.z()+2*pad);
        V[] u={x,x.mul(-1),z,z.mul(-1),x,x},v={y.mul(-1),y.mul(-1),y.mul(-1),y.mul(-1),z,z.mul(-1)};
        V[] normal={rot.z,rot.z.mul(-1),rot.x.mul(-1),rot.x,rot.y,rot.y.mul(-1)};
        V[] depth={z,z.mul(-1),x.mul(-1),x,y,y.mul(-1)};
        if(!o.get("uv").isJsonObject())throw new IOException(tr("ysmvr.avatar.per_face_uv_required"));
        var uv=o.getAsJsonObject("uv");
        for(int i=0;i<6;i++) {
            if(!uv.has(NAMES[i])||u[i].length()<1e-7||v[i].length()<1e-7)continue;
            var tex=uv.getAsJsonObject(NAMES[i]);
            var a=tex.getAsJsonArray("uv");var b=tex.getAsJsonArray("uv_size");
            V p=c.add(depth[i].sub(u[i]).sub(v[i]).mul(.5));
            bone.faces.add(new Face(p,u[i],v[i],normal[i],finite(a.get(0).getAsDouble())*su,
                    finite(a.get(1).getAsDouble())*sv,finite(b.get(0).getAsDouble())*su,finite(b.get(1).getAsDouble())*sv));
        }
    }

    private Basis aim(Bone b,String end,Basis base,V vector) {
        return base.aim(bones.get(end).pivot.sub(b.pivot),vector);
    }
    private Basis drive(Bone b,Basis base,Frame f,Point waist,LabSolver.Output solved) {
        if(solved!=null && solved.body().spine() && (b.name.equals("UpBody")||b.name.equals("UpperBody"))) {
            V target=solved.spineUp();
            if(b.name.equals("UpBody"))target=base.y.add(target).unit();
            return base.aim(V.Y,target);
        }
        if(b.name.equals("UpBody")&&f.has(HEAD)) {
            V delta=f.point(HEAD).pos().sub(waist.pos());
            if(delta.length()>.25 && delta.length()<1.1)return base.aim(new V(0,.665,.042),delta);
        }
        if(b.name.equals("AllHead") && f.has(HEAD))return Basis.pose(f.point(HEAD).rotation());
        boolean left=b.name.startsWith("Left");
        if(!left && !b.name.startsWith("Right"))return base.compose(b.rest);
        int side=left?1:-1;
        String prefix=left?"Left":"Right";
        Joint elbow=left?LEFT_ELBOW:RIGHT_ELBOW,hand=left?LEFT_HAND:RIGHT_HAND;
        Joint knee=left?LEFT_KNEE:RIGHT_KNEE,foot=left?LEFT_FOOT:RIGHT_FOOT;
        return switch(b.name.substring(prefix.length())) {
            case "Arm" -> f.has(elbow)?aim(b,prefix+"ForeArm",base,
                    f.point(elbow).pos().sub(solved==null?MotionLibrary.shoulder(waist,side):solved.shoulder(left))):base;
            case "ForeArm" -> {
                if(!f.has(elbow)||!f.has(hand))yield base;
                V direction=f.point(hand).pos().sub(f.point(elbow).pos());
                Basis arm=aim(b,prefix+"Hand",base,direction);
                V lateral=V.X.rotate(f.point(hand).rotation()), y=direction.mul(-1).unit(),z=lateral.cross(y).unit();
                yield z.length()<.5?arm:new Basis(y.cross(z),y,z);
            }
            case "Hand","Foot" -> {
                Joint end=b.name.endsWith("Hand")?hand:foot;
                yield f.has(end)?Basis.pose(f.point(end).rotation()):base;
            }
            case "Leg" -> f.has(knee)?aim(b,prefix+"LowerLeg",base,
                    f.point(knee).pos().sub(MotionLibrary.hip(waist,side))):base;
            case "LowerLeg" -> f.has(knee)&&f.has(foot)?aim(b,prefix+"Foot",base,
                    MotionLibrary.ankle(f.point(foot)).sub(f.point(knee).pos())):base;
            default -> base.compose(b.rest);
        };
    }

    Surface render(BodyScene scene,Frame f,LabSolver.Output solved) {
        image.clear();
        Point waist=f.point(WAIST);
        Basis body=Basis.pose(waist.rotation());
        for(Bone b:bones.values()) {
            Bone parent=bones.get(b.parent);
            Basis base=parent==null?body:parent.world;
            b.origin=parent==null?waist.pos().add(body.apply(b.pivot.sub(pelvis)).mul(unit)):
                    parent.origin.add(base.apply(b.pivot.sub(parent.pivot)).mul(unit));
            if(solved!=null && (b.name.equals("LeftArm")||b.name.equals("RightArm"))) {
                boolean left=b.name.startsWith("Left");
                b.origin=b.origin.add(solved.shoulder(left).sub(MotionLibrary.shoulder(waist,left?1:-1)));
            }
            b.world=drive(b,base,f,waist,solved);
            for(Face face:b.faces) {
                V n=b.world.apply(face.normal);
                if(scene.depth(n)<=0)continue;
                V a=scene.projection(b.origin.add(b.world.apply(face.p).mul(unit)));
                V u=scene.delta(b.world.apply(face.u).mul(unit)),v=scene.delta(b.world.apply(face.v).mul(unit));
                raster(a,u,v,face,.84+.14*n.y()+.09*scene.depth(n)-.07*n.x());
            }
        }
        return image;
    }
    private void raster(V a,V u,V v,Face face,double light) {
        double ox=(a.x()-BodyScene.X)*2, oy=(a.y()-BodyScene.Y)*2;
        double ux=2*u.x(),uy=2*u.y(),vx=2*v.x(),vy=2*v.y(),det=ux*vy-uy*vx;
        if(Math.abs(det)<.001)return;
        int x0=Math.max(0,(int)Math.floor(ox+Math.min(0,ux)+Math.min(0,vx)));
        int x1=Math.min(image.width,(int)Math.ceil(ox+Math.max(0,ux)+Math.max(0,vx)));
        int y0=Math.max(0,(int)Math.floor(oy+Math.min(0,uy)+Math.min(0,vy)));
        int y1=Math.min(image.height,(int)Math.ceil(oy+Math.max(0,uy)+Math.max(0,vy)));
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++) {
            double dx=x+.5-ox,dy=y+.5-oy;
            double s=(dx*vy-dy*vx)/det,t=(dy*ux-dx*uy)/det;
            if(s<0||t<0||s>=1||t>=1)continue;
            int i=y*image.width+x;
            float z=(float)(a.z()+s*u.z()+t*v.z());
            if(z<image.depth[i])continue;
            int px=(int)Math.floor(face.tx+face.tw*s),py=(int)Math.floor(face.ty+face.th*t);
            if(px<0||py<0||px>=width||py>=height)continue;
            int color=pixels[py*width+px];
            if((color>>>24)<64)continue;
            image.depth[i]=z;
            int r=Math.min(255,(int)(((color>>16)&255)*light));
            int g=Math.min(255,(int)(((color>>8)&255)*light));
            int b=Math.min(255,(int)((color&255)*light));
            image.colors[i]=0xff000000 | r<<16 | g<<8 | b;
        }
    }
}
