package com.elfmcys.ysmvr.lab;

import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

public final class LanguageChecks implements LabCanvas {
    private static final Pattern SPEC=Pattern.compile("%s|%\\.\\df");
    private static final Pattern KEY=Pattern.compile("\\bysmvr\\.(main|guide|lab|file|motion|joint|review|profile)\\.");
    private final List<String> labels=new ArrayList<>();
    private static void check(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }
    public void quad(double x,double y,double a,double b,double u,double v,int color){}
    public void clip(int x,int y,int w,int h){}
    public void unclip(){}
    public void text(String s,double x,double y,double size,double width,int color,boolean center) {
        check(!KEY.matcher(s).find()&&!s.contains("{."),"unresolved "+s);
        labels.add(s);
    }
    private static List<String> spec(String value) {
        return SPEC.matcher(value).results().map(r->r.group()).toList();
    }
    public static void main(String[] args){
        var base=Texts.load("zh_cn");
        var expected=new HashMap<String,List<String>>();
        var app=new MotionLab(Path.of("build","tmp","language-check"),()->{throw new AssertionError("closed");});
        var view=new LanguageChecks();
        var labelsSeen=new HashSet<String>();
        app.choose(MotionLibrary.STEPS);
        app.key("home");
        for(String code:Texts.LANGUAGES){
            var words=Texts.load(code);
            check(base.keySet().equals(words.keySet()),code+" keys");
            Texts.select(code);
            app.languageChanged();
            for(String key:base.keySet()){
                String value=Texts.tr(key);
                check(!value.equals(key)&&!value.contains("\ufffd")&&!value.contains("{."),code+" "+key);
                var types=spec(value);
                check(expected.computeIfAbsent(key,k->types).equals(types),code+" "+key+" format");
                if(!types.isEmpty())String.format(Locale.ROOT,value,types.stream().map(t->t.equals("%s")?(Object)"OK":.94).toArray());
                if(!code.startsWith("zh")&&!code.equals("lzh")&&!code.equals("ja_jp"))
                    check(value.codePoints().noneMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN),code+" "+key+" Han");
            }
            check(labelsSeen.add(Texts.tr("ysmvr.locale")),code);
            app.advance(System.nanoTime());
            view.labels.clear();
            app.render(view,0,0);
            check(view.labels.contains(words.get("ysmvr.motion.switch_feet")),code+" title");
            check(view.labels.contains(words.get("ysmvr.joint.r_hand")),code+" joint");
            app.down(150,20,0);
            for(int step=0;step<6;step++){
                app.render(view,0,0);
                app.down(48+step*112,69,0);
                app.render(view,0,0);
            }
            check(view.labels.contains(words.get("ysmvr.guide.tracking")),code+" guide");
            app.key("escape");
        }
        Texts.install(key->key);
        check(Texts.tr("ysmvr.main.general").equals("General"),"English fallback");
        Texts.select("zh_cn");
        System.out.println("LanguageChecks: "+labelsSeen.size()+" languages, "+base.size()+" entries, formats, switching and 6 guide pages passed");
    }
}
