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
    static final int W=-1,H=-2;
    int RED,MUTE,DIM,BG,PANEL,ON,theme;
    static final String[] skins={"经典影院","极致黑","三花暖橘"};
    static final int[] tones={0xffff495e,0xfffa4057,0xffff995c};
    void palette(){
        theme=Math.min(2,Math.max(0,pref.getInt("skin",2)));
        RED=tones[theme];ON=0xff100e10;
        BG=theme==1?0xff000000:theme==2?0xff0b0c0f:0xff0e0d12;
        DIM=theme==1?0xff1c1c1c:0xff24262c;
        PANEL=theme==1?0xff101010:0xff191b20;
        MUTE=0xffa9adb8;
        getWindow().setNavigationBarColor(BG);
    }
    int tint(int alpha){return (RED&0xffffff)|(alpha<<24);}
    void night(){
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        getWindow().getDecorView().setAlpha(pref.getBoolean("night",false)&&(hour>=22||hour<6)?.84f:1f);
    }
    static final String[] paths={
        "M3 10L12 2L21 10V21H15V14H9V21H3Z",
        "M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z",
        "M5 3H19V22L12 17L5 22Z",
        "M12 3a4 4 0 1 0 0.01 0M4 21Q4 14 12 14Q20 14 20 21Z",
        "M10.5 2.5a8 8 0 1 0 0.01 0M16.5 16.5L22 22",
        "M15 4L7 12L15 20","M9 5L16 12L9 19","M5 3L21 12L5 21Z",
        "M3 9V4H9M15 4H21V9M21 15V20H15M9 20H3V15",
        "M4 12H20M12 4V20","M3 12L9 18L21 5","M3 7V4H21V19H14M3 10A9 9 0 0 1 12 19M3 14A5 5 0 0 1 8 19M3 18L4 19",
        "M12 4v16M4 12h16","M12 2v13M6 10l6 6 6-6M3 15v5h18v-5",
        "M2 4h20v16H2ZM11 11h8v6h-8Z","M4 12h.4M12 12h.4M20 12h.4",
        "M2 7l10-5 10 5-10 5ZM2 12l10 5 10-5M2 17l10 5 10-5",
        "M6 6l12 12M18 6L6 18","M4 12l5 5 11-11","M4 12v7M9 6v13M14 10v9M19 4v15",
        "M3 9h6V3M15 3v6h6M3 15h6v6M15 21v-6h6","M6 4l11 8-11 8ZM20 4v16",
        "M4 10h16v11H4ZM8 10V7a4 4 0 0 1 8 0v3M12 14v3",
        "M3 3h18v18H3ZM3 10h18M9 3l-4 7M16 3l-4 7",
        "M3 16a10 10 0 1 1 18 0M12 13l5-6M10 14a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
        "M2 5h20v14H2ZM6 10v4M10 8v8M14 8v8M18 10v4",
        "M2 5h20v14H2ZM6 11h4M14 11h4M6 15h12",
        "M3 5h18v14H3ZM8 9l-3 3 3 3M16 9l3 3-3 3",
        "M4 6h16M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7M14 10v7",
        "M4 12h16",
        "M3 12h18M7 8l-4 4 4 4m10-8 4 4-4 4",
        "M3 12a9 9 0 1 0 3-6l-3 3M3 4v5h5M12 7v5l3 2"
    };
    FrameLayout root;
    int top=0,bottom=0;
    boolean showing=true,launching,interacting;
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)interacting=true;
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)interacting=false;
        return super.dispatchTouchEvent(event);
    }
    View notice;
    final Runnable hideNotice=()->dismissNotice(false);
    void dismissNotice(boolean immediate){
        main.removeCallbacks(hideNotice);
        View v=notice;notice=null;
        if(v==null)return;
        if(immediate||!Motion.enabled()){v.animate().cancel();root.removeView(v);return;}
        v.animate().alpha(0).translationY(dp(10)).setDuration(155).setInterpolator(Motion.IN)
            .withEndAction(()->root.removeView(v)).start();
    }
    void notice(String message,String label,Runnable action){
        if(gone()||!showing)return;
        dismissNotice(true);
        LinearLayout bar=row();notice=bar;
        bar.setGravity(Gravity.CENTER_VERTICAL);bar.setElevation(dp(9));
        var bg=rounded(PANEL,17);bg.setStroke(dp(1),0x28ffffff);bar.setBackground(bg);
        pad(bar,15,7);
        View mark=new View(this);mark.setBackground(rounded(RED,3));add(bar,mark,4,22);gap(bar,11);
        TextView msg=text(message,14,W,true);msg.setMaxLines(3);msg.setMinimumHeight(dp(35));flex(bar,msg,H);
        if(action!=null){
            gap(bar,6);TextView undo=button(label,0,RED,()->{dismissNotice(true);action.run();});
            pad(undo,7,0);add(bar,undo,H,44);
        }
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(Math.min(dp(460),getResources().getDisplayMetrics().widthPixels-dp(32)),H,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        lp.bottomMargin=dp(this instanceof Main?78:24);root.addView(bar,lp);
        Motion.reveal(bar,0,dp(13),210);bar.announceForAccessibility(message);
        int timeout=action==null?2100:4350;
        if(Build.VERSION.SDK_INT>=29)timeout=getSystemService(android.view.accessibility.AccessibilityManager.class)
            .getRecommendedTimeoutMillis(timeout,android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT|android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS);
        main.postDelayed(hideNotice,timeout);
    }
    void launch(Intent intent){
        if(launching||gone())return;
        launching=true;
        try{
            startActivity(intent);
            if(Build.VERSION.SDK_INT<34&&Motion.enabled())overridePendingTransition(R.anim.detail_in,R.anim.parent_out);
        }catch(RuntimeException e){launching=false;throw e;}
    }
    @Override public void finish(){
        super.finish();
        if(Build.VERSION.SDK_INT<34&&Motion.enabled()&&!(this instanceof Main))overridePendingTransition(R.anim.parent_in,R.anim.detail_out);
    }
    int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int width(){return (int)(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density);}
    int size(int n){return n<0?n:dp(n);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        Library.init(this);palette();
        if(Build.VERSION.SDK_INT>=34&&Motion.enabled()&&!(this instanceof Main)){
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN,R.anim.detail_in,R.anim.parent_out);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE,R.anim.parent_in,R.anim.detail_out);
        }
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(1792);
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        root=new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,i)->{
            top=i.getSystemWindowInsetTop();bottom=i.getSystemWindowInsetBottom();
            if(insets())root.setPadding(i.getSystemWindowInsetLeft(),contentTop(),i.getSystemWindowInsetRight(),bottom);
            else root.setPadding(0,0,0,0);
            return i;
        });
        setContentView(root);
    }
    int contentTop(){return top;}
    boolean insets(){return true;}
    void back(){finish();}
    // API 33+ registers the platform OnBackInvokedDispatcher in onCreate. This is the pre-33 fallback.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){back();}
    @Override protected void onResume(){super.onResume();showing=true;launching=false;night();}
    @Override protected void onPause(){showing=false;interacting=false;dismissNotice(true);super.onPause();}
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
        TextView t=new TextView(this); t.setText(s);t.setTextColor(color);t.setTextSize(sp);
        t.setIncludeFontPadding(false);t.setGravity(Gravity.CENTER_VERTICAL);
        if(bold&&sp<17)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        else t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);
        return t;
    }
    TextView single(String s,int sp,int color,boolean bold){
        TextView t=text(s,sp,color,bold);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    void click(View v,Runnable r){
        Motion.press(v);
        v.setOnClickListener(b->r.run());
    }
    // The same optical size for both actions, independent of vendor emoji fonts.
    CharSequence playback(String label,boolean pause){
        SpannableString s=new SpannableString("\uFFFC  "+label);
        s.setSpan(new android.text.style.ReplacementSpan(){
            final Path shape=PathParser.createPathFromPathData(pause
                ?"M5 4H10V20H5ZM14 4H19V20H14Z"
                :"M5 4Q5 1 8 3L21 10Q24 12 21 14L8 21Q5 23 5 20Z");
            public int getSize(Paint p,CharSequence text,int start,int end,Paint.FontMetricsInt fm){
                return Math.round(p.getTextSize()*1.1f);
            }
            public void draw(Canvas c,CharSequence text,int start,int end,float x,int top,int y,int bottom,Paint paint){
                float size=paint.getTextSize()*1.1f;
                c.save();c.translate(x,y+(paint.ascent()+paint.descent()-size)/2);
                c.scale(size/24,size/24);c.drawPath(shape,paint);c.restore();
            }
        },0,1,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }
    TextView button(CharSequence title,int bg,int fg,Runnable r){
        TextView b=single("",14,bg==RED&&fg==W?ON:fg,true);b.setText(title);pad(b,14,0);b.setGravity(Gravity.CENTER);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x40aaaaaa),rounded(bg,13),null));
        click(b,r);return b;
    }
    View icon(int id,int color,int iconSize,String name,Runnable r){
        View v=new View(this){
            final Path path=PathParser.createPathFromPathData(paths[id]);
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            protected void onDraw(Canvas c){
                float s=dp(iconSize)/24f;
                c.translate((getWidth()-dp(iconSize))/2f,(getHeight()-dp(iconSize))/2f);c.scale(s,s);
                paint.setStyle(id==7||id==0&&(color==RED||isSelected())||id==2&&isSelected()?Paint.Style.FILL_AND_STROKE:Paint.Style.STROKE);
                paint.setStrokeWidth(id==15?3.4f:1.75f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(id<=3&&isSelected()?RED:color);c.drawPath(path,paint);
            }};
        if(r!=null){click(v,r);v.setContentDescription(name);}return v;
    }
    ImageView cat(){ImageView i=new ImageView(this);i.setImageResource(R.drawable.calico);i.setContentDescription("小集");return i;}
    Drawable missingCover(){
        GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{androidx.core.graphics.ColorUtils.blendARGB(PANEL,RED,.14f),DIM,BG});
        return new LayerDrawable(new Drawable[]{shade,getDrawable(R.drawable.calico)}){
            // Fill the tile independently of the poster aspect ratio and keep the mark small.
            @Override public int getIntrinsicWidth(){return -1;}
            @Override public int getIntrinsicHeight(){return -1;}
            @Override protected void onBoundsChange(Rect box){
                super.onBoundsChange(box);
                int half=Math.min(dp(35),Math.min(box.width(),box.height())/6);
                int x=box.centerX(),y=box.centerY();
                getDrawable(1).setBounds(x-half,y-half,x+half,y+half);
            }
        };
    }
    void picture(ImageView v,String pic){
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if(gone())return;
        if(TextUtils.isEmpty(pic)){v.setImageDrawable(missingCover());return;}
        var request=Glide.with(this).load(pic).centerCrop().placeholder(new ColorDrawable(DIM)).error(missingCover());
        if(Motion.enabled())request=request.transition(com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions.withCrossFade(190));
        request.into(v);
    }
    View fade(int... colors){View v=new View(this);v.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors));return v;}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void watch(Movie m,boolean auto){
        launch(new Intent(this,Watch.class).putExtra("movie",m.stub().toString()).putExtra("auto",auto));
    }
    HorizontalScrollView strip(LinearLayout content){
        HorizontalScrollView h=new HorizontalScrollView(this);h.setHorizontalScrollBarEnabled(false);
        h.addView(content);return h;
    }
    void saveToggle(Movie m,TextView button){
        boolean yes=!favorite(m);save("fav",m,yes);
        Motion.tick(button);Motion.pulse(button);
        notice(yes?"已收藏《"+m.title+"》":"已取消收藏《"+m.title+"》","撤销",()->{
            save("fav",m,!yes);
            if(this instanceof Main home&&home.hero!=null)home.hero.refresh();
            Motion.pulse(button);
        });
    }

    static String clock(long ms){
        long n=Math.max(0,ms/1000);
        return (n>=3600?n/3600+":":"")+String.format(Locale.ROOT,"%02d:%02d",n/60%60,n%60);
    }
    TextView chip(String label,int color){
        TextView t=single(label,12,color,true);pad(t,7,3);
        t.setBackground(rounded(0x17ffffff,5));return t;
    }
    LinearLayout action(int iconId,String title,Runnable onTap){
        LinearLayout a=col();a.setGravity(Gravity.CENTER);add(a,icon(iconId,0xfff0f0f2,21,title,null),26,24);
        gap(a,5);add(a,single(title,12,0xffcbced5,false),H,H);click(a,onTap);a.setContentDescription(title);return a;
    }
    LinearLayout gridRow(LinearLayout parent){
        LinearLayout line=row();add(parent,line,W,H);gap(parent,8);return line;
    }
    // Keep menus and destructive confirmations on the same themed surface.
    Pane confirm(String title,String detail,String action,boolean destructive,Runnable accept){
        Pane sheet=new Pane(title);
        sheet.note(detail);
        LinearLayout line=row();gap(sheet.foot,12);add(sheet.foot,line,W,48);
        flex(line,button("取消",DIM,W,sheet::dismiss),W);gap(line,10);
        int color=destructive?0xffff7884:RED;
        flex(line,button(action,color,destructive?0xff3a070f:ON,()->{sheet.dismiss();accept.run();}),W);
        sheet.open();return sheet;
    }
    Pane options(String title,String[] labels,int selected,int columns,java.util.function.IntConsumer pick){
        Pane sheet=new Pane(title);
        sheet.options(labels,selected,columns,pick);
        sheet.open();return sheet;
    }
    final class Pane extends Dialog {
        final LinearLayout content=col(),head=row(),foot=col();
        final ScrollView area=new ScrollView(Screen.this);
        final boolean side=width()>getResources().getConfiguration().screenHeightDp;
        final int maxHeight=(int)(getResources().getDisplayMetrics().heightPixels*(side?.94f:.86f));
        final int available=Math.min(dp(side?410:520),getResources().getDisplayMetrics().widthPixels-dp(side?36:0));
        View initial;
        float startY;
        boolean canDrag,dragging,touching;
        float startX;
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            View panel=(View)head.getParent();
            int action=event.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                touching=true;
                startX=event.getRawX();startY=event.getRawY();
                int[] origin=new int[2];head.getLocationOnScreen(origin);
                canDrag=startY<=origin[1]+head.getHeight()&&event.getX()>=0&&event.getX()<panel.getWidth();
                dragging=false;
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)touching=false;
            if(canDrag){
                float dx=event.getRawX()-startX,dy=event.getRawY()-startY;
                float displacement=side?dx:dy,cross=side?dy:dx;
                if(!dragging&&action==MotionEvent.ACTION_MOVE){
                    if(Math.abs(cross)>dp(10)&&Math.abs(cross)>Math.abs(displacement)||displacement< -dp(10))canDrag=false;
                    if(canDrag&&displacement>dp(10)){
                        MotionEvent end=MotionEvent.obtain(event);end.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(end);end.recycle();dragging=true;
                        panel.animate().cancel();
                    }
                }
                if(dragging){
                    float travel=Math.max(0,displacement);
                    if(side)panel.setTranslationX(travel);else panel.setTranslationY(travel);
                    if(!touching){
                        canDrag=false;dragging=false;
                        float threshold=Math.min(dp(82),(side?panel.getWidth():panel.getHeight())*.29f);
                        if(action==MotionEvent.ACTION_UP&&travel>threshold)cancel();
                        else if(Motion.enabled())panel.animate().translationY(0).translationX(0).setDuration(195).setInterpolator(Motion.OUT).start();
                        else {panel.setTranslationY(0);panel.setTranslationX(0);}
                    }
                    return true;
                }
            }
            return super.dispatchTouchEvent(event);
        }
        Pane(String title){
            super(Screen.this,android.R.style.Theme_Material_NoActionBar);
            requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout panel=new LinearLayout(Screen.this){
                protected void onMeasure(int w,int h){
                    int cap=MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?maxHeight:Math.min(maxHeight,MeasureSpec.getSize(h));
                    super.onMeasure(w,MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST));
                }
            };
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setFocusableInTouchMode(true);panel.requestFocus();
            GradientDrawable panelBg=rounded(PANEL,23);
            if(!side){
                float r=dp(23);
                panelBg.setCornerRadii(new float[]{r,r,r,r,0,0,0,0});
            }
            panelBg.setStroke(1,0x22ffffff);panel.setBackground(panelBg);
            panel.setPadding(dp(20),dp(9),dp(20),dp(16));
            if(Build.VERSION.SDK_INT>=35)panel.setOnApplyWindowInsetsListener((v,i)->{
                int safe=i.getInsets(WindowInsets.Type.navigationBars()).bottom;
                v.setPadding(dp(20),dp(9),dp(20),dp(16)+safe);return i;
            });
            if(!side){
                View dash=new View(Screen.this);dash.setBackground(rounded(0x45ffffff,3));
                LinearLayout.LayoutParams grip=new LinearLayout.LayoutParams(dp(32),dp(4));grip.gravity=Gravity.CENTER_HORIZONTAL;
                panel.addView(dash,grip);gap(panel,6);
            }
            flex(head,single(title,19,W,true),48);add(panel,head,W,H);gap(panel,4);
            area.setVerticalScrollBarEnabled(false);area.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
            add(area,content,W,H);
            panel.addView(area,new LinearLayout.LayoutParams(W,H,1));add(panel,foot,W,H);
            setContentView(panel);setCanceledOnTouchOutside(true);
            Window win=getWindow();win.setBackgroundDrawable(new ColorDrawable(0));
            win.setGravity(side?Gravity.RIGHT|Gravity.CENTER_VERTICAL:Gravity.BOTTOM);
            if(side){WindowManager.LayoutParams a=win.getAttributes();a.x=dp(16);win.setAttributes(a);}
            win.setDimAmount(side?.31f:.42f);win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            win.setWindowAnimations(!Motion.enabled()?0:side?R.style.Motion_side:R.style.Motion_sheet);
            win.setNavigationBarColor(PANEL);
        }
        TextView note(String message){
            TextView t=text(message,13,MUTE,false);t.setLineSpacing(dp(3),1);
            t.setPadding(dp(1),dp(2),dp(1),dp(13));add(content,t,W,H);return t;
        }
        float getPaintWidth(String value,int size){
            Paint p=new Paint();p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,size,getResources().getDisplayMetrics()));
            return p.measureText(value);
        }
        void entry(int symbol,String title,String detail,boolean selected,boolean onward,Runnable action){
            LinearLayout cell=row();pad(cell,2,8);cell.setMinimumHeight(dp(54));
            cell.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x1affffff),
                    rounded(selected?tint(16):0,10),null));
            if(symbol>=0){add(cell,icon(symbol,selected?RED:0xffe6e8ed,21,title,null),25,32);gap(cell,13);}
            boolean inline=onward&&!TextUtils.isEmpty(detail)&&
                    getPaintWidth(title,16)+getPaintWidth(detail,14)<available-dp(135);
            LinearLayout words=col();
            TextView label=text(title,16,selected?RED:W,false);label.setMaxLines(3);label.setEllipsize(TextUtils.TruncateAt.END);
            add(words,label,W,H);
            flex(cell,words,H);
            if(!TextUtils.isEmpty(detail)){
                if(inline){gap(cell,6);add(cell,single(detail,14,MUTE,false),H,H);}
                else{
                    gap(words,4);TextView desc=text(detail,13,MUTE,false);
                    desc.setMaxLines(3);desc.setEllipsize(TextUtils.TruncateAt.END);add(words,desc,W,H);
                }
            }
            if(selected||onward){
                gap(cell,6);add(cell,icon(selected?18:6,selected?RED:0xff808490,selected?19:16,"",null),22,26);
            }
            cell.setSelected(selected);if(selected)initial=cell;
            click(cell,action);add(content,cell,W,H);
            View rule=new View(Screen.this);rule.setBackgroundColor(0x13ffffff);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(W,1);lp.leftMargin=dp(symbol>=0?40:2);
            content.addView(rule,lp);
        }
        void options(String[] labels,int selected,int columns,java.util.function.IntConsumer pick){
            LinearLayout line=null;
            for(int i=0;i<labels.length;i++){
                final int n=i;
                Runnable select=()->{Motion.tick(head);dismiss();pick.accept(n);};
                if(columns<=1){entry(-1,labels[i],null,i==selected,selected<0,select);continue;}
                if(i%columns==0)line=gridRow(content);else gap(line,8);
                boolean on=i==selected;
                TextView t=button(labels[i],on?RED:DIM,W,select);pad(t,3,0);
                t.setSelected(on);t.setTextSize(15);flex(line,t,48);
                if(on)initial=line;
            }
            if(columns>1&&line!=null&&labels.length%columns!=0){
                for(int n=labels.length%columns;n<columns;n++){
                    gap(line,8);flex(line,new Space(Screen.this),48);
                }
            }
        }
        void open(){open(true);}
        void open(boolean closeButton){
            if(gone())return;
            if(closeButton)add(head,icon(17,MUTE,20,"关闭",this::dismiss),44,44);
            show();getWindow().setLayout(available,H);
            if(Screen.this instanceof Watch watch&&watch.full){
                if(Build.VERSION.SDK_INT>=30){
                    WindowInsetsController ctrl=getWindow().getInsetsController();
                    if(ctrl!=null){
                        ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                        ctrl.hide(WindowInsets.Type.systemBars());
                    }
                }else getWindow().getDecorView().setSystemUiVisibility(5894);
            }
            if(initial!=null)area.post(()->area.scrollTo(0,Math.max(0,initial.getTop()-(area.getHeight()-initial.getHeight())/2)));
        }
    }
}
