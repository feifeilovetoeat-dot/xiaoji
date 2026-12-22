package cn.xiaoji.cinema;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import android.graphics.*;
import cn.xiaoji.cinema.Library.Movie;
import android.graphics.drawable.*;
import android.content.*;
import android.text.*;
import android.util.TypedValue;
import android.window.OnBackInvokedDispatcher;
import androidx.core.graphics.PathParser;
import com.bumptech.glide.Glide;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

abstract class Screen extends Activity {
    static final int W=-1,H=-2,RED=0xffff3046,MUTE=0xffa6a6af,DIM=0xff232327,BG=0xff080809;
    static final String[] paths={
        "M3 10L12 2L21 10V21H15V14H9V21H3Z",
        "M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z",
        "M5 3H19V22L12 17L5 22Z",
        "M12 3a4 4 0 1 0 0.01 0M4 21Q4 14 12 14Q20 14 20 21Z",
        "M10.5 2.5a8 8 0 1 0 0.01 0M16.5 16.5L22 22",
        "M15 4L7 12L15 20","M9 5L16 12L9 19","M5 3L21 12L5 21Z",
        "M3 9V4H9M15 4H21V9M21 15V20H15M9 20H3V15",
        "M4 12H20M12 4V20","M3 12L9 18L21 5"
    };
    FrameLayout root;
    int top=0,bottom=0;
    boolean showing=true;
    float unit;
    int dp(float n){return Math.round(n*unit);}
    int width(){return (int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);}
    int size(int n){return n<0?n:dp(n);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Library.init(this);
        android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();
        unit=Math.min(metrics.widthPixels/1152f,metrics.heightPixels/648f);
        getWindow().getDecorView().setSystemUiVisibility(5894);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);

        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        root=new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            top=i.getSystemWindowInsetTop();bottom=i.getSystemWindowInsetBottom();
            if(insets())root.setPadding(i.getSystemWindowInsetLeft(),top,i.getSystemWindowInsetRight(),bottom);
            return i;
        });
        setContentView(root);
    }
    boolean insets(){return false;}
    void back(){finish();}
    // API 33+ registers the platform OnBackInvokedDispatcher in onCreate. This is the pre-33 fallback.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){back();}
    @Override protected void onResume(){super.onResume();showing=true;}
    @Override protected void onPause(){showing=false;super.onPause();}
    boolean gone(){return isDestroyed()||isFinishing();}
    GradientDrawable rounded(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void add(ViewGroup p,View v,int w,int h){p.addView(v,size(w),size(h));}
    void flex(LinearLayout p,View v,int h){p.addView(v,new LinearLayout.LayoutParams(0,size(h),1));}
    void gap(LinearLayout l,int n){add(l,new Space(this),n,n);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void layer(FrameLayout p,View v,int w,int h,int gravity,int x,int y){
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(size(w),size(h),gravity);
        if((gravity&7)==Gravity.RIGHT)lp.rightMargin=dp(x);else lp.leftMargin=dp(x);
        if((gravity&112)==Gravity.BOTTOM)lp.bottomMargin=dp(y);else lp.topMargin=dp(y);
        p.addView(v,lp);
    }
    TextView text(String s,int sp,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s);t.setTextColor(color);t.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(sp));
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);return t;
    }
    TextView single(String s,int sp,int color,boolean bold){
        TextView t=text(s,sp,color,bold);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    void click(View v,Runnable r){
        v.setFocusable(true);
        v.setOnClickListener(b->r.run());
    }
    void focusButton(TextView b,int bg,int fg){
        StateListDrawable shapes=new StateListDrawable();
        GradientDrawable active=rounded(0xffe81733,8);active.setStroke(dp(2),0xffffeaec);
        shapes.addState(new int[]{android.R.attr.state_focused},active);
        shapes.addState(new int[]{android.R.attr.state_pressed},rounded(RED,8));
        shapes.addState(new int[0],rounded(bg,8));
        b.setBackground(shapes);
        b.setTextColor(new android.content.res.ColorStateList(new int[][]{
            {android.R.attr.state_focused},{android.R.attr.state_pressed},{}},new int[]{W,W,fg}));
    }
    void focusField(EditText input){
        input.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(18));
        StateListDrawable sel=new StateListDrawable();
        GradientDrawable focus=rounded(0xff25252a,9);focus.setStroke(dp(2),W);
        sel.addState(new int[]{android.R.attr.state_focused},focus);
        sel.addState(new int[0],rounded(DIM,9));input.setBackground(sel);pad(input,16,0);
    }
    private TvPinyin dictionary;
    TvPinyin dictionary(){
        if(dictionary==null){
            try {
                dictionary=new TvPinyin(new java.io.InputStreamReader(
                        getAssets().open("tv-pinyin.txt"),java.nio.charset.StandardCharsets.UTF_8));
            }catch(java.io.IOException e){throw new IllegalStateException("Cannot read keyboard data",e);}
        }
        for(Movie m:saved("recent"))dictionary.title(m.title);
        for(Movie m:saved("fav"))dictionary.title(m.title);
        for(Movie m:picks)dictionary.title(m.title);
        dictionary.defaults();
        return dictionary;
    }
    void keyboard(EditText input,boolean uri,Runnable submit){
        input.setShowSoftInputOnFocus(false);
        input.setOnClickListener(v->{
            input.setShowSoftInputOnFocus(false);
            new TvKeyboard(this,input,uri,submit).show();
        });
        input.setOnFocusChangeListener((v,focused)->{
            if(!focused)input.setShowSoftInputOnFocus(false);
        });
    }
    @Override public void onWindowFocusChanged(boolean yes){
        super.onWindowFocusChanged(yes);
        if(yes)getWindow().getDecorView().setSystemUiVisibility(5894);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent key){
        int k=key.getKeyCode();
        if((k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN)&&getCurrentFocus() instanceof EditText){
            View current=getCurrentFocus();
            int direction=k==KeyEvent.KEYCODE_DPAD_UP?View.FOCUS_UP:View.FOCUS_DOWN;
            View target=current.focusSearch(direction);
            if(target!=null&&key.getAction()==KeyEvent.ACTION_DOWN){target.requestFocus();return true;}
        }
        if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||
                k==KeyEvent.KEYCODE_NUMPAD_ENTER||k==KeyEvent.KEYCODE_BUTTON_A){
            View focus=getCurrentFocus();
            if(focus instanceof EditText&&(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_BUTTON_A||!((EditText)focus).getShowSoftInputOnFocus())){
                if(key.getAction()==KeyEvent.ACTION_UP&&!key.isCanceled())focus.performClick();
                return true;
            }
        }
        if(k==KeyEvent.KEYCODE_ENTER || k==KeyEvent.KEYCODE_NUMPAD_ENTER){
            View v=getCurrentFocus();
            if(v!=null && !(v instanceof EditText) && v.isClickable()){
                if(key.getAction()==KeyEvent.ACTION_UP)v.performClick();return true;
            }
        }
        return super.dispatchKeyEvent(key);
    }
    TextView button(String title,int bg,int fg,Runnable r){
        TextView b=single(title,17,fg,true);pad(b,14,0);b.setGravity(Gravity.CENTER);
        focusButton(b,bg,fg);
        click(b,r);return b;
    }
    View icon(int id,int color,int iconSize,String name,Runnable r){
        View v=new View(this){
            final Path path=PathParser.createPathFromPathData(paths[id]);
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                float s=dp(iconSize)/24f;
                c.translate((getWidth()-dp(iconSize))/2f,(getHeight()-dp(iconSize))/2f);c.scale(s,s);
                paint.setStyle(id==7||id==0&&color==RED?Paint.Style.FILL_AND_STROKE:Paint.Style.STROKE);
                paint.setStrokeWidth(2);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(color);c.drawPath(path,paint);
            }};
        if(r!=null){StateListDrawable state=new StateListDrawable();state.addState(new int[]{android.R.attr.state_focused},rounded(RED,9));v.setBackground(state);click(v,r);v.setContentDescription(name);}return v;
    }
    ImageView cat(){ImageView i=new ImageView(this);i.setImageResource(R.drawable.calico);i.setContentDescription("小集");return i;}
    void picture(ImageView v,String pic){
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if(!gone())Glide.with(this).load(pic).centerCrop().placeholder(new ColorDrawable(DIM)).error(R.drawable.calico).into(v);
    }
    View fade(int... colors){View v=new View(this);v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors));return v;}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void watch(Movie m,boolean auto){
        startActivity(new Intent(this,Watch.class).putExtra("movie",m.stub().toString()).putExtra("auto",auto));
    }
    HorizontalScrollView strip(LinearLayout content){
        HorizontalScrollView h=new HorizontalScrollView(this);h.setHorizontalScrollBarEnabled(false);h.setFocusable(false);h.setSmoothScrollingEnabled(false);h.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        h.addView(content);return h;
    }
    void saveToggle(Movie m,TextView button){
        boolean yes=!favorite(m);save("fav",m,yes);
        button.setText(yes?"✓  已收藏":"＋  收藏");toast(yes?"已加入收藏":"已取消收藏");
    }
}
