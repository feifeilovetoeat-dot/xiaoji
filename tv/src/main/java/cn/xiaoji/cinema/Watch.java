package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.widget.*;
import android.net.Uri;
import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class Watch extends Screen {
    Movie original,current;
    final Map<Integer,Movie> copies=new HashMap<>();
    final Set<Integer> attempts=new LinkedHashSet<>();
    int selected,idx,serial;
    long startAt,deadline;
    boolean started,ready,failed,choosing,handledOk;
    ExoPlayer player;
    PlayerView video;
    TextView state,title,source,clock,level,toggle,episodes,fav,speed,next;
    LinearLayout hud,buttons;
    ProgressBar progress;
    final Runnable tick=new Runnable(){
        public void run(){
            if(player==null)return;
            if(hud.getVisibility()==View.VISIBLE){
                update();
                if(player.isPlaying()&&!choosing&&SystemClock.uptimeMillis()>deadline)hide();
            }
            main.postDelayed(this,500);
        }
    };
    final Runnable periodically=new Runnable(){
        public void run(){if(player!=null){persist();main.postDelayed(this,5000);}}
    };
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        try{original=new Movie(new JSONObject(getIntent().getStringExtra("movie")));}
        catch(Exception e){finish();return;}
        current=original;idx=episode(original);startAt=pos(original,idx);
        for(Movie m:picks)if(m.title.equals(original.title))copies.put(m.source,m);
        copies.put(original.source,original);
        video=new PlayerView(this);video.setUseController(false);video.setFocusable(false);
        video.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        video.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);add(root,video,W,W);
        video.setOnClickListener(v->controls(true));video.setFocusable(false);
        state=text("",19,W,true);pad(state,20,13);state.setBackground(rounded(0xd517171c,10));
        layer(root,state,H,H,Gravity.CENTER,0,0);
        buildControls();
        player=new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(AudioAttributes.DEFAULT,true);player.setHandleAudioBecomingNoisy(true);
        video.setPlayer(player);
        player.addListener(new Player.Listener(){
            public void onIsPlayingChanged(boolean yes){video.setKeepScreenOn(yes);}
            public void onRenderedFirstFrame(){
                if(!started&&ready){
                    started=true;save("recent",original,true);persist();
                    android.util.Log.i("XiaojiTV","First video frame rendered");
                }
            }
            public void onPlaybackStateChanged(int status){
                if(status==Player.STATE_ENDED&&ready){
                    persist();
                    if(idx+1<current.episodes.size())play(idx+1,0);
                    else controls(false);
                }
            }
            public void onPlayerError(PlaybackException err){
                android.util.Log.w("XiaojiTV",err.getErrorCodeName());
                if(!started)fallback("无法播放，请更换片源");
                else error("播放中断，请重试或换源");
            }
        });
        main.postDelayed(periodically,5000);main.post(tick);
        int first=Sources.first();
        int preferred=pref.contains("first")||!Sources.all.containsKey(original.source)?first:original.source;
        // Keep episode timing on the same cut unless the viewer changed the default.
        if(pref.getInt("priority:"+original.key(),-1)==first){
            int last=pref.getInt("stream:"+original.key(),-1);
            if(Sources.all.containsKey(last))preferred=last;
        }
        load(preferred,false);
    }
    void buildControls(){
        hud=col();hud.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000,0xbb000000,0xf4000000,0xff060607}));
        hud.setPadding(dp(51),dp(62),dp(51),dp(27));layer(root,hud,W,H,Gravity.BOTTOM,0,0);
        LinearLayout headline=row();title=single(original.title,25,W,true);flex(headline,title,45);
        source=single("",16,0xffccccd3,false);add(headline,source,H,38);add(hud,headline,W,H);
        LinearLayout time=row();progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);progress.setFocusable(false);flex(time,progress,14);gap(time,18);
        clock=single("00:00",15,W,false);add(time,clock,H,32);add(hud,time,W,H);gap(hud,11);
        buttons=row();add(hud,buttons,W,46);
        toggle=control("播放",this::pausePlay);
        episodes=control("选集",this::chooseEpisode);
        next=control("下一集",()->{if(ready&&idx+1<current.episodes.size())play(idx+1,0);else toast("已经是最后一集");});
        control("切换片源",this::chooseSource);
        speed=control("倍速",this::chooseSpeed);
        fav=control(favorite(original)?"✓  已收藏":"＋  收藏",()->saveToggle(original,fav));
        control("退出",this::finish);
        level=single("左右快退快进    ·    确认暂停    ·    下键选集或换源",15,0xffbcbcc4,false);
        gap(hud,10);add(hud,level,W,28);buttons.setVisibility(View.GONE);
    }
    TextView control(String label,Runnable action){
        TextView b=button(label,0xff303037,W,action);add(buttons,b,124,44);gap(buttons,12);return b;
    }
    void load(int id,boolean automatic){
        if(gone())return;
        if(!automatic)attempts.clear();
        attempts.add(id);selected=id;
        if(started){persist();startAt=player.getCurrentPosition();}
        started=ready=failed=false;player.stop();player.clearMediaItems();
        state.setText((automatic?"尝试备用片源  ·  ":"正在连接  ·  ")+Sources.all.get(id).name);
        state.setVisibility(View.VISIBLE);controls(false);
        int token=++serial;Movie found=copies.get(id);
        String q=found==null?search(original.title):"ids="+Uri.encode(found.id);
        request(id,q,rows->{
            if(token!=serial||gone())return;
            Movie best=null;
            if(rows!=null)for(Movie m:rows){
                if(!m.episodes.isEmpty()&&(found!=null?m.id.equals(found.id):m.title.equals(original.title))){
                    if(best==null||m.matchKey().equals(original.matchKey()))best=m;
                }
            }
            if(best==null){fallback(rows==null?"连接超时，请检查网络或更换片源":"未找到可播放的同名影片");return;}
            current=best;copies.put(id,best);
            if(idx>=best.episodes.size()){idx=0;startAt=0;}
            play(idx,startAt);
        });
    }
    void fallback(String reason){
        for(int src:Sources.order())if(!attempts.contains(src)){load(src,true);return;}
        error(reason);
    }
    void error(String why){
        failed=true;ready=false;state.setText(why);state.setVisibility(View.VISIBLE);controls(true);
    }
    void play(int i,long at){
        if(started){persist();attempts.clear();attempts.add(current.source);}
        idx=i;startAt=at;started=failed=false;ready=true;state.setVisibility(View.GONE);
        Episode ep=current.episodes.get(idx);
        MediaItem.Builder item=new MediaItem.Builder().setUri(ep.url);
        if(ep.url.contains(".m3u8"))item.setMimeType(MimeTypes.APPLICATION_M3U8);
        player.setMediaItem(item.build(),at);player.setPlayWhenReady(showing);player.prepare();controls(false);
    }
    String time(long val){
        long secs=Math.max(0,val)/1000;
        return String.format(Locale.ROOT,"%02d:%02d:%02d",secs/3600,secs/60%60,secs%60);
    }
    void update(){
        long t=ready?player.getCurrentPosition():0,d=ready?player.getDuration():0;
        progress.setProgress(d<=0?0:(int)(1000*t/d));
        clock.setText(time(t)+"  /  "+(d>0?time(d):"--:--:--"));
        title.setText(original.title+(ready&&current.episodes.size()>1?"   ·   "+current.episodes.get(idx).name:""));
        VideoSize size=player.getVideoSize();
        source.setText(Sources.all.get(selected).name+(ready&&size.width>0?"    "+size.width+" × "+size.height:""));
        toggle.setText(failed?"重试":player.getPlaybackState()==Player.STATE_ENDED?"重播":player.getPlayWhenReady()?"暂停":"播放");
        boolean many=ready&&current.episodes.size()>1;
        episodes.setVisibility(many?View.VISIBLE:View.GONE);next.setVisibility(many?View.VISIBLE:View.GONE);
        level.setText(buttons.getVisibility()==View.VISIBLE?"左右选择    ·    确认执行    ·    上键收起":"左右快退快进    ·    确认播放或暂停    ·    下键打开菜单");
    }
    void controls(boolean open){
        hud.setVisibility(View.VISIBLE);buttons.setVisibility(open?View.VISIBLE:View.GONE);
        deadline=SystemClock.uptimeMillis()+(open?7000:4200);
        update();if(open)toggle.requestFocus();
    }
    void hide(){hud.setVisibility(View.GONE);buttons.setVisibility(View.GONE);}
    void pausePlay(){
        if(failed){load(selected,false);return;}
        if(!ready){controls(true);return;}
        if(player.getPlaybackState()==Player.STATE_ENDED){player.seekTo(0);player.play();}
        else if(player.getPlayWhenReady())player.pause();else player.play();
        controls(false);
    }
    void seek(long ms){
        if(!ready||!player.isCurrentMediaItemSeekable())return;
        long dest=Math.max(0,player.getCurrentPosition()+ms);
        if(player.getDuration()>0)dest=Math.min(dest,player.getDuration()-1);
        player.seekTo(dest);controls(false);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();boolean down=e.getAction()==KeyEvent.ACTION_DOWN;
        boolean open=buttons!=null&&buttons.getVisibility()==View.VISIBLE;
        if(down)deadline=SystemClock.uptimeMillis()+7000;
        if(k==23||k==66||k==160){
            if(down&&e.getRepeatCount()==0)handledOk=!open;
            if(handledOk){if(!down){handledOk=false;pausePlay();}return true;}
        }
        if(k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PAUSE||k==KeyEvent.KEYCODE_MEDIA_PLAY){
            if(down&&e.getRepeatCount()==0&&(k==85||(k==126&&!player.getPlayWhenReady())||(k==127&&player.getPlayWhenReady())))pausePlay();
            return true;
        }
        if(k==KeyEvent.KEYCODE_MEDIA_NEXT||k==KeyEvent.KEYCODE_MEDIA_PREVIOUS){
            if(down&&e.getRepeatCount()==0&&ready){int n=idx+(k==87?1:-1);if(n>=0&&n<current.episodes.size())play(n,0);}
            return true;
        }
        if(k==82||k==20||k==19){
            if(down&&e.getRepeatCount()==0){
                if(open&&k!=20)controls(false);else if(!open)controls(true);
            }return true;
        }
        if(!open&&(k==21||k==22)||k==89||k==90){
            if(down&&(e.getRepeatCount()==0||e.getRepeatCount()%4==0))seek((k==21||k==89?-1L:1L)*(e.getRepeatCount()>8?30000:10000));
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    void select(String label,String[] choices,int chosen,java.util.function.IntConsumer select){
        choosing=true;
        AlertDialog d=new AlertDialog.Builder(this).setTitle(label).setSingleChoiceItems(choices,chosen,(dialog,i)->{
            dialog.dismiss();select.accept(i);
        }).create();
        d.setOnDismissListener(v->{choosing=false;deadline=SystemClock.uptimeMillis()+4500;});
        d.show();d.getListView().setSelection(chosen);
    }
    void chooseSource(){
        List<Integer> order=Sources.order();String[] list=new String[order.size()];
        for(int i=0;i<list.length;i++)list[i]=Sources.all.get(order.get(i)).name;
        select("切换片源",list,order.indexOf(selected),n->load(order.get(n),false));
    }
    void chooseEpisode(){
        if(!ready)return;String[] list=new String[current.episodes.size()];
        for(int i=0;i<list.length;i++)list[i]=current.episodes.get(i).name;
        select("选集",list,idx,n->{if(n!=idx)play(n,pos(original,n));else controls(false);});
    }
    void chooseSpeed(){
        float[] rates={.75f,1,1.25f,1.5f,2};String[] options=new String[rates.length];int active=1;
        for(int n=0;n<rates.length;n++){options[n]=rates[n]+" ×";if(player.getPlaybackParameters().speed==rates[n])active=n;}
        select("播放速度",options,active,n->{player.setPlaybackSpeed(rates[n]);speed.setText(options[n]);});
    }
    void persist(){
        if(!started||player==null)return;
        long t=player.getCurrentPosition(),d=player.getDuration();
        if(d>0&&d-t<3500)t=0;
        pref.edit().putLong("time:"+original.key()+idx,t).putInt("ep:"+original.key(),idx)
            .putInt("stream:"+original.key(),current.source).putInt("priority:"+original.key(),Sources.first())
            .putInt("progress:"+original.key(),d>0?(int)(t*100/d):0).apply();
    }
    @Override void back(){if(buttons.getVisibility()==View.VISIBLE&&!failed)controls(false);else finish();}
    @Override protected void onPause(){if(player!=null){persist();player.pause();}super.onPause();}
    @Override protected void onDestroy(){
        serial++;main.removeCallbacks(periodically);main.removeCallbacks(tick);
        if(player!=null){video.setPlayer(null);player.release();player=null;}
        super.onDestroy();
    }
}
