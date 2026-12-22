package cn.xiaoji.cinema;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import androidx.media3.exoplayer.offline.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class Downloads extends Screen {
    LinearLayout rows;
    int generation;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout page=col();pad(page,16,8);add(root,page,W,W);
        LinearLayout head=row();add(head,icon(5,W,21,"返回",this::finish),42,54);
        flex(head,text("离线缓存",21,W,true),54);add(page,head,W,H);
        add(page,text("仅非计费网络下载  ·  点击已完成的影片离线观看",13,MUTE,false),W,40);
        ScrollView sc=new ScrollView(this);rows=col();add(sc,rows,W,H);add(page,sc,W,W);
    }
    @Override protected void onResume(){super.onResume();refresh(++generation);}
    @Override protected void onPause(){generation++;super.onPause();}
    void refresh(int token){
        if(gone()||token!=generation)return;
        DownloadManager manager=Offline.manager(this);
        List<Download> active=new ArrayList<>(manager.getCurrentDownloads());
        pool.execute(()->{
            List<Download> tasks=new ArrayList<>();
            try(DownloadCursor cursor=manager.getDownloadIndex().getDownloads()){
                while(cursor.moveToNext()){
                    Download item=cursor.getDownload();
                    for(Download live:active)if(live.request.id.equals(item.request.id))item=live;
                    tasks.add(item);
                }
            }catch(Exception e){main.post(()->{if(!gone())toast("无法读取缓存");});return;}
            main.post(()->{
                if(gone()||token!=generation)return;
                rows.removeAllViews();
                if(tasks.isEmpty())add(rows,text("暂无缓存，请在影片详情里选择「缓存」。",15,MUTE,false),W,68);
                for(Download item:tasks)render(item);
                main.postDelayed(()->refresh(token),1400);
            });
        });
    }
    void render(Download d){
        String name=new String(d.request.data,StandardCharsets.UTF_8);
        boolean ok=d.state==Download.STATE_COMPLETED,failed=d.state==Download.STATE_FAILED;
        String status=ok?"已完成":failed?"失败 · 点击重试":d.state==Download.STATE_DOWNLOADING?"正在缓存":
            d.state==Download.STATE_REMOVING?"正在删除":"等待网络、空间或队列";
        LinearLayout row=row(),label=col();pad(row,10,10);row.setBackground(rounded(DIM,12));
        add(label,single(name,15,W,true),W,28);
        float pct=d.getPercentDownloaded();
        add(label,single(status+"  "+(pct>=0&&!ok?(int)pct+"%  ":"")+android.text.format.Formatter.formatFileSize(this,d.getBytesDownloaded()),13,MUTE,false),W,26);
        flex(row,label,H);
        click(label,()->{
            if(ok)startActivity(new Intent(this,Watch.class).putExtra("cached",d.request).putExtra("label",name));
            else if(failed)DownloadService.sendAddDownload(this,Offline.class,d.request,true);
            else DownloadService.sendResumeDownloads(this,Offline.class,true);
        });
        add(row,button("删除",0,RED,()->new AlertDialog.Builder(this).setMessage("删除缓存并取消任务？\n"+name)
            .setNegativeButton("取消",null).setPositiveButton("删除",(a,b)->DownloadService.sendRemoveDownload(this,Offline.class,d.request.id,true)).show()),H,46);
        add(rows,row,W,H);gap(rows,10);
    }
}
