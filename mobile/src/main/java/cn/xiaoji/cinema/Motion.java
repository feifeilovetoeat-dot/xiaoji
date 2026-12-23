package cn.xiaoji.cinema;

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.*;
import android.view.animation.PathInterpolator; import android.view.animation.Interpolator;
import android.widget.*;
import android.graphics.*;
import static cn.xiaoji.cinema.Library.pref;

/** Shared timing and touch feedback. Keep animation work off the layout path. */
final class Motion {
    static final Interpolator OUT=new PathInterpolator(.18f,.83f,.24f,1);
    static final Interpolator TAB=new PathInterpolator(.2f,.32f,.24f,1);
    static final Interpolator RETURN=new PathInterpolator(.22f,1.28f,.35f,1);
    static final Interpolator IN=new PathInterpolator(.4f,0,1,1);
    static boolean enabled(){
        return ValueAnimator.areAnimatorsEnabled()&&pref!=null&&!pref.getBoolean("reduceMotion",false);
    }
    static void tick(View target){
        if(target.isAttachedToWindow()&&pref.getBoolean("haptics",true))
            target.performHapticFeedback(Build.VERSION.SDK_INT>=27?HapticFeedbackConstants.CLOCK_TICK:HapticFeedbackConstants.VIRTUAL_KEY);
    }
    // Never consume touch. Scroll and pager interception deliver CANCEL to the pressed child.
    private static final View.OnTouchListener PRESS=(v,e)->{
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN&&v.isEnabled()&&enabled()){
            float dp=v.getResources().getDisplayMetrics().density;
            float scale=1f-Math.max(.012f,Math.min(.062f,4.4f*dp/Math.max(1,v.getWidth())));
            v.animate().scaleX(scale).scaleY(scale).setStartDelay(0).setDuration(74).setInterpolator(OUT).start();
        }else if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP){
            if(enabled())v.animate().scaleX(1).scaleY(1).setStartDelay(0).setDuration(a==MotionEvent.ACTION_UP?215:110)
                .setInterpolator(a==MotionEvent.ACTION_UP?RETURN:OUT).start();
            else{v.setScaleX(1);v.setScaleY(1);}
        }
        return false;
    };
    static void press(View view){view.setOnTouchListener(PRESS);}
    static void reveal(View v,float x,float y,long duration){
        if(!enabled())return;
        v.animate().cancel();
        v.setAlpha(0);v.setTranslationX(x);v.setTranslationY(y);
        v.animate().alpha(1).translationX(0).translationY(0).setStartDelay(0).setDuration(duration).setInterpolator(OUT).start();
    }
    static void pulse(View v){
        if(!enabled())return;
        v.setScaleX(.93f);v.setScaleY(.93f);
        v.animate().scaleX(1).scaleY(1).setDuration(260).setInterpolator(RETURN).start();
    }
    static void stagger(LinearLayout rail,int px){
        if(!enabled())return;
        for(int i=0;i<Math.min(9,rail.getChildCount());i+=2){
            View card=rail.getChildAt(i);card.setAlpha(0);card.setTranslationY(px);
            card.animate().alpha(1).translationY(0).setStartDelay(i*16L).setDuration(240).setInterpolator(OUT).start();
        }
    }
    static void swap(FrameLayout deck,View outgoing,View incoming,int direction,boolean detail,int px){
        if(outgoing==null||!enabled()||outgoing.getWidth()==0)return;
        outgoing.animate().cancel();
        outgoing.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        deck.getOverlay().add(outgoing);
        outgoing.animate().alpha(0).translationX(-direction*px*.48f).setInterpolator(IN).setDuration(130)
            .withEndAction(()->deck.getOverlay().remove(outgoing)).start();
        reveal(incoming,direction*px*(detail?2:1),0,detail?260:225);
    }
    /** A single moving highlight rather than a separate animator on every placeholder. */
    static final class Loading extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Matrix matrix=new Matrix();
        final Screen screen;LinearGradient sweep;
        Loading(Screen w){super(w);screen=w;setContentDescription("正在加载");}
        protected void onSizeChanged(int width,int height,int ow,int oh){
            sweep=new LinearGradient(0,0,Math.max(1,width*.76f),0,
                new int[]{screen.DIM,Color.argb(255,Color.red(screen.DIM)+15,Color.green(screen.DIM)+15,Color.blue(screen.DIM)+15),screen.DIM},
                new float[]{0,.5f,1},Shader.TileMode.CLAMP);
        }
        protected void onDraw(Canvas canvas){
            boolean moving=enabled()&&screen.showing;
            if(moving&&sweep!=null){
                float t=(android.os.SystemClock.uptimeMillis()%1450)/1450f;
                matrix.setTranslate((t*2.3f-.86f)*getWidth(),0);
                sweep.setLocalMatrix(matrix);paint.setShader(sweep);
            }else{paint.setShader(null);paint.setColor(screen.DIM);}
            int step=screen.dp(122),r=screen.dp(9);
            for(int x=0;x<getWidth();x+=step)canvas.drawRoundRect(x,0,x+screen.dp(112),getHeight(),r,r,paint);
            if(moving)postInvalidateDelayed(32);
        }
    }
}
