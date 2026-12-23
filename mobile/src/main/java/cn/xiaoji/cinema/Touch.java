package cn.xiaoji.cinema;

import android.content.res.ColorStateList;
import android.media.AudioManager;
import android.widget.ProgressBar;
import android.view.*;
import android.widget.TextView;
import androidx.media3.common.Player;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class Touch {
    private enum Mode { PENDING, VERTICAL, HOLD, SEEK }
    private static final long MAX_SWIPE_MS=120_000L;
    final Watch w;
    final AudioManager audio;
    float x,y,initial,speed;
    int maximum;
    private Mode mode=Mode.PENDING;
    boolean left,tracking,overButtons;
    private long start,duration;
    final TextView hint;
    final ProgressBar preview;
    private final View timeBar;
    final Runnable hold,singleTap,hideHint;
    private boolean tapPending,secondTap;
    private int zone;
    private final int tapSlop,doubleSlop;
    private boolean moved;
    Touch(Watch watch){
        w=watch;audio=w.getSystemService(AudioManager.class);
        hint=w.button("",0xcc222228,Screen.W,()->{});hint.setClickable(false);hint.setVisibility(View.GONE);
        w.layer(w.frame,hint,Screen.H,38,Gravity.CENTER,0,0);
        timeBar=w.video.findViewById(androidx.media3.ui.R.id.exo_progress);
        preview=new ProgressBar(w,null,android.R.attr.progressBarStyleHorizontal);
        preview.setMax(10000);
        preview.setProgressTintList(ColorStateList.valueOf(w.RED));
        preview.setProgressBackgroundTintList(ColorStateList.valueOf(0xcc65656d));
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.setVisibility(View.GONE);
        w.layer(w.frame,preview,202,8,Gravity.CENTER,0,0);
        preview.setTranslationY(w.dp(24));
        ViewConfiguration configuration=ViewConfiguration.get(w);
        tapSlop=configuration.getScaledTouchSlop();
        doubleSlop=configuration.getScaledDoubleTapSlop();
        hideHint=()->hint.setVisibility(View.GONE);
        singleTap=()->{
            tapPending=false;
            if(w.ready&&!w.locked&&!w.inPip&&!w.gone())w.video.performClick();
        };
        hold=()->{
            if(!tracking||mode!=Mode.PENDING||w.gone()||!w.player.isPlaying())return;
            Motion.tick(w.frame);mode=Mode.HOLD;speed=w.player.getPlaybackParameters().speed;
            w.player.setPlaybackSpeed(2f);show("▶▶   2 倍速");
        };
    }
    void show(String value){
        boolean reveal=hint.getVisibility()!=View.VISIBLE;
        hint.setText(value);hint.setVisibility(View.VISIBLE);
        if(reveal)Motion.pulse(hint);
    }
    void flash(String value){
        main.removeCallbacks(hideHint);
        show(value);
        main.postDelayed(hideHint,900);
    }
    void reset(){
        w.thumbnails.hide();
        main.removeCallbacks(singleTap);
        main.removeCallbacks(hideHint);
        tapPending=false;
        main.removeCallbacks(hold);
        if(mode==Mode.HOLD&&w.player!=null)w.player.setPlaybackSpeed(speed);
        mode=Mode.PENDING;tracking=false;hint.setVisibility(View.GONE);
        preview.setVisibility(View.GONE);
    }
    private void tap(){
        if(!secondTap){
            // Wait to disambiguate a single tap before toggling Media3 controls.
            tapPending=true;
            main.postDelayed(singleTap,ViewConfiguration.getDoubleTapTimeout());
            return;
        }
        if(zone==1){
            w.togglePlayback();
            flash(w.player.getPlayWhenReady()?"继续播放":"已暂停");
            return;
        }
        if(!canSeek()){flash("当前视频暂不支持跳转");return;}
        long at=w.player.getCurrentPosition(),end=w.player.getDuration();
        long to=Math.max(0,Math.min(end,at+(zone==0?-10000:10000)));
        Motion.tick(w.frame);w.player.seekTo(to);
        String action=to==0?"已到开头":to==end?"已到结尾":zone==0?"快退 10 秒":"快进 10 秒";
        flash(action+"    "+time(to));
    }
    private boolean canSeek(){
        return w.ready&&!w.inPip&&!w.gone()&&w.player!=null&&w.player.getDuration()>0
            &&w.player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
            &&w.player.isCurrentMediaItemSeekable()&&!w.player.isPlayingAd();
    }
    // Anchor to the position at touch-down. Only seek on release, even on slow streams.
    static long target(long start,long duration,float dx,int width){
        long shift=Math.round(dx/Math.max(1,width)*Math.min(duration,MAX_SWIPE_MS));
        return Math.max(0,Math.min(duration,start+shift));
    }
    private static String two(long n){return n<10?"0"+n:Long.toString(n);}
    private static String time(long ms){
        long seconds=ms/1000;
        return (seconds>=3600?seconds/3600+":":"")+two(seconds/60%60)+":"+two(seconds%60);
    }
    private void scrub(float dx,boolean commit){
        if(duration<=0||!canSeek()){
            preview.setVisibility(View.GONE);
            show("当前视频暂不支持拖动进度");return;
        }
        long to=Math.min(w.player.getDuration(),target(start,duration,dx,w.frame.getWidth()));
        if(commit){
            if(Math.abs(to-start)>900)Motion.tick(w.frame);
            w.player.seekTo(to);
        }else{
            w.thumbnails.request(to,false);
            preview.setProgress(Math.round((float)to/duration*preview.getMax()));
            preview.setVisibility(View.VISIBLE);
            long delta=Math.round((to-start)/1000f);
            show((delta>0?"+":"")+delta+" 秒    "+time(to)+" / "+time(duration));
        }
    }
    private void adjust(float dy){
        float delta=dy/Math.max(w.frame.getHeight()*.8f,w.dp(166));
        if(left){
            WindowManager.LayoutParams p=w.getWindow().getAttributes();
            p.screenBrightness=Math.min(1f,Math.max(.03f,initial+delta));
            w.getWindow().setAttributes(p);show("亮度   "+Math.round(p.screenBrightness*100)+"%");
        }else if(maximum>0){
            int volume=Math.max(0,Math.min(maximum,Math.round(initial+delta*maximum)));
            try{audio.setStreamVolume(AudioManager.STREAM_MUSIC,volume,0);}catch(SecurityException ignored){}
            show("音量   "+audio.getStreamVolume(AudioManager.STREAM_MUSIC)*100/maximum+"%");
        }
    }
    boolean handle(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            boolean nearby=tapPending&&Math.hypot(event.getRawX()-x,event.getRawY()-y)<=doubleSlop;
            reset();
            if(w.inPip||w.locked||!w.ready)return false;
            int[] origin=new int[2];w.frame.getLocationOnScreen(origin);
            x=event.getRawX();y=event.getRawY();
            float u=x-origin[0],v=y-origin[1];
            boolean visible=w.video.isControllerFullyVisible();
            // Reserve the native time bar and buttons while visible, and system gesture edges.
            if(v<w.dp(visible?50:12)||v>w.frame.getHeight()-w.dp(visible?48:12)
                ||u<w.dp(18)||u>w.frame.getWidth()-w.dp(18))return false;
            // The native seek bar sits above the bottom toolbar, and moves in compact mode.
            if(visible&&timeBar!=null&&timeBar.isShown()&&timeBar.getHeight()>0){
                timeBar.getLocationOnScreen(origin);
                if(y>=origin[1])return false;
            }
            int currentZone=(int)(u*3/w.frame.getWidth());
            secondTap=nearby&&zone==currentZone;
            zone=currentZone;
            moved=false;
            overButtons=visible&&Math.abs(v-w.frame.getHeight()/2f)<w.dp(32)
                &&Math.abs(u-w.frame.getWidth()/2f)<w.dp(108);
            tracking=true;left=u<w.frame.getWidth()/2f;
            start=w.player.getCurrentPosition();duration=w.player.getDuration();
            if(overButtons)return false; // Keep taps on play/pause, but allow horizontal swipes.
            if(left){
                initial=w.getWindow().getAttributes().screenBrightness;
                if(initial<0)initial=android.provider.Settings.System.getInt(w.getContentResolver(),"screen_brightness",128)/255f;
            }else{
                maximum=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                initial=audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            }
            main.postDelayed(hold,430);
        }
        if(!tracking)return false;
        float dx=event.getRawX()-x,dy=y-event.getRawY();
        if(action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP){
            if(dx*dx+dy*dy>tapSlop*tapSlop){
                moved=true;
                main.removeCallbacks(hold);
            }
            if(mode==Mode.PENDING&&Math.max(Math.abs(dx),Math.abs(dy))>w.dp(12)){
                if(Math.abs(dx)>Math.abs(dy))mode=Mode.SEEK;
                else if(!overButtons)mode=Mode.VERTICAL;
            }
            if(mode==Mode.VERTICAL&&action==MotionEvent.ACTION_MOVE)adjust(dy);
            if(mode==Mode.SEEK)scrub(dx,action==MotionEvent.ACTION_UP);
        }
        boolean tapped=action==MotionEvent.ACTION_UP&&!overButtons&&!moved&&mode==Mode.PENDING
            &&event.getEventTime()-event.getDownTime()<=ViewConfiguration.getLongPressTimeout();
        boolean consume=tapped||mode!=Mode.PENDING;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
            reset();
            if(consume){
                MotionEvent end=MotionEvent.obtain(event);end.setAction(MotionEvent.ACTION_CANCEL);
                w.cancelTouch(end);end.recycle();
                if(tapped)tap();
            }
        }
        return consume;
    }
}
