package cn.xiaoji.cinema;

import android.content.Intent;
import android.os.Bundle;
import android.widget.*;import android.view.*;
import androidx.media3.exoplayer.offline.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class Downloads extends Screen {
    LinearLayout rows;
    int generation;
    final Map<String,TextView> captions=new HashMap<>();
    final Map<String,ProgressBar> meters=new HashMap<>();
    List<String> layout=new ArrayList<>();
    final Map<String,long[]> samples=new HashMap<>();
    String speed(Download d){
        long now=android.os.SystemClock.elapsedRealtime(),size=d.getBytesDownloaded();
        long[] last=samples.put(d.request.id,new long[]{now,size});
        if(last==null||now<=last[0]||last[1]>=size)return "";
        long rate=(size-last[1])*1000/(now-last[0]);
        if(rate<=0)return "";
        float pct=d.getPercentDownloaded();
        return "\n"+Batch.bytes(this,rate)+"/秒"+(pct>0&&pct<100?" · 剩余约 "+clock((long)((100-pct)/pct*size/rate*1000)):"");
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout page=col();pad(page,16,8);add(root,page,W,W);
        LinearLayout head=row();add(head,icon(5,W,21,"返回",this::finish),42,54);
        flex(head,text("离线缓存",21,W,true),54);add(page,head,W,H);
        add(page,text("仅非计费网络下载  ·  点击已完成的影片离线观看",13,MUTE,false),W,40);
        Switch clear=new Switch(this);clear.setText("看完缓存后自动删除");clear.setTextColor(MUTE);
        clear.setTrackTintList(new android.content.res.ColorStateList(
            new int[][]{{android.R.attr.state_checked},{}},new int[]{RED,0xff716863}));
        clear.setThumbTintList(android.content.res.ColorStateList.valueOf(W));
        clear.setChecked(Library.pref.getBoolean("cleanOffline",false));
        clear.setOnCheckedChangeListener((v,on)->Library.pref.edit().putBoolean("cleanOffline",on).apply());
        add(page,clear,W,42);
        ScrollView sc=new ScrollView(this);rows=col();add(sc,rows,W,H);add(page,sc,W,W);
    }
    @Override protected void onResume(){super.onResume();refresh(++generation);}
    @Override protected void onPause(){generation++;super.onPause();}
    void refresh(int token){
        if(gone()||token!=generation)return;
        DownloadManager manager=Offline.manager(this);
        Map<String,Download> active=new HashMap<>();
        for(Download d:manager.getCurrentDownloads())active.put(d.request.id,d);
        pool.execute(()->{
            List<Download> tasks=new ArrayList<>();
            try(DownloadCursor cursor=manager.getDownloadIndex().getDownloads()){
                while(cursor.moveToNext()){
                    Download item=cursor.getDownload();
                    tasks.add(active.getOrDefault(item.request.id,item));
                }
            }catch(Exception e){main.post(()->{if(!gone())toast("无法读取缓存");});return;}
            main.post(()->{
                if(gone()||token!=generation)return;
                List<String> next=new ArrayList<>();
                for(Download d:tasks)next.add(d.request.id+"#"+d.state+"#"+d.stopReason);
                boolean rebuild=rows.getChildCount()==0||!next.equals(layout);
                if(rebuild){
                    layout=next;captions.clear();meters.clear();rows.removeAllViews();
                    samples.keySet().retainAll(active.keySet());
                }
                if(rebuild&&tasks.isEmpty())add(rows,text("暂无缓存，请在影片详情里选择「缓存」。",15,MUTE,false),W,68);
                for(Download item:tasks){
                    if(rebuild)render(item);
                    refreshRow(item);
                }
                main.postDelayed(()->refresh(token),1400);
            });
        });
    }
    void refreshRow(Download d){
        boolean ok=d.state==Download.STATE_COMPLETED,failed=d.state==Download.STATE_FAILED;
        String status=ok?"已完成":failed?"失败 · 点击重试":d.state==Download.STATE_DOWNLOADING?"正在缓存":
            d.state==Download.STATE_REMOVING?"正在删除":"等待网络、空间或队列";
        boolean paused=d.stopReason!=0;
        if(paused)status="已暂停";
        if(d.state==Download.STATE_DOWNLOADING)status+=speed(d);
        float pct=d.getPercentDownloaded();
        TextView caption=captions.get(d.request.id);
        String summary=status+"  "+(pct>=0&&!ok?(int)pct+"%  ":"")+android.text.format.Formatter.formatFileSize(this,d.getBytesDownloaded());
        if(!summary.contentEquals(caption.getText()))caption.setText(summary);
        ProgressBar bar=meters.get(d.request.id);
        if(bar!=null){bar.setIndeterminate(pct<0&&!paused);bar.setProgress((int)Math.max(0,pct*10),Motion.enabled());}
    }
    void render(Download d){
        String name=new String(d.request.data,StandardCharsets.UTF_8);
        boolean ok=d.state==Download.STATE_COMPLETED,failed=d.state==Download.STATE_FAILED,paused=d.stopReason!=0;
        LinearLayout row=row(),label=col();pad(row,4,10);
        add(label,single(name,15,W,true),W,28);
        TextView caption=text("",13,MUTE,false);captions.put(d.request.id,caption);add(label,caption,W,H);
        if(!ok&&!failed){
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
            bar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(RED));
            meters.put(d.request.id,bar);gap(label,5);add(label,bar,W,6);
        }
        flex(row,label,H);
        click(label,()->{
            Motion.tick(label);
            if(ok)launch(new Intent(this,Watch.class).putExtra("cached",d.request).putExtra("label",name));
            else if(failed)DownloadService.sendAddDownload(this,Offline.class,d.request,true);
            else if(d.state!=Download.STATE_REMOVING)DownloadService.sendSetStopReason(this,Offline.class,d.request.id,paused?0:1,true);
        });
        if(!ok&&!failed&&d.state!=Download.STATE_REMOVING){
            TextView pause=button(paused?"继续":"暂停",0,W,label::performClick);pad(pause,5,0);add(row,pause,H,46);
        }
        add(row,button("删除",0,RED,()->confirm("删除缓存",name+"\n本地缓存将被删除，未完成的下载也会取消。","删除",true,
            ()->DownloadService.sendRemoveDownload(this,Offline.class,d.request.id,true))),H,46);
        add(rows,row,W,H);gap(rows,10);
    }
}
