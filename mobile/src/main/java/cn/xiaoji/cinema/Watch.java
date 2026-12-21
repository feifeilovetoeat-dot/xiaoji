package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.widget.*;
import android.net.Uri;
import android.content.pm.ActivityInfo;
import android.app.AlertDialog;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class Watch extends Screen {
    Movie original,current;
    int idx,serial;
    long startAt;
    boolean full,started,trying,failed;
    int selectedSource;
    ExoPlayer player;
    PlayerView video;
    FrameLayout frame;
    LinearLayout page,info;
    ScrollView scroll;
    TextView state;
    final Map<Integer,Movie> copies=new HashMap<>();
    final Runnable periodically=new Runnable(){public void run(){
        if(player!=null){persist();main.postDelayed(this,5000);}
    }};
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        try {original=new Movie(new JSONObject(getIntent().getStringExtra("movie")));}
        catch(Exception e){finish();return;}
        current=original;idx=episode(original);startAt=pos(original,idx);
        for(Movie m:picks)if(m.title.equals(original.title))copies.put(m.source,m);
        copies.put(original.source,original);
        page=col();add(root,page,W,W);
        video=new PlayerView(this);video.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        frame=new FrameLayout(this);frame.setBackgroundColor(0xff000000);
        add(frame,video,W,W);add(page,frame,W,width()*9/16);
        state=text("",14,W,true);pad(state,13,9);state.setBackground(rounded(0xca202025,10));state.setGravity(Gravity.CENTER);
        layer(frame,state,H,H,Gravity.CENTER,0,0);click(state,()->{if(failed)load(selectedSource,true,false);});
        View back=icon(5,W,23,"返回",this::back);back.setBackground(rounded(0x66000000,24));
        layer(frame,back,40,40,Gravity.LEFT|Gravity.TOP,7,7);
        View expand=icon(8,W,21,"切换全屏",this::fullscreen);expand.setBackground(rounded(0x66000000,24));
        layer(frame,expand,40,40,Gravity.RIGHT|Gravity.TOP,7,7);
        scroll=new ScrollView(this);info=col();pad(info,17,15);add(scroll,info,W,H);add(page,scroll,W,W);
        player=new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true);
        player.setHandleAudioBecomingNoisy(true);
        video.setPlayer(player);
        player.addListener(new Player.Listener(){
            public void onIsPlayingChanged(boolean playing){video.setKeepScreenOn(playing);}
            public void onRenderedFirstFrame(){
                if(!started){
                    started=true;trying=false;save("recent",original,true);persist();
                    android.util.Log.i("XiaojiPlayer","First frame rendered");
                }
            }
            public void onPlaybackStateChanged(int s){
                if(s==Player.STATE_ENDED){
                    persist();
                    if(idx+1<current.episodes.size())play(idx+1,0,true);
                }
            }
            public void onPlayerError(PlaybackException error){
                android.util.Log.w("XiaojiPlayer",error.getErrorCodeName());
                if(!started&&!trying){trying=true;load(Sources.next(current.source),player.getPlayWhenReady(),true);}
                else error("播放失败，点此重试或切换片源");
            }
        });
        main.postDelayed(periodically,5000);
        load(!Sources.all.containsKey(original.source)||Sources.first()>=2?Sources.first():original.source,getIntent().getBooleanExtra("auto",false),false);
    }
    void error(String message){
        failed=true;state.setText(message);state.setVisibility(View.VISIBLE);video.hideController();
    }
    void load(int src,boolean auto,boolean fallback){
        if(gone())return;
        selectedSource=src;
        if(started) {persist();startAt=player.getCurrentPosition();}
        started=false;trying=fallback;failed=false;player.stop();player.clearMediaItems();video.hideController();
        state.setText(fallback?"正在切换备用片源…":"正在加载…");state.setVisibility(View.VISIBLE);
        int token=++serial;
        Movie hit=copies.get(src);
        if(hit!=null)current=hit;
        draw(src);
        String query=hit!=null?"ids="+Uri.encode(hit.id):search(original.title);
        request(src,query,rows->{
            if(token!=serial||gone())return;
            Movie found=null;
            if(rows!=null)for(Movie m:rows){
                if(!m.episodes.isEmpty()&&(hit!=null?hit.id.equals(m.id):m.title.equals(original.title))){
                    if(found==null||m.year.equals(original.year))found=m;
                }
            }
            if(found==null){
                if(!fallback&&(src==original.source||src==Sources.first())){load(Sources.next(src),auto,true);return;}
                error(rows==null?"连接失败，点此重试":"该源暂无同名正片，请换源");return;
            }
            current=found;copies.put(src,found);
            if(idx>=found.episodes.size()){idx=0;startAt=0;}
            play(idx,startAt,auto&&showing);
        });
    }
    void play(int i,long at,boolean auto){
        if(started)persist();
        idx=i;started=false;failed=false;startAt=at;
        Episode ep=current.episodes.get(idx);
        state.setVisibility(View.GONE);
        MediaItem.Builder b=new MediaItem.Builder().setUri(ep.url);
        if(ep.url.contains(".m3u8"))b.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(b.build(),at);
        player.setPlayWhenReady(auto);player.prepare();
        if(!auto)video.showController();else video.hideController();
        draw(current.source);
    }
    void draw(int selected){
        info.removeAllViews();LinearLayout header=row();
        flex(header,text(original.title,22,W,true),H);gap(header,8);
        TextView fav=button(favorite(original)?"✓  已收藏":"＋  收藏",DIM,W,()->{});
        click(fav,()->saveToggle(original,fav));add(header,fav,H,40);add(info,header,W,H);
        add(info,single(current.more(),13,MUTE,false),W,34);
        LinearLayout buttons=row();
        TextView primary=button("▶  "+(startAt>5000?"继续播放":"播放"),RED,W,()->{
            if(failed||current.episodes.isEmpty()){load(selected,true,false);return;}
            if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(0);
            player.play();video.hideController();
        });
        flex(buttons,primary,44);gap(buttons,9);
        add(buttons,button("倍速",DIM,W,()->new AlertDialog.Builder(this).setTitle("播放速度").setItems(new String[]{"0.75 ×","1.0 ×","1.25 ×","1.5 ×","2.0 ×"},(d,i)->player.setPlaybackSpeed(new float[]{.75f,1,1.25f,1.5f,2}[i])).show()),H,44);
        add(info,buttons,W,H);gap(info,13);
        LinearLayout sources=row();add(sources,text("片源",16,W,true),48,42);
        for(int i:Sources.order()){
            int src=i;gap(sources,8);
            add(sources,button(Sources.all.get(i).name,i==selected?0xff481820:DIM,i==selected?0xffff6979:W,()->load(src,true,false)),H,38);
        }
        add(info,strip(sources),W,H);
        if(selected==current.source&&current.episodes.size()>1){
            gap(info,14);LinearLayout head=row();
            flex(head,single("选集   ·   "+current.episodes.get(idx).name,16,W,true),40);
            add(head,button("共 "+current.episodes.size()+" 集  ›",0,MUTE,()->{
                String[] labels=new String[current.episodes.size()];
                for(int n=0;n<labels.length;n++)labels[n]=current.episodes.get(n).name;
                new AlertDialog.Builder(this).setTitle("选集").setSingleChoiceItems(labels,idx,(d,n)->{d.dismiss();play(n,pos(original,n),true);}).show();
            }),H,40);add(info,head,W,H);
            LinearLayout eps=row();
            for(int n=0;n<current.episodes.size();n++){
                int j=n;add(eps,button(String.valueOf(j+1),j==idx?RED:DIM,W,()->play(j,pos(original,j),true)),56,40);gap(eps,8);
            }
            HorizontalScrollView picker=strip(eps);add(info,picker,W,H);
            picker.post(()->picker.scrollTo(dp(Math.max(0,64*idx-80)),0));
        }
        if(!current.desc.isEmpty()){
            gap(info,15);add(info,text("剧情简介",17,W,true),W,38);
            TextView plot=text(current.desc,14,0xffc8c8cc,false);plot.setLineSpacing(dp(5),1);add(info,plot,W,H);
        }
        if(!current.actors.isEmpty()){gap(info,12);add(info,text("主演    "+current.actors,13,MUTE,false),W,H);}
        gap(info,28);
    }
    void persist(){
        if(!started||player==null)return;
        long t=player.getCurrentPosition(),d=player.getDuration();
        if(d>0&&d-t<3500)t=0;
        pref.edit().putLong("time:"+original.key()+idx,t).putInt("ep:"+original.key(),idx)
            .putInt("progress:"+original.key(),d>0?(int)(t*100/d):0).apply();
    }
    void fullscreen(){
        full=!full;
        scroll.setVisibility(full?View.GONE:View.VISIBLE);
        frame.getLayoutParams().height=full?W:dp(getResources().getConfiguration().smallestScreenWidthDp*9/16);frame.requestLayout();
        setRequestedOrientation(full?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController ctrl=getWindow().getInsetsController();
            ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if(full)ctrl.hide(WindowInsets.Type.systemBars());else ctrl.show(WindowInsets.Type.systemBars());
        }else getWindow().getDecorView().setSystemUiVisibility(full?5894:1792);
    }
    @Override void back(){if(full)fullscreen();else finish();}
    @Override protected void onPause(){if(player!=null){persist();player.pause();}super.onPause();}
    @Override protected void onDestroy(){
        serial++;main.removeCallbacks(periodically);
        if(player!=null){video.setPlayer(null);player.release();player=null;}
        super.onDestroy();
    }
}
