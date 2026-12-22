package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.widget.*;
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
    int idx;
    volatile int serial;
    final Choice choice=new Choice(this);
    final Cast cast=new Cast(this);
    Touch touch;
    boolean ready,offline,inPip,ending,pendingIntro;
    TextView technical,primary;
    View expand,backButton,castButton;
    androidx.media3.exoplayer.offline.DownloadRequest download;
    final Runnable skipping=new Runnable(){
        public void run(){
            if(player==null)return;
            long d=player.getDuration(),t=player.getCurrentPosition();
            long end=skip("end")*1000L;
            if(!offline&&started&&player.isPlaying()&&!ending&&end>0&&d>end+skip("intro")*1000L&&d-t<=end){
                ending=true;
                if(idx+1<current.episodes.size())play(idx+1,0,true);
                else {player.pause();player.seekTo(0);toast("已跳过片尾");}
            }
            main.postDelayed(this,600);
        }
    };
    long startAt;
    boolean full,started,failed;
    int selectedSource;
    ExoPlayer player;
    PlayerView video;
    SideFill fill;
    TextView fillButton;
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
        download=getIntent().getParcelableExtra("cached");
        boolean demo=BuildConfig.BUILD_TYPE.equals("edge")&&getIntent().getBooleanExtra("edgeDemo",false);
        offline=demo||download!=null;
        if(!offline){
            try{
                original=new Movie(new JSONObject(getIntent().getStringExtra("movie")));
                current=original;idx=episode(original);startAt=pos(original,idx);
                for(Movie m:picks)if(m.key().equals(original.key()))copies.put(m.source,m);
                copies.put(original.source,original);
                JSONArray refs=new JSONArray(getIntent().getStringExtra("refs")==null?"[]":getIntent().getStringExtra("refs"));
                for(int i=0;i<refs.length();i++){
                    Movie m=new Movie(refs.getJSONObject(i));copies.put(m.source,m);
                }
            }catch(Exception e){finish();return;}
        }
        page=col();add(root,page,W,W);
        video=new PlayerView(this);video.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        video.setControllerAutoShow(false);
        video.setControllerShowTimeoutMs(3000);
        video.setControllerHideOnTouch(true);
        fill=new SideFill(video);
        frame=new FrameLayout(this);frame.setBackgroundColor(0xff000000);
        add(frame,video,W,W);add(page,frame,W,width()*9/16);
        state=text("",14,W,true);pad(state,13,9);state.setBackground(rounded(0xca202025,10));state.setGravity(Gravity.CENTER);
        layer(frame,state,H,H,Gravity.CENTER,0,0);click(state,()->{if(failed){if(offline){player.prepare();player.play();}else choice.select(selectedSource);}});
        backButton=icon(5,W,23,"返回",this::back);backButton.setBackground(rounded(0x66000000,24));
        layer(frame,backButton,40,40,Gravity.LEFT|Gravity.TOP,7,7);
        expand=icon(8,W,21,"切换全屏",this::fullscreen);expand.setBackground(rounded(0x66000000,24));
        layer(frame,expand,40,40,Gravity.RIGHT|Gravity.TOP,7,7);
        scroll=new ScrollView(this);info=col();pad(info,17,15);add(scroll,info,W,H);add(page,scroll,W,W);
        if(!offline){
            castButton=icon(11,W,22,"投屏",cast::open);
            castButton.setBackground(rounded(0x66000000,24));
            layer(frame,castButton,40,40,Gravity.RIGHT|Gravity.TOP,53,7);
        }
        ExoPlayer.Builder builder=new ExoPlayer.Builder(this);
        fillButton=button("",0xaa15151a,W,this::toggleFill);
        layer(frame,fillButton,H,36,Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,9);
        video.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->updateControls());
        updateControls();
        if(download!=null)builder.setMediaSourceFactory(Offline.local(this));
        player=builder.build();
        touch=new Touch(this);
        player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true);
        player.setHandleAudioBecomingNoisy(true);
        video.setPlayer(player);
        player.addListener(new Player.Listener(){
            public void onIsPlayingChanged(boolean playing){fill.setPlaying(playing);video.setKeepScreenOn(playing);if(primary!=null)primary.setText(playing?"Ⅱ  暂停":"▶  播放");}
            public void onRenderedFirstFrame(){
                fill.firstFrame();
                if(!started){
                    started=true;state.setVisibility(View.GONE);
                    if(!offline){choice.record(current.source,-1);choice.failures.clear();save("recent",original,true);persist();}
                    android.util.Log.i("XiaojiPlayer","First frame rendered");
                }
                updateInfo();
            }
            public void onTracksChanged(Tracks tracks){updateInfo();}
            public void onVideoSizeChanged(VideoSize size){updateInfo();}
            public void onPlaybackStateChanged(int s){
                if(s==Player.STATE_READY&&!offline&&pendingIntro){
                    pendingIntro=false;
                    long intro=skip("intro")*1000L;
                    if(player.getDuration()>intro&&player.getCurrentPosition()<intro)player.seekTo(intro);
                }
                if(s==Player.STATE_ENDED&&!offline){
                    persist();if(idx+1<current.episodes.size())play(idx+1,0,true);
                }
            }
            public void onPlayerError(PlaybackException e){
                fill.reset();
                if(offline){error("缓存不完整，请重新缓存");return;}
                if(started){choice.record(selectedSource,1);error("播放中断，点此重试");}
                else fallback("播放失败",player.getPlayWhenReady());
            }
        });
        main.postDelayed(periodically,5000);
        if(offline){
            ready=true;
            if(demo){
                player.setRepeatMode(Player.REPEAT_MODE_ONE);
                player.setMediaItem(MediaItem.fromUri("asset:///edge-preview.mp4"));
            }else player.setMediaItem(download.toMediaItem());
            player.prepare();player.play();
            add(info,text(demo?"画面延伸  ·  循环试播":getIntent().getStringExtra("label"),18,W,true),W,66);
            technical=text("正在读取视频…",13,MUTE,false);add(info,technical,W,H);tools();
            if(demo)video.post(()->{if(!gone()&&!full)fullscreen();});
            return;
        }
        main.postDelayed(skipping,600);
        int first=choice.lock();
        if(first>=0&&!Sources.all.containsKey(first)){choice.lock(-1);first=-1;}
        if(first<0)first=!Sources.all.containsKey(original.source)||pref.contains("first")?Sources.first():original.source;
        load(first,getIntent().getBooleanExtra("auto",false),false);
    }
    void updateInfo(){
        if(technical==null||player==null)return;
        MediaInfo m=new MediaInfo();
        for(Tracks.Group g:player.getCurrentTracks().getGroups())m.add(g.getMediaTrackGroup());
        VideoSize size=player.getVideoSize();
        Format f=player.getVideoFormat();
        String q=size.width>0?"当前 "+MediaInfo.quality(size.width,size.height,f!=null&&MediaInfo.hdr(f)):
            m.width>0?"最高 "+MediaInfo.quality(m.width,m.height,m.hdr):"正在获取画质…";
        technical.setText(q+"\n"+m.details());
    }
    void fallback(String reason,boolean auto){
        choice.record(selectedSource,1);
        choice.failures.add(selectedSource);
        if(choice.lock()<0){
            for(int src:Sources.order())if(!choice.failures.contains(src)){load(src,auto,true);return;}
        }
        error(reason+(choice.lock()>=0?" · 片源已锁定":"")+"，点此重试");
    }
    void error(String message){
        failed=true;ready=false;choice.display();state.setText(message);state.setVisibility(View.VISIBLE);video.hideController();
    }
    void load(int src,boolean auto,boolean fallback){
        if(gone())return;
        selectedSource=src;
        if(started) {persist();startAt=player.getCurrentPosition();}
        fill.reset();
        started=false;failed=false;player.stop();player.clearMediaItems();video.hideController();
        state.setText(fallback?"正在切换备用片源…":"正在加载…");state.setVisibility(View.VISIBLE);
        int token=++serial;ready=false;
        draw(src);
        choice.find(src,m->{
            if(token!=serial||gone())return;
            if(m==null||idx>=m.episodes.size()){fallback(m==null?"未找到可用正片":"该源无对应集数",auto);return;}
            current=m;
            play(idx,startAt,auto&&(showing||inPip));
        });
    }
    void play(int i,long at,boolean auto){
        if(started)persist();
        if(i!=idx){choice.stop();choice.inspected=-1;choice.failures.clear();}
        serial++;ending=false;pendingIntro=true;ready=true;idx=i;started=false;failed=false;startAt=at;
        state.setVisibility(View.GONE);
        fill.reset();
        player.setMediaItem(MediaInfo.item(current.episodes.get(i)),at);
        player.setPlayWhenReady(auto);player.prepare();
        video.hideController();
        draw(current.source);
    }
    void draw(int selected){
        info.removeAllViews();LinearLayout header=row();
        flex(header,text(original.title,22,W,true),H);gap(header,8);
        TextView fav=button(favorite(original)?"✓  已收藏":"＋  收藏",DIM,W,()->{});
        click(fav,()->saveToggle(original,fav));add(header,fav,H,40);add(info,header,W,H);
        add(info,single(current.more(),13,MUTE,false),W,34);
        LinearLayout buttons=row();
        primary=button("▶  "+(startAt>5000?"继续播放":"播放"),RED,W,()->{
            if(!ready){choice.select(selected);return;}
            if(player.isPlaying()){player.pause();return;}
            if(player.getPlaybackState()==Player.STATE_ENDED)player.seekTo(skip("intro")*1000L);
            player.play();video.hideController();
        });
        flex(buttons,primary,44);gap(buttons,9);
        add(buttons,button("倍速",DIM,W,()->new AlertDialog.Builder(this).setTitle("播放速度").setItems(new String[]{"0.75 ×","1.0 ×","1.25 ×","1.5 ×","2.0 ×"},(d,i)->player.setPlaybackSpeed(new float[]{.75f,1,1.25f,1.5f,2}[i])).show()),H,44);
        add(info,buttons,W,H);gap(info,13);
        technical=text(ready?"正在获取画质…":"正在匹配影片…",13,0xffcbcad0,false);
        technical.setLineSpacing(dp(4),1);add(info,technical,W,H);
        tools();
        choice.panel=col();add(info,choice.panel,W,H);choice.display();
        if(ready)updateInfo();
        if(ready&&selected==current.source&&current.episodes.size()>1){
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
    void tools(){
        gap(info,12);LinearLayout bar=row();
        add(bar,button("画质与语言",DIM,W,()->MediaInfo.menu(this)),H,39);gap(bar,7);
        add(bar,button("小窗",DIM,W,this::pip),H,39);gap(bar,7);
        if(!offline){
            add(bar,button("跳片头尾",DIM,W,this::setSkip),H,39);gap(bar,7);
            add(bar,button("缓存",DIM,W,()->{
                if(ready)Offline.saveEpisode(this,current,idx);else toast("请先等待片源加载");
            }),H,39);
        }
        add(info,strip(bar),W,H);gap(info,8);
    }
    int skip(String field){return offline?0:pref.getInt(field+":"+original.key(),0);}
    void setSkip(){
        LinearLayout box=col();pad(box,25,12);
        EditText[] entries={new EditText(this),new EditText(this)};
        String[] keys={"intro","end"};
        for(int i=0;i<2;i++){
            add(box,text(i==0?"片头（秒）":"片尾（秒）",14,MUTE,false),W,30);
            EditText field=entries[i];field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            field.setText(String.valueOf(skip(keys[i])));field.setSelectAllOnFocus(true);add(box,field,W,52);
        }
        add(box,text("仅对本片生效，填 0 关闭。单项最多 600 秒。",13,MUTE,false),W,45);
        new AlertDialog.Builder(this).setTitle("自动跳过").setView(box).setNegativeButton("取消",null)
            .setPositiveButton("保存",(d,n)->{
                android.content.SharedPreferences.Editor e=pref.edit();
                for(int i=0;i<2;i++){
                    try{int value=Integer.parseInt(entries[i].getText().toString());
                        if(value<0||value>600)throw new NumberFormatException();
                        e.putInt(keys[i]+":"+original.key(),value);
                    }catch(Exception error){toast("请输入 0 到 600 秒");return;}
                }
                e.apply();ending=false;
                if(ready&&player.getDuration()>skip("intro")*1000L&&player.getCurrentPosition()<skip("intro")*1000L)player.seekTo(skip("intro")*1000L);
                toast("已保存本片设置");
            }).show();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){return touch!=null&&touch.handle(event)||super.dispatchTouchEvent(event);}
    void cancelTouch(MotionEvent event){super.dispatchTouchEvent(event);}
    void pip(){
        if(!getPackageManager().hasSystemFeature("android.software.picture_in_picture")){toast("此设备不支持画中画");return;}
        if(!ready){toast("请先加载影片");return;}
        try{
            inPip=true;player.play();
            inPip=enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder()
                .setAspectRatio(new android.util.Rational(16,9)).build());
        }catch(RuntimeException e){inPip=false;}
        if(!inPip)toast("请在系统设置中允许小集影视使用画中画");
    }
    @Override public void onPictureInPictureModeChanged(boolean pip,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(pip,config);
        inPip=pip;
        if(video==null)return;
        video.setUseController(!pip);
        video.hideController();
        scroll.setVisibility(pip||full?View.GONE:View.VISIBLE);
        frame.getLayoutParams().height=pip||full?W:dp(config.smallestScreenWidthDp*9/16);frame.requestLayout();
        refreshPlayerInsets();
    }
    boolean fillEnabled(){return pref.getBoolean("sideFill",true);}
    void toggleFill(){
        pref.edit().putBoolean("sideFill",!fillEnabled()).apply();
        updateFill();
        if(!full)toast(fillEnabled()?"已开启全屏画面延伸":"已关闭全屏画面延伸");
    }
    void updateControls(){
        boolean visible=!inPip&&video.isControllerFullyVisible();
        int state=visible?View.VISIBLE:View.GONE;
        backButton.setVisibility(state);
        expand.setVisibility(state);
        if(castButton!=null)castButton.setVisibility(state);
        if(fillButton!=null){
            fillButton.setText(fillEnabled()?"延伸 · 开":"延伸 · 关");
            fillButton.setVisibility(visible&&full?View.VISIBLE:View.GONE);
        }
    }
    void updateFill(){
        fill.setActive(full&&!inPip&&showing&&fillEnabled());
        updateControls();
    }
    void refreshPlayerInsets(){
        updateFill();
        // Rotation reuses this activity. Drop portrait padding before the next layout.
        if(!insets())root.setPadding(0,0,0,0);
        root.requestApplyInsets();
    }
    @Override boolean insets(){return !inPip&&!full;}
    void persist(){
        if(offline||!started||player==null)return;
        long t=player.getCurrentPosition(),d=player.getDuration();
        if(d>0&&d-t<3500)t=0;
        pref.edit().putLong("time:"+original.key()+idx,t).putInt("ep:"+original.key(),idx)
            .putInt("progress:"+original.key(),d>0?(int)(t*100/d):0).apply();
    }
    void fullscreen(){
        full=!full;
        video.hideController();
        refreshPlayerInsets();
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
    @Override protected void onResume(){
        super.onResume();
        if(fill!=null)updateFill();
    }
    @Override protected void onPause(){
        if(fill!=null)fill.setActive(false);
        if(touch!=null)touch.reset();
        if(player!=null){persist();if(!inPip&&!isInPictureInPictureMode())player.pause();}
        super.onPause();
    }
    @Override protected void onStop(){if(player!=null)player.pause();super.onStop();}
    @Override protected void onDestroy(){
        serial++;choice.stop();cast.cancel();main.removeCallbacks(skipping);main.removeCallbacks(periodically);
        if(fill!=null)fill.release();
        if(player!=null){video.setPlayer(null);player.release();player=null;}
        super.onDestroy();
    }
}
