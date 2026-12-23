package cn.xiaoji.cinema;

import android.content.Context;
import android.os.SystemClock;
import android.text.TextUtils;
import androidx.media3.common.*;
import androidx.media3.exoplayer.MetadataRetriever;
import androidx.media3.exoplayer.source.TrackGroupArray;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.*;
import java.util.function.Consumer;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class MediaInfo {
    int width,height;
    long elapsed;
    boolean hdr,ready;
    final Set<String> audio=new LinkedHashSet<>(),subtitles=new LinkedHashSet<>();
    static String language(Format f){
        String tag=f.language;
        String lang=tag==null||tag.equals("und")?"":Locale.forLanguageTag(tag).getDisplayName(Locale.SIMPLIFIED_CHINESE);
        if(lang.isEmpty())lang="未知";
        if("application/cea-608".equals(f.sampleMimeType)||"application/cea-708".equals(f.sampleMimeType))
            return "未知".equals(lang)?"隐藏字幕（待确认）":lang+" · 隐藏字幕";
        return TextUtils.isEmpty(f.label)||lang.equals(f.label)?lang:lang+" · "+f.label;
    }
    static boolean hdr(Format f){
        if(f.colorInfo==null)return MimeTypes.VIDEO_DOLBY_VISION.equals(f.sampleMimeType);
        int transfer=f.colorInfo.colorTransfer;
        return transfer==C.COLOR_TRANSFER_ST2084||transfer==C.COLOR_TRANSFER_HLG||MimeTypes.VIDEO_DOLBY_VISION.equals(f.sampleMimeType);
    }
    static String shortQuality(int w,int h,boolean hdr){
        if(h<=0)return "画质未知";
        return (w>=3840&&h>=1600?"4K":h+"p")+(hdr?" HDR":"");
    }
    static String quality(int w,int h,boolean hdr){
        if(w<=0||h<=0)return "画质未知";
        String name=w>=3840&&h>=1600?"4K  ·  ":h==1080?"1080p  ·  ":h==720?"720p  ·  ":"";
        return name+w+" × "+h+(hdr?"  HDR":"");
    }
    void add(TrackGroup g){
        for(int n=0;n<g.length;n++){
            Format f=g.getFormat(n);
            if(g.type==C.TRACK_TYPE_VIDEO && f.width>0 && f.height>0 && f.width*f.height>width*height){
                width=f.width;height=f.height;hdr=hdr(f);
            }
            if(g.type==C.TRACK_TYPE_AUDIO)audio.add(language(f));
            if(g.type==C.TRACK_TYPE_TEXT)subtitles.add(language(f));
        }
    }
    String summary(){
        String sound=audio.isEmpty()?"音轨未知":audio.size()==1?audio.iterator().next()+"音轨":audio.size()+" 种音轨";
        String subs=subtitles.isEmpty()?"未检测到独立字幕":subtitles.size()==1?subtitles.iterator().next()+"字幕":subtitles.size()+" 种字幕";
        return sound+"   ·   "+subs;
    }
    String details(){
        return "音轨 "+(audio.isEmpty()?"未知":TextUtils.join(" / ",audio))+"   ·   字幕 "+(subtitles.isEmpty()?"未检测到独立轨":TextUtils.join(" / ",subtitles));
    }
    static MediaItem item(Episode ep){
        return new MediaItem.Builder().setUri(ep.url).setMimeType(ep.url.contains(".m3u8")?MimeTypes.APPLICATION_M3U8:MimeTypes.VIDEO_MP4).build();
    }
    static Runnable inspect(Context app,Episode episode,Consumer<MediaInfo> result){
        long begin=SystemClock.elapsedRealtime();
        ListenableFuture<TrackGroupArray> f=MetadataRetriever.retrieveMetadata(app,item(episode));
        Runnable timeout=()->f.cancel(true);
        main.postDelayed(timeout,8500);
        f.addListener(()->{
            main.removeCallbacks(timeout);
            MediaInfo info=new MediaInfo();
            try{
                TrackGroupArray groups=f.get();
                for(int n=0;n<groups.length;n++)info.add(groups.get(n));
                info.ready=groups.length>0;
            }catch(Exception ignored){/* Keep unknown fields unknown. */}
            info.elapsed=SystemClock.elapsedRealtime()-begin;
            result.accept(info);
        },main::post);
        return timeout;
    }
    static String active(Watch w,int type){
        for(Tracks.Group group:w.player.getCurrentTracks().getGroups()){
            if(group.getType()!=type)continue;
            for(int i=0;i<group.length;i++)if(group.isTrackSelected(i)){
                Format f=group.getTrackFormat(i);
                return type==C.TRACK_TYPE_VIDEO?shortQuality(f.width,f.height,hdr(f)):language(f);
            }
        }
        return type==C.TRACK_TYPE_TEXT?"未开启独立字幕":"自动";
    }
    static void menu(Watch w){
        Screen.Pane menu=w.new Pane("画质与语言");
        String[] titles={"画质","音轨","字幕"};
        int[] types={C.TRACK_TYPE_VIDEO,C.TRACK_TYPE_AUDIO,C.TRACK_TYPE_TEXT};
        int[] icons={23,25,26};
        for(int i=0;i<types.length;i++){
            int type=types[i];
            menu.entry(icons[i],titles[i],active(w,type),false,true,()->{menu.dismiss();choose(w,type);});
        }
        menu.entry(27,"全屏画面延伸",w.fillEnabled()?"已开启，点击关闭":"已关闭，点击开启",w.fillEnabled(),false,()->{
            w.toggleFill();menu.dismiss();
        });
        menu.open();
    }
    static void choose(Watch w,int type){
        boolean text=type==C.TRACK_TYPE_TEXT;
        List<String> labels=new ArrayList<>();
        List<TrackSelectionOverride> options=new ArrayList<>();
        labels.add(text?"关闭字幕":"自动");options.add(null);
        int current=0;
        for(Tracks.Group g:w.player.getCurrentTracks().getGroups()){
            if(g.getType()!=type)continue;
            for(int i=0;i<g.length;i++){
                if(!g.isTrackSupported(i))continue;
                Format f=g.getTrackFormat(i);
                String label=type==C.TRACK_TYPE_VIDEO?quality(f.width,f.height,hdr(f))+(f.bitrate>0?" · "+f.bitrate/1000+" kbps":""):
                    language(f)+(f.channelCount>0?" · "+f.channelCount+" 声道":"");
                if(g.isTrackSelected(i)){
                    if(text||w.player.getTrackSelectionParameters().overrides.containsKey(g.getMediaTrackGroup()))current=labels.size();
                    else labels.set(0,"自动  ·  "+active(w,type));
                }
                labels.add(label);options.add(new TrackSelectionOverride(g.getMediaTrackGroup(),i));
            }
        }
        String title=text?"字幕":type==C.TRACK_TYPE_AUDIO?"音轨":"画质";
        Screen.Pane pane=w.new Pane(title);
        int token=w.serial;
        if(labels.size()==1){
            pane.note(text?"没有检测到可切换的字幕轨。已经压在画面里的字幕无法关闭。":"当前片源暂无可选"+title+"，请稍后再试或更换片源。");
        }else{
            pane.options(labels.toArray(new String[0]),current,1,n->{
                if(w.serial!=token){w.toast("播放内容已变化，请重新选择");return;}
                TrackSelectionParameters.Builder b=w.player.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(type).setTrackTypeDisabled(type,text&&n==0);
                if(n!=0)b.setOverrideForType(options.get(n));
                w.player.setTrackSelectionParameters(b.build());
            });
        }
        pane.open();
    }
}
