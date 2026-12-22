package cn.xiaoji.cinema;

import android.app.Activity;
import android.graphics.*;
import android.os.Looper;
import android.view.View;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static android.view.View.MeasureSpec.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w1304dp-h600dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class SideFillTest {
    private PlayerView video;
    private SideFill fill;
    private AspectRatioFrameLayout picture;
    private final Frames frames=new Frames();

    private static class Frames implements SideFill.Reader {
        int count;
        boolean fail,delay,closed;
        SideFill.Result pending;
        public void read(EdgeColors colors,SideFill.Result reply){
            count++;
            assertNull(pending);
            Bitmap sample=Bitmap.createBitmap(320,180,Bitmap.Config.ARGB_8888);
            sample.eraseColor(Color.RED);
            Paint paint=new Paint();
            paint.setColor(Color.BLUE);
            new Canvas(sample).drawRect(160,0,320,180,paint);
            colors.update(sample);
            if(delay)pending=reply;else reply.finish(!fail);
        }
        public void close(){closed=true;}
    }

    @Before public void setup(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        video=new PlayerView(a);
        fill=new SideFill(video,frames);
        picture=video.findViewById(androidx.media3.ui.R.id.exo_content_frame);
        a.setContentView(video);
        advance(20);
        layout(16f/9);
        fill.setActive(true);
    }
    @After public void close(){fill.release();}
    private void advance(int ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private void layout(float ratio){
        picture.setAspectRatio(ratio);
        video.measure(makeMeasureSpec(1304,EXACTLY),makeMeasureSpec(600,EXACTLY));
        video.layout(0,0,1304,600);
    }
    private Bitmap draw(){
        Bitmap view=Bitmap.createBitmap(fill.getWidth(),fill.getHeight(),Bitmap.Config.ARGB_8888);
        view.eraseColor(Color.GREEN);
        fill.draw(new Canvas(view));
        return view;
    }
    @Test public void fillsOnlyBarsWithCorrectSides(){
        advance(1);assertEquals(0,frames.count);
        fill.firstFrame();advance(1);
        Bitmap view=draw();
        assertEquals(1,frames.count);
        assertFalse(fill.isClickable());
        assertTrue(video.indexOfChild(fill)<video.indexOfChild(picture));
        assertTrue(Color.red(view.getPixel(0,200))>185);
        assertEquals(Color.RED,view.getPixel(picture.getLeft()-1,200));
        assertEquals(Color.BLUE,view.getPixel(picture.getRight(),200));
        assertTrue(Color.blue(view.getPixel(view.getWidth()-1,200))>185);
        for(int x=picture.getLeft();x<picture.getRight();x++)assertEquals(Color.GREEN,view.getPixel(x,200));
        fill.setActive(false);
        assertEquals(Color.GREEN,draw().getPixel(0,200));
    }
    @Test public void seamBlendsAcrossTheJoinBelowSubtitles(){
        fill.firstFrame();advance(1);
        Bitmap view=draw();
        Canvas canvas=new Canvas(view);
        int left=picture.getLeft(),right=picture.getRight();
        canvas.translate(left,0);
        View overlay=picture.getChildAt(picture.indexOfChild(video.getVideoSurfaceView())+1);
        assertTrue(picture.indexOfChild(overlay)<picture.indexOfChild(video.getSubtitleView()));
        assertFalse(overlay.isClickable());
        overlay.draw(canvas);
        // The simulated live picture is pure green, intentionally different from the strips.
        assertEquals(view.getPixel(left-1,200),view.getPixel(left,200));
        assertEquals(view.getPixel(right-1,200),view.getPixel(right,200));
        for(int i=0;i<36;i++){
            int a=Color.green(view.getPixel(left+i,200));
            int b=Color.green(view.getPixel(left+i+1,200));
            assertTrue(a<=b && b-a<22);
            assertEquals(a,Color.green(view.getPixel(right-1-i,200)),1);
        }
        assertEquals(Color.GREEN,view.getPixel(left+31,200));
        assertEquals(Color.GREEN,view.getPixel(right-32,200));
        fill.setActive(false);
        view.eraseColor(Color.GREEN);
        overlay.draw(canvas);
        assertEquals(Color.GREEN,view.getPixel(left,200));
    }

    @Test public void noCopyWithoutSideBarsOrWhenDisabled(){
        layout(2.39f);fill.firstFrame();advance(1);assertEquals(0,frames.count);
        layout(1304f/600);advance(1);assertEquals(0,frames.count);
        layout(4f/3);advance(1);assertEquals(1,frames.count);
        fill.setActive(false);fill.setPlaying(true);advance(300);
        assertEquals(1,frames.count);
    }
    @Test public void pauseFreezesAndSwitchDiscardsStaleFrame(){
        fill.firstFrame();fill.setPlaying(true);advance(180);
        assertTrue(frames.count>=2);
        fill.setPlaying(false);advance(100);int paused=frames.count;advance(300);
        assertEquals(paused,frames.count);
        assertTrue(Color.red(draw().getPixel(0,150))>185);
        frames.delay=true;
        fill.setPlaying(true);advance(100);assertNotNull(frames.pending);
        fill.reset();frames.pending.finish(true);frames.pending=null;advance(100);
        assertEquals(Color.GREEN,draw().getPixel(0,150));
        frames.delay=false;fill.firstFrame();advance(1);
        assertTrue(Color.red(draw().getPixel(0,150))>185);
        fill.release();assertTrue(frames.closed);int released=frames.count;
        advance(300);assertEquals(released,frames.count);
    }
    @Test public void failedReadBacksOffAndResetAllowsAnotherSource(){
        frames.fail=true;fill.firstFrame();fill.setPlaying(true);advance(1200);
        assertEquals(3,frames.count);assertEquals(Color.GREEN,draw().getPixel(0,50));
        frames.fail=false;fill.reset();fill.firstFrame();advance(1);
        assertEquals(4,frames.count);assertTrue(Color.red(draw().getPixel(0,50))>185);
    }
}
