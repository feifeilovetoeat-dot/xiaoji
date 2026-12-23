package cn.xiaoji.cinema;

import android.content.Intent;
import android.os.*;
import android.view.*;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class SeekGestureTest {
    ActivityController<Watch> activity;
    Watch w;
    ExoPlayer real;
    long duration=5400000L,position=600000L,down;
    boolean seekable=true,playing=false,allowToggle;
    int toggles;
    final ArrayList<Long> seeks=new ArrayList<>();
    @Before public void setup(){
        Library.pref=null;Library.picks.clear();
        Intent launch=new Intent(RuntimeEnvironment.getApplication(),Watch.class)
            .putExtra("movie","{\"vod_id\":\"1\",\"vod_name\":\"test\",\"vod_play_url\":\"https://example.invalid/test.mp4\"}");
        activity=Robolectric.buildActivity(Watch.class,launch).setup();
        w=activity.get();
        w.serial++; // Ignore pending source lookups, use a deterministic media timeline.
        real=w.player;real.stop();
        w.ready=true;
        w.player=(ExoPlayer)Proxy.newProxyInstance(ExoPlayer.class.getClassLoader(),new Class<?>[]{ExoPlayer.class},
            (proxy,m,args)->switch(m.getName()){
                case "getDuration" -> duration;
                case "getCurrentPosition" -> position;
                case "isCommandAvailable","isCurrentMediaItemSeekable" -> seekable;
                case "isPlaying","getPlayWhenReady" -> playing;
                case "play","pause" -> {
                    if(!allowToggle)throw new AssertionError("Gesture changed playback state");
                    playing=m.getName().equals("play");toggles++;yield null;
                }
                case "setPlayWhenReady" -> throw new AssertionError("Unexpected playback change");
                case "seekTo" -> {seeks.add((long)args[0]);yield null;}
                default -> m.invoke(real,args);
            });
        size(360,203);
    }
    @After public void close(){
        if(w!=null){w.touch.reset();w.player=real;}
        if(activity!=null)activity.close();
    }
    void size(int width,int height){
        w.frame.layout(0,0,w.dp(width),w.dp(height));
    }
    void send(int action,float x,float y){
        int[] origin=new int[2];w.frame.getLocationOnScreen(origin);
        if(action==MotionEvent.ACTION_DOWN)down=SystemClock.uptimeMillis();
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,origin[0]+x*w.frame.getWidth(),origin[1]+y*w.frame.getHeight(),0);
        try{w.dispatchTouchEvent(e);}finally{e.recycle();}
    }
    @Test public void previewThenCommitOnlyOnReleaseWhilePaused(){
        send(0,.3f,.5f);send(2,.55f,.49f);
        assertTrue(seeks.isEmpty());
        assertEquals(View.VISIBLE,w.touch.hint.getVisibility());
        assertEquals("+30 秒    10:30 / 1:30:00",w.touch.hint.getText().toString());
        assertEquals(View.VISIBLE,w.touch.preview.getVisibility());
        assertEquals(1167,w.touch.preview.getProgress());
        position+=2000;
        send(2,.65f,.6f);send(1,.8f,.6f);
        assertEquals(java.util.List.of(660000L),seeks);
        assertEquals(View.GONE,w.touch.preview.getVisibility());
        assertEquals(View.GONE,w.touch.hint.getVisibility());
    }
    @Test public void horizontalSwipeOverVisibleControlsInLandscape(){
        playing=true;
        w.fullscreen();w.video.performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450));
        assertTrue(w.video.isControllerFullyVisible());
        size(800,360);
        send(0,.5f,.5f);send(2,.4f,.5f);send(1,.25f,.5f);
        assertEquals(java.util.List.of(570000L),seeks);
        send(0,.3f,.95f);send(2,.7f,.95f);send(1,.7f,.95f);
        assertEquals(1,seeks.size());
    }
    @Test public void cancellationAndBlockedMediaNeverCommit(){
        send(0,.35f,.5f);send(2,.7f,.5f);send(3,.7f,.5f);
        assertEquals(View.GONE,w.touch.hint.getVisibility());
        send(0,.35f,.5f);send(2,.7f,.5f);send(5,.7f,.5f);send(1,.7f,.5f);
        send(0,.35f,.5f);send(2,.7f,.5f);w.fullscreen();send(1,.7f,.5f);
        seekable=false;
        send(0,.25f,.5f);send(2,.7f,.5f);
        assertTrue(w.touch.hint.getText().toString().contains("不支持"));
        send(1,.7f,.5f);
        duration=C.TIME_UNSET;seekable=true;
        send(0,.25f,.5f);send(2,.7f,.5f);send(1,.7f,.5f);
        assertTrue(seeks.isEmpty());
    }
    @Test public void directionLockTapAndHoldDoNotSeek(){
        send(0,.3f,.5f);send(1,.31f,.5f);
        send(0,.2f,.5f);send(2,.2f,.32f);
        assertTrue(w.touch.hint.getText().toString().contains("亮度"));
        send(1,.7f,.34f);
        send(0,.85f,.5f);send(2,.85f,.62f);
        assertTrue(w.touch.hint.getText().toString().contains("音量"));
        send(1,.3f,.5f);
        w.video.hideController();playing=true;
        send(0,.12f,.5f);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        assertEquals(2f,real.getPlaybackParameters().speed,0f);
        send(1,.45f,.5f);
        assertEquals(1f,real.getPlaybackParameters().speed,0f);
        assertTrue(seeks.isEmpty());
    }
    private void tap(float x){
        send(MotionEvent.ACTION_DOWN,x,.5f);
        send(MotionEvent.ACTION_UP,x,.5f);
    }
    private void advance(int ms){
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }
    @Test public void sideDoubleTapsJumpOnlyOnceWithoutOpeningControls(){
        tap(.18f);advance(90);tap(.19f);
        assertEquals(java.util.List.of(590000L),seeks);
        assertTrue(w.touch.hint.getText().toString().contains("快退"));
        advance(1100);
        assertEquals(View.GONE,w.touch.hint.getVisibility());
        assertFalse(w.video.isControllerFullyVisible());
        tap(.85f);advance(90);tap(.85f);
        assertEquals(java.util.List.of(590000L,610000L),seeks);
        advance(650);
        assertFalse(w.video.isControllerFullyVisible());
        assertFalse(playing);
    }
    @Test public void centerDoubleTapTogglesEvenIfNotSeekable(){
        allowToggle=true;seekable=false;
        tap(.5f);advance(70);tap(.5f);advance(600);
        assertTrue(playing);assertEquals(1,toggles);
        tap(.49f);tap(.5f);
        assertFalse(playing);assertEquals(2,toggles);
        tap(.15f);tap(.15f);
        assertTrue(w.touch.hint.getText().toString().contains("不支持"));
        assertTrue(seeks.isEmpty());
    }
    @Test public void tapAndSwipeDoNotTriggerEachOther(){
        tap(.14f);advance(80);
        send(0,.14f,.5f);send(2,.34f,.5f);send(1,.39f,.5f);
        advance(700);
        assertEquals(java.util.List.of(630000L),seeks);
        assertFalse(w.video.isControllerFullyVisible());
        tap(.12f);advance(850);
        assertTrue(w.video.isControllerFullyVisible());
        tap(.12f);advance(850);
        assertFalse(w.video.isControllerFullyVisible());
        tap(.12f);w.fullscreen();advance(850);
        assertFalse(w.video.isControllerFullyVisible());
    }
    private void lock(){
        w.fullscreen();
        w.video.performClick();
        advance(500);
        assertEquals(View.VISIBLE,w.lockButton.getVisibility());
        w.lockButton.performClick();
        assertTrue(w.locked);
        assertEquals(View.VISIBLE,w.touchShield.getVisibility());
        assertEquals(View.GONE,w.expand.getVisibility());
        assertEquals("解锁",w.lockButton.getText().toString());
    }
    @Test public void lockedScreenBlocksInteractionsAndBackUnlocks(){
        lock();advance(3200);
        assertEquals(View.GONE,w.lockButton.getVisibility());
        w.touchShield.performClick();
        assertEquals(View.VISIBLE,w.lockButton.getVisibility());
        send(0,.25f,.5f);send(2,.55f,.5f);send(1,.75f,.5f);
        tap(.85f);tap(.85f);tap(.5f);tap(.5f);
        assertTrue(seeks.isEmpty());
        assertTrue(w.locked);
        w.back();
        assertFalse(w.locked);
        assertTrue(w.full);
        assertEquals(View.GONE,w.touchShield.getVisibility());
        assertTrue(w.video.getUseController());
        w.back();assertFalse(w.full);
    }
    @Test public void lockButtonPipAndPlaybackFailureRestoreInput(){
        lock();
        w.lockButton.performClick();
        assertFalse(w.locked);assertTrue(w.video.getUseController());
        w.video.performClick();advance(550);w.lockButton.performClick();
        assertTrue(w.locked);
        w.onPictureInPictureModeChanged(true,w.getResources().getConfiguration());
        assertFalse(w.locked);assertFalse(w.video.getUseController());
        assertEquals(View.GONE,w.lockButton.getVisibility());
        w.onPictureInPictureModeChanged(false,w.getResources().getConfiguration());
        assertTrue(w.video.getUseController());
        w.video.performClick();advance(550);w.lockButton.performClick();
        assertTrue(w.locked);
        w.error("test");
        assertFalse(w.locked);
        assertEquals(View.GONE,w.touchShield.getVisibility());
    }
    @Test public void visibleTimelineKeepsNativeDrag(){
        w.video.performClick();advance(600);
        View bar=w.video.findViewById(androidx.media3.ui.R.id.exo_progress);
        assertTrue(bar.isShown());
        int[] origin=new int[2],anchor=new int[2];
        w.frame.getLocationOnScreen(origin);bar.getLocationOnScreen(anchor);
        float y=(anchor[1]+bar.getHeight()/2f-origin[1])/w.frame.getHeight();
        assertTrue(y>0&&y<1);
        send(0,.15f,y);send(2,.65f,y);
        assertFalse(w.touch.tracking);
        send(1,.65f,y);
        assertTrue(seeks.isEmpty());
    }
    @Test public void shortClipsAndBoundaries(){
        assertEquals(0L,Touch.target(500,3600000,-300,600));
        assertEquals(3600000L,Touch.target(3599900,3600000,300,600));
        assertEquals(15000L,Touch.target(10000,20000,100,400));
    }
}
