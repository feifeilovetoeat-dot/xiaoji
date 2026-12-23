package cn.xiaoji.cinema;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.view.*;
import android.widget.*;
import androidx.media3.exoplayer.hls.playlist.*;
import androidx.media3.ui.TimeBar;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static cn.xiaoji.cinema.Library.*;

/** A single decoder, a bounded cache and one pending request per visible gesture. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class Frames implements TimeBar.OnScrubListener {
    final Watch w;
    final ImageView image;
    final TextView time;
    final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<>(15);
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    volatile int epoch;
    Future<?> job;
    String requested="";
    Runnable delayed;
    String lastUrl;
    HlsMediaPlaylist list;
    Frames(Watch w){
        this.w=w;
        image=new ImageView(w);image.setBackground(w.rounded(0xee121217,8));image.setClipToOutline(true);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setVisibility(View.GONE);
        w.layer(w.frame,image,136,76,Gravity.CENTER,0,0);
        time=w.button("",0xcc171718,Screen.W,()->{});time.setClickable(false);time.setVisibility(View.GONE);
        w.layer(w.frame,time,Screen.H,34,Gravity.CENTER,0,0);
    }
    public void onScrubStart(TimeBar bar,long t){onScrubMove(bar,t);}
    public void onScrubMove(TimeBar bar,long t){
        time.setText(Screen.clock(t));time.setVisibility(View.VISIBLE);request(t,true);
    }
    public void onScrubStop(TimeBar bar,long t,boolean cancel){hide();}
    void hide(){
        epoch++;requested="";
        if(delayed!=null)main.removeCallbacks(delayed);
        if(job!=null)job.cancel(true);
        image.setVisibility(View.GONE);time.setVisibility(View.GONE);
        if(w.touch!=null){w.touch.hint.setTranslationY(0);w.touch.preview.setTranslationY(w.dp(24));}
    }
    void close(){hide();worker.shutdownNow();cache.evictAll();}
    void place(Bitmap frame,boolean timeline){
        boolean display=frame!=null&&w.frame.getHeight()>=w.dp(166);
        boolean reveal=display&&image.getVisibility()!=View.VISIBLE;
        image.setImageBitmap(frame);image.setVisibility(display?View.VISIBLE:View.GONE);
        if(reveal)Motion.pulse(image);
        image.setTranslationY(w.dp(timeline?-34:-24));
        time.setTranslationY(w.dp(display?20:-13));
        w.touch.hint.setTranslationY(w.dp(display?38:0));w.touch.preview.setTranslationY(w.dp(display?62:24));
    }
    void request(long t,boolean timeline){
        if(w.offline||!w.ready||w.inPip||w.locked||w.current.episodes.size()<=w.idx||worker.isShutdown())return;
        String url=w.current.episodes.get(w.idx).url;
        String key=url+"#"+(t/3000);
        if(key.equals(requested))return;
        requested=key;
        if(delayed!=null)main.removeCallbacks(delayed);
        int seq=++epoch,serial=w.serial;
        Bitmap hit=cache.get(key);
        place(hit,timeline);
        if(hit!=null)return;
        delayed=()->{
            if(job!=null&&!job.isDone())job.cancel(true);
            job=worker.submit(()->{
                if(seq!=epoch)return;
                try{
                    Bitmap bmp=extract(url,t);
                    if(bmp==null)return;
                    cache.put(key,bmp);
                    main.post(()->{if(seq==epoch&&w.serial==serial&&!w.gone())place(bmp,timeline);});
                }catch(Exception ignored){/* The numeric preview remains usable. */}
            });
        };
        main.postDelayed(delayed,145);
    }
    Bitmap extract(String url,long t)throws Exception{
        MediaMetadataRetriever r=new MediaMetadataRetriever();File temp=null;
        try{
            if(url.contains(".m3u8")){
                if(!url.equals(lastUrl)){
                    HlsPlaylist p=MediaFiles.playlist(Uri.parse(url));
                    if(p instanceof HlsMultivariantPlaylist master){
                        int k=MediaFiles.pick(master,-1);if(k<0)return null;
                        p=MediaFiles.playlist(master.variants.get(k).url);
                    }
                    if(!(p instanceof HlsMediaPlaylist media)||!media.hasEndTag)return null;
                    list=media;lastUrl=url;
                }
                HlsMediaPlaylist.Segment segment=null;
                for(var s:list.segments){if(s.relativeStartTimeUs>t*1000)break;segment=s;}
                if(segment==null||segment.drmInitData!=null||segment.fullSegmentEncryptionKeyUri!=null||
                    segment.initializationSegment!=null||segment.byteRangeLength>=0||segment.hasGapTag)return null;
                byte[] data=MediaFiles.bytes(MediaFiles.source(),MediaFiles.resolve(list,segment),4*1024*1024);
                temp=File.createTempFile("preview",".ts",w.getCacheDir());
                try(FileOutputStream out=new FileOutputStream(temp)){out.write(data);}
                r.setDataSource(temp.getPath());
                t=Math.max(0,t-segment.relativeStartTimeUs/1000);
            }else r.setDataSource(url,new HashMap<>());
            if(Thread.currentThread().isInterrupted())return null;
            if(Build.VERSION.SDK_INT>=27)return r.getScaledFrameAtTime(t*1000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,320,180);
            Bitmap full=r.getFrameAtTime(t*1000,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            return full==null?null:Bitmap.createScaledBitmap(full,320,180,true);
        }finally{try{r.release();}finally{if(temp!=null)temp.delete();}}
    }
}
