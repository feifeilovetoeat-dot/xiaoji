package cn.xiaoji.cinema;

import android.media.AudioManager;
import android.view.*;
import android.widget.TextView;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class Touch {
    final Watch w;
    final AudioManager audio;
    float x,y,initial,speed;
    int mode,maximum;
    boolean left,tracking;
    final TextView hint;
    final Runnable hold;
    Touch(Watch watch){
        w=watch;audio=w.getSystemService(AudioManager.class);
        hint=w.button("",0xcc222228,Screen.W,()->{});hint.setClickable(false);hint.setVisibility(View.GONE);
        w.layer(w.frame,hint,Screen.H,38,Gravity.CENTER,0,0);
        hold=()->{
            if(!tracking||w.gone()||!w.player.isPlaying())return;
            mode=2;speed=w.player.getPlaybackParameters().speed;
            w.player.setPlaybackSpeed(2f);show("▶▶   2 倍速");
        };
    }
    void show(String value){hint.setText(value);hint.setVisibility(View.VISIBLE);}
    void reset(){
        main.removeCallbacks(hold);
        if(mode==2&&w.player!=null)w.player.setPlaybackSpeed(speed);
        mode=0;tracking=false;hint.setVisibility(View.GONE);
    }
    boolean handle(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            reset();
            if(w.inPip||!w.ready)return false;
            int[] origin=new int[2];w.frame.getLocationOnScreen(origin);
            x=event.getRawX();y=event.getRawY();
            float u=x-origin[0],v=y-origin[1];
            if(v<w.dp(50)||v>w.frame.getHeight()-w.dp(48)||u<w.dp(18)||u>w.frame.getWidth()-w.dp(18))return false;
            // Leave Media3's visible central playback buttons untouched.
            if(w.video.isControllerFullyVisible()&&Math.abs(v-w.frame.getHeight()/2f)<w.dp(32)
               &&Math.abs(u-w.frame.getWidth()/2f)<w.dp(108))return false;
            tracking=true;left=u<w.frame.getWidth()/2f;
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
        if(action==MotionEvent.ACTION_MOVE){
            float dy=y-event.getRawY(),dx=Math.abs(event.getRawX()-x);
            if(Math.max(dx,Math.abs(dy))>w.dp(9))main.removeCallbacks(hold);
            if(mode==0&&Math.abs(dy)>w.dp(12)&&Math.abs(dy)>dx)mode=1;
            if(mode==1){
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
        }
        boolean consume=mode!=0;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
            reset();
            if(consume){
                MotionEvent end=MotionEvent.obtain(event);end.setAction(MotionEvent.ACTION_CANCEL);
                w.cancelTouch(end);end.recycle();
            }
        }
        return consume;
    }
}
