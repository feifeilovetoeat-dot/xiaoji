package cn.xiaoji.cinema;

import android.app.AlertDialog;import android.app.Notification;import android.app.PendingIntent;
import android.content.*;
import android.net.Uri;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.cache.*;
import androidx.media3.exoplayer.offline.*;
import androidx.media3.exoplayer.scheduler.*;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Executors;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class Offline extends DownloadService {
    static SimpleCache cache;
    static DownloadManager manager;
    public Offline(){super(101,1000,"offline",R.string.downloads,0);}
    static synchronized DownloadManager manager(Context context){
        if(manager==null){
            Context app=context.getApplicationContext();
            StandaloneDatabaseProvider db=new StandaloneDatabaseProvider(app);
            cache=new SimpleCache(new File(app.getFilesDir(),"media"),new NoOpCacheEvictor(),db);
            manager=new DownloadManager(app,db,cache,new DefaultHttpDataSource.Factory(),Executors.newFixedThreadPool(3));
            manager.setMaxParallelDownloads(1);
            manager.setRequirements(new Requirements(Requirements.NETWORK_UNMETERED|Requirements.DEVICE_STORAGE_NOT_LOW));
        }
        return manager;
    }
    static DefaultMediaSourceFactory local(Context c){
        manager(c);
        // No upstream or writes when playing a saved copy.
        return new DefaultMediaSourceFactory(new CacheDataSource.Factory().setCache(cache)
            .setCacheWriteDataSinkFactory(null).setUpstreamDataSourceFactory(null));
    }
    static void saveEpisode(Watch w,Movie m,int n){
        Episode ep=m.episodes.get(n);
        String id=m.source+"-"+m.id+"-"+n+"-"+m.key();
        String label=m.title+"  ·  "+ep.name+"  ·  "+Sources.all.get(m.source).name;
        new AlertDialog.Builder(w).setTitle("缓存当前集").setMessage(label+"\n\n仅在非计费网络下载。将保存此集可用的全部清晰度，可能占用较多空间。请仅缓存已获授权的内容。")
            .setNegativeButton("取消",null).setPositiveButton("开始缓存",(d,i)->{
                try{
                    DownloadRequest request=new DownloadRequest.Builder(id,Uri.parse(ep.url))
                        .setMimeType(ep.url.contains(".m3u8")?"application/x-mpegURL":"video/mp4")
                        .setData(label.getBytes(StandardCharsets.UTF_8)).build();
                    sendAddDownload(w,Offline.class,request,true);
                    w.toast("已加入「我的 → 离线缓存」");
                }catch(RuntimeException e){w.toast("当前无法缓存，请检查网络和存储空间");}
            }).show();
    }
    @Override protected DownloadManager getDownloadManager(){return manager(this);}
    @Override protected Scheduler getScheduler(){return null;}
    @Override protected Notification getForegroundNotification(List<Download> tasks,int unmet){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,Downloads.class),PendingIntent.FLAG_IMMUTABLE);
        return new DownloadNotificationHelper(this,"offline").buildProgressNotification(this,
            android.R.drawable.stat_sys_download,open,"小集影视",tasks,unmet);
    }
}
