package cn.xiaoji.cinema;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import androidx.media3.ui.PlayerView;

/** Draws the sides and a narrow crossfade beneath the captions and controls. */
@android.annotation.SuppressLint("ViewConstructor") // Attached to an existing video surface.
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class SideFill extends View {
    private static final int WIDTH=320, HEIGHT=180, PERIOD_MS=34;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable tick=this::capture;
    private final FrameLayout picture;
    private final View transition;
    private final Reader reader;
    private EdgeColors colors;
    private boolean active,rendered,playing,visibleFrame,busy,closed;
    private int generation,failures;

    SideFill(PlayerView video){
        this(video,new SurfaceReader(video));
    }
    SideFill(PlayerView video,Reader reader){
        super(video.getContext());
        this.reader=reader;
        picture=video.findViewById(androidx.media3.ui.R.id.exo_content_frame);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        // SurfaceView clears a hole through views below it. Place the narrow
        // overlap immediately above the surface, still behind Media3 subtitles.
        transition=new View(video.getContext()){
            @Override protected void onDraw(Canvas canvas){
                if(visibleFrame && eligible()){
                    colors.drawOverlap(canvas,getWidth(),getHeight(),margin());
                }
            }
        };
        transition.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        picture.addView(transition,picture.indexOfChild(video.getVideoSurfaceView())+1,
            new FrameLayout.LayoutParams(-1,-1));
        video.addView(this,0,new FrameLayout.LayoutParams(-1,-1));
        OnLayoutChangeListener resize=(v,l,t,r,b,ol,ot,or,ob)->refresh();
        picture.addOnLayoutChangeListener(resize);
        addOnLayoutChangeListener(resize);
    }
    private int margin(){return Math.min(picture.getLeft(),getWidth()-picture.getRight());}
    private void redraw(){
        invalidate();
        transition.invalidate();
    }
    void setActive(boolean enabled){
        if(active==enabled)return;
        active=enabled;
        refresh();
    }
    void reset(){
        rendered=false;
        refresh();
    }
    void firstFrame(){
        rendered=true;
        refresh();
    }
    void setPlaying(boolean value){
        playing=value;
        // Discard any sample started before the pause, then capture the settled frame.
        if(!value && busy)generation++;
        schedule(value?0:50);
    }
    private boolean eligible(){
        return !closed && active && rendered && isAttachedToWindow() && getWindowVisibility()==VISIBLE
            && getWidth()>getHeight() && picture.getWidth()>0 && picture.getLeft()>1
            && getWidth()-picture.getRight()>1 && picture.getHeight()==getHeight();
    }
    private void refresh(){
        generation++;
        failures=0;
        visibleFrame=false;
        redraw();
        schedule(0);
    }
    private void schedule(long delay){
        ui.removeCallbacks(tick);
        if(!busy && eligible() && failures<3)ui.postDelayed(tick,delay);
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        refresh();
    }
    @Override protected void onDetachedFromWindow(){
        super.onDetachedFromWindow();
        ui.removeCallbacks(tick);
        generation++;
        visibleFrame=false;
    }
    void release(){
        closed=true;
        refresh();
        reader.close();
    }
    private void capture(){
        if(busy||!eligible())return;
        if(colors==null)colors=new EdgeColors(WIDTH,HEIGHT,36);
        int token=generation;
        long start=SystemClock.uptimeMillis();
        busy=true;
        reader.read(colors,success->{
            busy=false;
            if(closed)return;
            // A source switch or rotation may have invalidated an in-flight copy.
            if(token!=generation){schedule(0);return;}
            if(!eligible())return;
            if(!success){
                if(++failures>=3){visibleFrame=false;redraw();}
                else schedule(180);
                return;
            }
            failures=0;
            colors.publish();
            visibleFrame=true;
            redraw();
            if(playing)schedule(Math.max(8,PERIOD_MS-(SystemClock.uptimeMillis()-start)));
        });
    }
    @Override protected void onDraw(Canvas canvas){
        if(visibleFrame && eligible())colors.draw(canvas,picture.getLeft(),picture.getRight(),getWidth(),getHeight());
    }

    interface Result {void finish(boolean success);}
    interface Reader {
        void read(EdgeColors target,Result callback);
        void close();
    }

    // One downscaled copy at a time. No window capture, storage or network access.
    private static final class SurfaceReader implements Reader {
        final SurfaceView surface;
        final Handler main=new Handler(Looper.getMainLooper());
        HandlerThread thread;
        Handler worker;
        Bitmap frame;
        SurfaceReader(PlayerView video){
            surface=video.getVideoSurfaceView() instanceof SurfaceView sv?sv:null;
        }
        public void read(EdgeColors target,Result callback){
            if(surface==null){callback.finish(false);return;}
            Surface source=surface.getHolder().getSurface();
            if(source==null||!source.isValid()){callback.finish(false);return;}
            if(thread==null){
                thread=new HandlerThread("Xiaoji-edges",android.os.Process.THREAD_PRIORITY_BACKGROUND);
                thread.start();
                worker=new Handler(thread.getLooper());
            }
            worker.post(()->{
                if(frame==null)frame=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
                try{
                    PixelCopy.request(source,frame,status->{
                        boolean ok=status==PixelCopy.SUCCESS;
                        if(ok)target.update(frame);
                        main.post(()->callback.finish(ok));
                    },worker);
                }catch(IllegalArgumentException|IllegalStateException e){
                    // Surface destroyed during rotation, or a protected frame.
                    main.post(()->callback.finish(false));
                }
            });
        }
        public void close(){
            if(thread!=null)thread.quitSafely();
        }
    }
}
