package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.pm.ActivityInfo;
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
    TextView technical,primary,qualityButton,filmTitle,rateButton;
    LinearLayout fullBar;
    TextView elapsed,systemInfo;
    void updateClock(){
        if(fullBar.getVisibility()!=View.VISIBLE||player==null)return;
        long d=player.getDuration();
        elapsed.setText(clock(player.getCurrentPosition())+" / "+(d>0?clock(d):"--:--"));
        int power=getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        systemInfo.setText(android.text.format.DateFormat.format("HH:mm",System.currentTimeMillis())+
            (power>=0&&power<=100?"    电量 "+power+"%":""));
    }
    View topShade;
    Frames thumbnails;
    View expand,backButton,castButton;
    androidx.media3.exoplayer.offline.DownloadRequest download;
    final Runnable skipping=new Runnable(){
        public void run(){
            if(player==null)return;
            long d=player.getDuration(),t=player.getCurrentPosition();
            updateClock();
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
    boolean full,started,failed,tracking,chrome,expanded;
    ImageView poster;
    void poster(){
        if(offline||poster==null||original.pic.isEmpty())return;
        poster.animate().cancel();poster.setAlpha(1f);poster.setVisibility(View.VISIBLE);
    }
    void frameReady(){
        if(poster==null||!poster.isShown())return;
        if(!Motion.enabled()){poster.setVisibility(View.GONE);return;}
        poster.animate().alpha(0f).setDuration(190).setInterpolator(Motion.OUT)
            .withEndAction(()->poster.setVisibility(View.GONE)).start();
    }
    int selectedSource;
    ExoPlayer player;
    PlayerView video;
    SideFill fill;
    TextView fillButton,lockButton;
    View touchShield;
    boolean locked;
    private final Runnable hideUnlock=()->{
        if(locked)lockButton.setVisibility(View.GONE);
    };
    FrameLayout frame;
    LinearLayout page,info;
    ScrollView scroll;
    TextView state;
    final Map<Integer,Movie> copies=new HashMap<>();
    final Runnable periodically=new Runnable(){public void run(){
        if(player!=null){persist();cast.refresh();main.postDelayed(this,5000);}
    }};
    void recordViewing(){
        if(offline||tracking||!started||cast.remote!=null||!player.getPlayWhenReady())return;
        tracking=true;
        save("recent",original,true);persist();
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        download=getIntent().getParcelableExtra("cached");
        boolean demo=BuildConfig.BUILD_TYPE.equals("edge")&&getIntent().getBooleanExtra("edgeDemo",false);
        offline=demo||download!=null;
        if(!offline){
            try{
                original=new Movie(new JSONObject(getIntent().getStringExtra("movie")));
                current=original;idx=getIntent().getIntExtra("episode",episode(original));startAt=History.resume(original,idx);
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
        if(!offline&&!original.pic.isEmpty()){
            poster=new ImageView(this);picture(poster,original.pic);
            poster.setColorFilter(0x50000000);add(frame,poster,W,W);
            poster.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        state=text("",14,W,true);pad(state,13,9);state.setBackground(rounded(0xca202025,10));state.setGravity(Gravity.CENTER);
        layer(frame,state,H,H,Gravity.CENTER,0,0);click(state,()->{if(failed){if(offline){player.prepare();player.play();}else choice.select(selectedSource);}});
        topShade=fade(0xbd000000,0);layer(frame,topShade,W,88,Gravity.TOP,0,0);
        filmTitle=single("",15,W,true);layer(frame,filmTitle,H,48,Gravity.TOP|Gravity.LEFT,122,3);
        systemInfo=single("",13,W,true);layer(frame,systemInfo,H,48,Gravity.TOP|Gravity.RIGHT,106,3);
        backButton=icon(5,W,23,"返回",this::back);backButton.setBackground(rounded(0x66000000,24));
        layer(frame,backButton,40,40,Gravity.LEFT|Gravity.TOP,7,7);
        expand=icon(8,W,21,"切换全屏",this::fullscreen);expand.setBackground(rounded(0x66000000,24));
        layer(frame,expand,40,40,Gravity.RIGHT|Gravity.TOP,7,7);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);info=col();pad(info,18,16);add(scroll,info,W,H);add(page,scroll,W,W);
        if(!offline){
            castButton=icon(11,W,22,"投屏",cast::open);
            castButton.setBackground(rounded(0x66000000,24));
            layer(frame,castButton,40,40,Gravity.RIGHT|Gravity.TOP,53,7);
        }
        ExoPlayer.Builder builder=new ExoPlayer.Builder(this).setSeekBackIncrementMs(10000).setSeekForwardIncrementMs(10000);
        fillButton=button("",0xaa15151a,W,this::toggleFill);
        layer(frame,fillButton,H,36,Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,9);
        // Cover the player while locked. Only the unlock button sits above the shield.
        touchShield=new View(this);
        touchShield.setContentDescription("轻点显示解锁按钮");
        click(touchShield,this::revealUnlock);
        touchShield.setVisibility(View.GONE);
        add(frame,touchShield,W,W);
        lockButton=button("锁定",0xcc15151a,W,()->setLocked(!locked));
        layer(frame,lockButton,H,42,Gravity.TOP|Gravity.LEFT,56,6);
        fullBar=row();fullBar.setBackground(fade(0x45000000,0xcf000000).getBackground());
        fullBar.setClickable(true);pad(fullBar,12,0);
        elapsed=single("",12,W,true);add(fullBar,elapsed,H,W);
        rateButton=button("1.0×",0,W,this::rateMenu);qualityButton=button("画质",0,0xffffd69a,()->MediaInfo.choose(this,C.TRACK_TYPE_VIDEO));
        flex(fullBar,rateButton,W);flex(fullBar,qualityButton,W);
        flex(fullBar,button("音轨与字幕",0,W,()->MediaInfo.menu(this)),W);
        if(!offline){
            flex(fullBar,button("片源",0,W,choice::open),W);
            flex(fullBar,button("选集",0,W,()->{if(ready)new Episodes(this).open();}),W);
        }
        for(int n=1;n<fullBar.getChildCount();n++)pad(fullBar.getChildAt(n),2,0);
        layer(frame,fullBar,W,49,Gravity.BOTTOM,0,0);
        video.setControllerVisibilityListener((PlayerView.ControllerVisibilityListener)visibility->updateControls());
        updateControls();
        if(download!=null)builder.setMediaSourceFactory(Offline.local(this));
        player=builder.build();
        thumbnails=new Frames(this);
        touch=new Touch(this);
        androidx.media3.ui.DefaultTimeBar seek=video.findViewById(androidx.media3.ui.R.id.exo_progress);
        if(seek!=null){
            seek.setPlayedColor(RED);seek.setBufferedColor(0x99ffffff);seek.setScrubberColor(W);
            seek.addListener(thumbnails);
        }
        if(!offline)player.setPlaybackSpeed(History.rate(original));
        rateButton.setText(player.getPlaybackParameters().speed+"×");
        player.setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT,true);
        player.setHandleAudioBecomingNoisy(true);
        video.setPlayer(player);
        for(int id:new int[]{androidx.media3.ui.R.id.exo_play_pause,androidx.media3.ui.R.id.exo_rew_with_amount,androidx.media3.ui.R.id.exo_ffwd_with_amount}){
            View target=video.findViewById(id);if(target!=null)Motion.press(target);
        }
        player.addListener(new Player.Listener(){
            public void onIsPlayingChanged(boolean playing){
                fill.setPlaying(playing);video.setKeepScreenOn(playing);
                if(playing)recordViewing();
                if(primary!=null&&cast.remote==null&&ready)primary.setText(playing?playback("暂停",true):playLabel());
            }
            public void onRenderedFirstFrame(){
                fill.firstFrame();frameReady();
                if(!started){
                    started=true;state.setVisibility(View.GONE);
                    if(!offline){choice.record(current.source,-1);choice.failures.clear();recordViewing();}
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
                if(s==Player.STATE_ENDED&&download!=null&&pref.getBoolean("cleanOffline",false)){
                    String id=download.id;
                    download=null;
                    player.stop();player.clearMediaItems();
                    androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(Watch.this,Offline.class,id,true);
                    toast("已播完，正在删除本集缓存");finish();return;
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
            main.postDelayed(skipping,600);
            if(demo)video.post(()->{if(!gone()&&!full)fullscreen();});
            return;
        }
        main.postDelayed(skipping,600);
        int first=choice.lock();
        if(first>=0&&!Sources.all.containsKey(first)){choice.lock(-1);first=-1;}
        if(first<0&&Sources.all.containsKey(History.source(original)))first=History.source(original);
        if(first<0)first=!Sources.all.containsKey(original.source)||pref.contains("first")?Sources.first():original.source;
        load(first,getIntent().getBooleanExtra("auto",false),false);
    }
    void updateInfo(){
        if(technical==null||player==null||cast.remote!=null)return;
        MediaInfo m=new MediaInfo();
        for(Tracks.Group g:player.getCurrentTracks().getGroups())m.add(g.getMediaTrackGroup());
        VideoSize size=player.getVideoSize();
        Format f=player.getVideoFormat();
        String q=size.width>0?"当前 "+MediaInfo.quality(size.width,size.height,f!=null&&MediaInfo.hdr(f)):
            m.width>0?"最高 "+MediaInfo.quality(m.width,m.height,m.hdr):"正在获取画质…";
        String quality=size.height>0?MediaInfo.shortQuality(size.width,size.height,f!=null&&MediaInfo.hdr(f)):
            m.height>0?MediaInfo.shortQuality(m.width,m.height,m.hdr):"";
        technical.setText(quality.isEmpty()?q:quality+"   ·   "+m.summary());
        qualityButton.setText(quality.isEmpty()?"画质":quality);
        if(!offline&&!quality.isEmpty()&&!quality.equals(choice.quality)){
            choice.quality=quality;
            pref.edit().putString("quality:"+original.matchKey(),quality).apply();
            choice.display();
        }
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
        setLocked(false);
        touch.reset();
        if(primary!=null){primary.setText("重新加载");primary.setAlpha(1);primary.setEnabled(true);}
        failed=true;ready=false;choice.display();state.setText(message);state.setVisibility(View.VISIBLE);video.hideController();
    }
    void load(int src,boolean auto,boolean fallback){
        if(gone())return;
        touch.reset();choice.quality="";if(!started)poster();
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
        touch.reset();
        if(started)persist();
        if(i!=idx){choice.stop();choice.inspected=-1;choice.failures.clear();}
        if(choice.sheet!=null&&i!=idx)choice.sheet.dismiss();
        choice.quality="";
        serial++;ending=false;pendingIntro=true;ready=true;idx=i;started=false;tracking=false;failed=false;startAt=at;
        state.setVisibility(View.GONE);
        fill.reset();
        player.setMediaItem(MediaInfo.item(current.episodes.get(i)),at);
        player.setPlayWhenReady(auto);player.prepare();
        video.hideController();
        draw(current.source);
        if(!full)Motion.reveal(info,0,dp(7),185);
    }
    CharSequence playLabel(){
        return playback((startAt>0||tracking?"继续播放":"立即播放")+(current!=null&&current.episodes.size()>1?"  第 "+(idx+1)+" 集":""),false);
    }
    static final float[] RATES={.75f,1f,1.25f,1.5f,1.75f,2f};
    void rateMenu(){
        float speed=player.getPlaybackParameters().speed;
        int selected=-1;
        String[] names=new String[RATES.length];
        for(int i=0;i<RATES.length;i++){
            if(Math.abs(speed-RATES[i])<.001f)selected=i;
            names[i]=RATES[i]+"×";
        }
        options("播放速度",names,selected,3,n->{
            float rate=RATES[n];player.setPlaybackSpeed(rate);
            if(!offline)pref.edit().putFloat("speed:"+original.key(),rate).apply();
            rateButton.setText(rate+"×");
        });
    }
    void more(){
        Pane dialog=new Pane("播放设置");
        dialog.entry(24,"播放速度",player.getPlaybackParameters().speed+"×",false,true,()->{dialog.dismiss();rateMenu();});
        dialog.entry(25,"画质、音轨与字幕",MediaInfo.active(this,C.TRACK_TYPE_VIDEO),false,true,()->{dialog.dismiss();MediaInfo.menu(this);});
        int intro=skip("intro"),end=skip("end");
        dialog.entry(21,"自动跳过",intro+end==0?"关闭":"片头 "+clock(intro*1000L)+"   /   片尾 "+clock(end*1000L),false,true,()->{dialog.dismiss();setSkip();});
        dialog.entry(30,"播放手势",null,false,true,()->{
            dialog.dismiss();Pane tips=new Pane("播放手势");
            tips.note("左右滑动预览进度，双击画面两侧快退或快进 10 秒。");
            tips.note("在左侧上下滑动调整亮度，右侧调整音量。长按画面临时切换到 2 倍速。");tips.open();
        });
        dialog.open();
    }
    void draw(int selected){
        info.removeAllViews();LinearLayout header=row();
        flex(header,single(original.title,26,W,true),40);
        double score=current.data.optDouble("vod_score",0);
        if(score>0&&score<=10)add(header,text("★ "+score,17,0xffffd295,true),H,40);
        add(info,header,W,H);
        add(info,single(current.more()+(current.episodes.size()>1?"  ·  "+current.episodes.size()+" 集":""),13,MUTE,false),W,29);
        technical=text(ready?"正在获取画质…":"正在匹配影片…",13,0xffc2c6cf,false);
        technical.setMaxLines(2);technical.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pad(technical,0,6);add(info,technical,W,H);click(technical,()->MediaInfo.menu(this));gap(info,10);
        primary=button(ready?playLabel():failed?"重试":"正在加载…",0xfff4f5f7,0xff0a0b0c,()->{
            if(!ready){if(failed)choice.select(selected);return;}togglePlayback();
        });
        primary.setTextSize(16);primary.setEnabled(ready||failed);primary.setAlpha(ready||failed?1:.65f);add(info,primary,W,46);gap(info,7);
        LinearLayout tools=row();
        LinearLayout fav=action(2,favorite(original)?"已收藏":"收藏",()->{});
        TextView caption=(TextView)fav.getChildAt(2);
        fav.getChildAt(0).setSelected(favorite(original));
        click(fav,()->{
            boolean on=!favorite(original);
            save("fav",original,on);fav.getChildAt(0).setSelected(on);caption.setText(on?"已收藏":"收藏");
            Motion.tick(fav);Motion.pulse(fav.getChildAt(0));fav.setContentDescription(on?"已收藏":"收藏");
            notice(on?"已加入我的收藏":"已取消收藏","撤销",()->{
                save("fav",original,!on);fav.getChildAt(0).setSelected(!on);caption.setText(on?"收藏":"已收藏");fav.setContentDescription(caption.getText());
            });
        });
        flex(tools,fav,62);
        flex(tools,action(13,"缓存",()->{if(ready)Offline.saveEpisode(this,current,idx);else toast("请先加载影片");}),62);
        flex(tools,action(14,"小窗",this::pip),62);flex(tools,action(15,"更多",this::more),62);
        add(info,tools,W,H);gap(info,7);
        View divider=new View(this);divider.setBackgroundColor(0x1effffff);info.addView(divider,W,1);gap(info,10);
        if(ready&&current.episodes.size()>1)new Episodes(this).inline();
        choice.panel=col();add(info,choice.panel,W,H);choice.display();gap(info,12);
        if(ready&&cast.remote==null)updateInfo();
        if(!current.desc.isEmpty()){
            LinearLayout line=row();flex(line,text("剧情简介",18,W,true),42);
            TextView plot=text(current.desc,14,0xffcecbd0,false);plot.setLineSpacing(dp(5),1);
            plot.setMaxLines(expanded?Integer.MAX_VALUE:2);plot.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView expand=button(expanded?"收起":"展开  ›",0,MUTE,()->{});pad(expand,3,0);
            Runnable toggle=()->{
                if(Motion.enabled()&&info.isLaidOut())android.transition.TransitionManager.beginDelayedTransition(info,
                    new android.transition.ChangeBounds().setDuration(235).setInterpolator(Motion.OUT));
                expanded=!expanded;plot.setMaxLines(expanded?Integer.MAX_VALUE:2);expand.setText(expanded?"收起":"展开  ›");
            };
            click(expand,toggle);plot.setOnClickListener(v->toggle.run());
            add(line,expand,H,42);add(info,line,W,H);add(info,plot,W,H);gap(info,12);
        }
        if(!current.actors.isEmpty()){TextView actors=text(current.actors,13,MUTE,false);avatars(actors);}
        List<Movie> related=new ArrayList<>();
        for(Movie m:picks)if(!m.title.equals(original.title)&&related.stream().noneMatch(r->r.title.equals(m.title)))related.add(m);
        related.sort(Comparator.comparing(m->!m.kind.equals(current.kind)));
        if(!related.isEmpty()){
            add(info,text("你可能也喜欢",18,W,true),W,48);LinearLayout line=row();
            for(Movie m:related){
                LinearLayout card=col();ImageView cover=new ImageView(this);picture(cover,m.pic);
                cover.setBackground(rounded(DIM,8));cover.setClipToOutline(true);
                add(card,cover,W,149);add(card,single(m.title,13,W,false),W,32);
                click(card,()->watch(m,false));add(line,card,106,H);gap(line,10);
            }
            add(info,strip(line),W,H);
        }
        gap(info,28);
    }
    void avatars(TextView actors){actors.setMaxLines(2);actors.setEllipsize(android.text.TextUtils.TruncateAt.END);add(info,actors,W,H);}
    void togglePlayback(){
        if(cast.remote!=null){cast.controls();return;}
        boolean ended=player.getPlaybackState()==Player.STATE_ENDED;
        if(player.getPlayWhenReady()&&!ended){player.pause();return;}
        if(ended)player.seekTo(skip("intro")*1000L);
        player.play();
        video.hideController();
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
    void setSkip(){new SkipEditor(this).open();}
    @Override public boolean dispatchTouchEvent(MotionEvent event){return cast.remote==null&&touch!=null&&touch.handle(event)||super.dispatchTouchEvent(event);}
    void cancelTouch(MotionEvent event){super.dispatchTouchEvent(event);}
    void pip(){
        if(cast.remote!=null){cast.controls();return;}
        if(!getPackageManager().hasSystemFeature("android.software.picture_in_picture")){toast("此设备不支持画中画");return;}
        if(!ready){toast("请先加载影片");return;}
        try{
            inPip=true;player.play();
            android.graphics.Rect bounds=new android.graphics.Rect();
            var params=new android.app.PictureInPictureParams.Builder().setAspectRatio(new android.util.Rational(16,9));
            if(frame.getGlobalVisibleRect(bounds))params.setSourceRectHint(bounds);
            inPip=enterPictureInPictureMode(params.build());
        }catch(RuntimeException e){inPip=false;}
        if(!inPip)toast("请在系统设置中允许小集影视使用画中画");
    }
    @Override public void onPictureInPictureModeChanged(boolean pip,android.content.res.Configuration config){
        super.onPictureInPictureModeChanged(pip,config);
        inPip=pip;
        if(video==null)return;
        setLocked(false);
        touch.reset();
        video.setUseController(!pip);
        video.hideController();
        scroll.setVisibility(pip||full?View.GONE:View.VISIBLE);
        frame.getLayoutParams().height=pip||full?W:dp(config.smallestScreenWidthDp*9/16);frame.requestLayout();
        refreshPlayerInsets();
    }
    boolean fillEnabled(){return pref.getBoolean("sideFill",true);}
    void toggleFill(){
        Motion.tick(fillButton);
        pref.edit().putBoolean("sideFill",!fillEnabled()).apply();
        updateFill();
        if(!full)toast(fillEnabled()?"已开启全屏画面延伸":"已关闭全屏画面延伸");
    }
    private void revealUnlock(){
        if(!locked)return;
        lockButton.setVisibility(View.VISIBLE);
        main.removeCallbacks(hideUnlock);
        main.postDelayed(hideUnlock,3000);
    }
    private void setLocked(boolean value){
        if(value==locked||value&&(!full||inPip||!ready))return;
        touch.reset();
        locked=value;Motion.tick(lockButton);
        main.removeCallbacks(hideUnlock);
        touchShield.setVisibility(locked?View.VISIBLE:View.GONE);
        lockButton.setText(locked?"解锁":"锁定");
        video.setUseController(!inPip&&!locked);
        video.hideController();
        updateControls();
        if(locked){
            revealUnlock();
            touch.flash("已锁定 · 轻点画面可解锁");
        }
    }
    void updateControls(){
        boolean visible=!locked&&!inPip&&video.isControllerFullyVisible();
        boolean entering=visible&&!chrome;
        chrome=visible;
        topShade.setVisibility(visible?View.VISIBLE:View.GONE);
        fullBar.setVisibility(visible&&full?View.VISIBLE:View.GONE);
        systemInfo.setVisibility(visible&&full&&width()>=640?View.VISIBLE:View.GONE);
        View nativeBar=video.findViewById(androidx.media3.ui.R.id.exo_bottom_bar);
        if(nativeBar!=null){
            nativeBar.setAlpha(full?0:1);
            nativeBar.setImportantForAccessibility(full?View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        }
        updateClock();
        filmTitle.setVisibility(visible&&full&&width()>=640?View.VISIBLE:View.GONE);
        filmTitle.setMaxWidth(Math.max(dp(80),getResources().getDisplayMetrics().widthPixels/2-dp(184)));
        filmTitle.setText(offline?getIntent().getStringExtra("label"):original.title+(current.episodes.size()>1?"  ·  第 "+(idx+1)+" 集":""));
        if(!locked)lockButton.setVisibility(visible&&full&&ready?View.VISIBLE:View.GONE);
        int state=visible?View.VISIBLE:View.GONE;
        backButton.setVisibility(state);
        expand.setVisibility(state);
        if(castButton!=null)castButton.setVisibility(state);
        if(fillButton!=null){
            fillButton.setText(fillEnabled()?"延伸 · 开":"延伸 · 关");
            fillButton.setVisibility(visible&&full?View.VISIBLE:View.GONE);
        }
        if(entering){
            for(View v:new View[]{topShade,filmTitle,systemInfo,backButton,expand,castButton,lockButton,fillButton})
                if(v!=null&&v.getVisibility()==View.VISIBLE)Motion.reveal(v,0,-dp(6),165);
            if(full)Motion.reveal(fullBar,0,dp(9),185);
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
        if(offline||!started||!tracking||player==null||cast.remote!=null)return;
        long t=player.getCurrentPosition(),d=player.getDuration();
        History.store(original,current,idx,t,d,ending||player.getPlaybackState()==Player.STATE_ENDED);
    }
    void fullscreen(){
        setLocked(false);
        touch.reset();
        dismissNotice(true);full=!full;
        video.hideController();
        refreshPlayerInsets();
        scroll.setVisibility(full?View.GONE:View.VISIBLE);
        if(!full)Motion.reveal(scroll,0,dp(10),215);
        frame.getLayoutParams().height=full?W:dp(getResources().getConfiguration().smallestScreenWidthDp*9/16);frame.requestLayout();
        setRequestedOrientation(full?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController ctrl=getWindow().getInsetsController();
            ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if(full)ctrl.hide(WindowInsets.Type.systemBars());else ctrl.show(WindowInsets.Type.systemBars());
        }else getWindow().getDecorView().setSystemUiVisibility(full?5894:1792);
    }
    @Override void back(){
        if(locked){setLocked(false);return;}
        if(full)fullscreen();else finish();
    }
    @Override protected void onResume(){
        super.onResume();
        if(fill!=null)updateFill();
    }
    @Override protected void onPause(){
        if(fill!=null)fill.setActive(false);
        setLocked(false);
        if(touch!=null)touch.reset();
        if(player!=null){persist();if(!inPip&&!isInPictureInPictureMode())player.pause();}
        super.onPause();
    }
    @Override protected void onStop(){if(player!=null)player.pause();super.onStop();}
    @Override protected void onDestroy(){
        main.removeCallbacks(hideUnlock);
        if(touch!=null)touch.reset();
        serial++;choice.stop();cast.cancel();main.removeCallbacks(skipping);main.removeCallbacks(periodically);
        if(thumbnails!=null)thumbnails.close();
        if(fill!=null)fill.release();
        if(player!=null){video.setPlayer(null);player.release();player=null;}
        super.onDestroy();
    }
}
