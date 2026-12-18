package com.elfmcys.ysmvr;

import static com.elfmcys.ysmvr.lab.Texts.tr;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

final class ProfileLibraryScreen extends Screen {
    private static final int MINT=0xff5ce3be,TEXT=0xffecf5ff,DIM=0xffa4bbd4;
    private final String[] PRESETS={tr("ysmvr.profile.standard"),tr("ysmvr.profile.large_head_short_body"),tr("ysmvr.profile.small_avatar")};
    private final Path folder=FMLPaths.CONFIGDIR.get().resolve("ysmvr-share");
    private String key,message=tr("ysmvr.profile.copy_or_import_adjusts_only_this_model"),source;
    private List<String> names=List.of();
    private List<Path> files=List.of();
    private int x,y,tab,page;
    private ModelProfileStore.Profile proposed;
    ProfileLibraryScreen() {super(Component.literal(tr("ysmvr.main.model_profiles")));}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){minecraft.setScreen(new YsmVrMainScreen());}
    private interface Task {void run() throws IOException;}
    private void button(int dx,int dy,int w,String name,boolean active,Task task) {
        Button b=Button.builder(Component.literal(font.plainSubstrByWidth(name,w-10)),ignored->{
            try {
                var bridge=ActiveBridge.get();
                if(minecraft.player==null||bridge==null||!bridge.isModelLoaded(minecraft.player)||
                        !key.equals(ModelProfileStore.currentKey(minecraft.player,bridge))) {
                    message=tr("ysmvr.profile.model_changed_or_missing_reopen_this_page");
                    proposed=null;
                } else task.run();
            } catch(IOException|RuntimeException e){message=tr("ysmvr.profile.failed")+e.getMessage();}
            if(minecraft.screen==this)rebuildWidgets();
        }).bounds(x+dx,y+dy,w,17).build();
        b.active=active;
        addRenderableWidget(b);
    }
    private void refresh() throws IOException {
        names=ModelProfileStore.profileNames().stream().filter(n->!n.equals(key)).toList();
        files=ProfileTransfer.list(folder);
    }
    private void propose(String name,ModelProfileStore.Profile value){
        source=name;proposed=value;message=tr("ysmvr.profile.confirm_to_back_up_first_then_update");
    }
    @Override protected void init() {
        x=width/2-156;y=height/2-108;
        if(key==null){
            key=ModelProfileStore.currentKey(minecraft.player,ActiveBridge.get());
            try{refresh();}catch(IOException e){message=tr("ysmvr.profile.cannot_read_share_folder");}
        }
        var current=ModelProfileStore.getByKey(key);
        if(proposed!=null) {
            button(14,149,136,tr("ysmvr.guide.cancel"),true,()->{proposed=null;message=tr("ysmvr.profile.cancelled");});
            button(162,149,136,tr("ysmvr.profile.confirm_back_up"),true,()->{
                ModelProfileStore.replaceFit(key,proposed,folder);
                proposed=null;message=tr("ysmvr.profile.applied_see_backup_in_the_import_list");refresh();
            });
        } else {
            for(int i=0;i<3;i++) {
                int target=i;
                button(12+i*97,37,92,new String[]{tr("ysmvr.profile.copy_model_fit"),tr("ysmvr.profile.import_backup"),tr("ysmvr.profile.proportions")}[i],true,()->{
                    tab=target;page=0;refresh();
                    message=tab==1?tr("ysmvr.profile.put_files_in_config_ysmvr_share_and"):
                            tab==2?tr("ysmvr.profile.only_eye_depth_and_height_limit_change"):tr("ysmvr.profile.choose_a_source_then_confirm");
                });
            }
            int n=tab==0?names.size():tab==1?files.size():PRESETS.length;
            page=Math.min(page,Math.max(0,(n-1)/4));
            for(int row=0;row<4&&4*page+row<n;row++){
                int index=4*page+row;
                String label=tab==0?names.get(index):tab==1?files.get(index).getFileName().toString():PRESETS[index];
                button(12,59+row*19,287,label,true,()->propose(label,switch(tab){
                    case 0 -> ProfileTransfer.copy(ModelProfileStore.getByKey(names.get(index)));
                    case 1 -> ProfileTransfer.read(files.get(index));
                    default -> ProfileTransfer.preset(current,index);
                }));
            }
            button(12,139,54,tr("ysmvr.lab.prev_page"),page>0,()->page--);
            button(69,139,54,tr("ysmvr.lab.next_page"),4*(page+1)<n,()->page++);
            button(127,139,76,tr("ysmvr.profile.export_current"),true,()->{
                var output=ProfileTransfer.export(folder,key,current,false);
                message=tr("ysmvr.profile.exported")+output.getFileName();tab=1;page=0;refresh();
            });
            button(208,139,91,tr("ysmvr.profile.reset_fit"),true,()->propose(tr("ysmvr.profile.defaults"),new ModelProfileStore.Profile()));
        }
        button(104,191,104,tr("ysmvr.profile.back_to_settings"),true,this::onClose);
    }
    private void line(GuiGraphics g,String s,int dy,int color) {
        UiText.fit(g,288,font,s,x+12,y+dy,color,false);
    }
    private static String summary(ModelProfileStore.Profile p) {
        return String.format(Locale.ROOT,tr("ysmvr.profile.depth_2f_eyes_s_model_s_player"),p.eyeDepth,
                p.standingEyeLimitCm<0?tr("ysmvr.profile.auto"):p.standingEyeLimitCm+"cm",p.modelScaleOverride==null?tr("ysmvr.profile.global"):p.modelScaleOverride,
                p.playerSizeOverride==null?tr("ysmvr.profile.global"):p.playerSizeOverride);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float pt) {
        renderBackground(g);
        g.fill(x,y,x+312,y+216,0xfa101d2e);
        g.fill(x,y,x+312,y+2,MINT);
        line(g,tr("ysmvr.profile.ysmvr_model_profiles"),8,MINT);line(g,tr("ysmvr.profile.current_model")+key,22,TEXT);
        if(proposed!=null) {
            line(g,tr("ysmvr.profile.source")+source,47,TEXT);
            line(g,tr("ysmvr.profile.before"),69,DIM);line(g,summary(ModelProfileStore.getByKey(key)),81,TEXT);
            line(g,tr("ysmvr.profile.after"),98,DIM);line(g,summary(proposed),110,MINT);
            line(g,tr("ysmvr.profile.tracking_settings_and_global_bindings_stay_intact"),130,DIM);
        } else if((tab==0&&names.isEmpty())||(tab==1&&files.isEmpty())) {
            line(g,tr("ysmvr.profile.no_profiles_yet_export_this_model_first"),82,DIM);
        }
        line(g,message,174,DIM);
        super.render(g,mx,my,pt);
    }
}
