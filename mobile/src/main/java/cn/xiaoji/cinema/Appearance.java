package cn.xiaoji.cinema;

import android.graphics.*;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import androidx.core.graphics.ColorUtils;
import java.util.ArrayList;
import android.graphics.drawable.*;
import android.widget.*;
import android.view.*;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.Screen.*;

final class Appearance {
    private final Main w;
    private final GradientDrawable[] frames=new GradientDrawable[skins.length];
    private final TextView[] checks=new TextView[skins.length],names=new TextView[skins.length];
    private final ArrayList<Switch> switches=new ArrayList<>();
    private GradientDrawable wash,panel;
    private TextView accent;
    private ValueAnimator transition;
    private int background,color,surface;
    Appearance(Main activity){w=activity;background=w.BG;color=w.RED;surface=w.PANEL;}

    private ColorStateList tracks(int accentColor){
        return new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{accentColor,0xff494c54});
    }
    private void select(int index){
        if(index==w.theme)return;
        Motion.tick(names[index]);
        if(transition!=null)transition.cancel();
        int fromBg=background,fromColor=color,fromPanel=surface;
        float[] start=new float[checks.length];
        for(int i=0;i<checks.length;i++){
            start[i]=checks[i].getAlpha();
            ((View)names[i].getParent()).setSelected(i==index);
            names[i].setTypeface(i==index?Typeface.create("sans-serif-medium",Typeface.NORMAL):Typeface.DEFAULT);
        }
        pref.edit().putInt("skin",index).apply();
        w.palette();
        if(!Motion.enabled()){paint(1,fromBg,fromColor,fromPanel,start);return;}
        transition=ValueAnimator.ofFloat(0,1);
        transition.setDuration(180);transition.setInterpolator(Motion.OUT);
        transition.addUpdateListener(a->paint((float)a.getAnimatedValue(),fromBg,fromColor,fromPanel,start));
        transition.start();
    }
    private void paint(float t,int fromBg,int fromColor,int fromPanel,float[] start){
        background=ColorUtils.blendARGB(fromBg,w.BG,t);
        color=ColorUtils.blendARGB(fromColor,w.RED,t);
        surface=ColorUtils.blendARGB(fromPanel,w.PANEL,t);
        w.root.setBackgroundColor(background);
        wash.setColors(new int[]{background,ColorUtils.setAlphaComponent(color,15)});
        accent.setTextColor(color);panel.setColor(surface);
        ColorStateList trackColors=tracks(color);
        for(Switch s:switches)s.setTrackTintList(trackColors);
        for(int i=0;i<checks.length;i++){
            float progress=start[i]+((i==w.theme?1:0)-start[i])*t;
            checks[i].setAlpha(progress);
            frames[i].setStroke(w.dp(1+progress),ColorUtils.blendARGB(0x44ffffff,tones[i],progress));
            names[i].setTextColor(ColorUtils.blendARGB(w.MUTE,tones[i],progress));
        }
    }
    void finishTransition(){
        if(transition!=null&&transition.isStarted())transition.end();
    }
    void draw(){
        LinearLayout page=w.body;
        LinearLayout top=w.row();w.add(top,w.icon(5,W,23,"返回",w::back),50,50);
        TextView title=w.text("外观与主题",19,W,true);title.setGravity(Gravity.CENTER);
        w.flex(top,title,54);w.gap(top,50);w.add(page,top,W,H);
        LinearLayout banner=w.row();w.pad(banner,17,8);
        wash=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{w.BG,w.tint(15)});banner.setBackground(wash);
        LinearLayout lead=w.col();accent=w.text("小 集 专 属",13,w.RED,true);w.add(lead,accent,W,28);
        TextView tag=w.single("小集放映室",28,W,true);tag.setAutoSizeTextTypeUniformWithConfiguration(17,28,1,2);
        w.add(lead,tag,W,43);w.add(lead,w.text("今晚，陪你再看一集。",13,w.MUTE,false),W,H);
        w.flex(banner,lead,H);
        ImageView sofa=new ImageView(w);sofa.setImageResource(R.drawable.cinema);sofa.setAdjustViewBounds(true);
        int a=Math.min(196,(w.width()-34)/2);w.add(banner,sofa,a,a);w.add(page,banner,W,H);
        LinearLayout outer=w.col();w.pad(outer,16,4);w.add(page,outer,W,H);
        w.add(outer,w.text("主题风格",18,W,true),W,54);
        LinearLayout cards=w.row();w.add(outer,cards,W,H);
        for(int j=0;j<skins.length;j++){
            final int n=j; boolean chosen=n==w.theme;
            if(j!=0)w.gap(cards,10);
            LinearLayout item=w.col();LinearLayout box=w.col();w.pad(box,6,6);
            GradientDrawable bg=w.rounded(new int[]{0xff1e1e26,0xff000000,0xff191b20}[n],12);
            frames[n]=bg;item.setSelected(chosen);bg.setStroke(w.dp(chosen?2:1),chosen?tones[n]:0x44ffffff);box.setBackground(bg);
            FrameLayout hero=new FrameLayout(w);hero.setBackground(w.rounded(0xff272629,8));hero.setClipToOutline(true);
            ImageView photo=new ImageView(w);w.picture(photo,w.activePick().pic);w.add(hero,photo,W,W);
            TextView check=checks[n]=w.text("✓",14,w.ON,true);
            check.setBackground(w.rounded(tones[n],11));check.setGravity(Gravity.CENTER);
            check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);check.setAlpha(chosen?1f:0f);
            w.layer(hero,check,22,22,Gravity.RIGHT|Gravity.TOP,4,4);
            w.add(box,hero,W,72);w.gap(box,5);
            View c=new View(w);c.setBackground(w.rounded(tones[n],4));w.add(box,c,W,8);
            w.gap(box,6);LinearLayout movies=w.row();w.add(box,movies,W,H);
            for(int k:new int[]{2,4,6}){ImageView cover=new ImageView(w);w.picture(cover,picks.get(k).pic);w.flex(movies,cover,36);w.gap(movies,2);}
            w.add(item,box,W,H);
            TextView txt=w.text(skins[n],14,chosen?w.RED:w.MUTE,chosen);txt.setGravity(Gravity.CENTER);w.add(item,txt,W,36);
            names[n]=txt;w.click(item,()->select(n));
            w.flex(cards,item,H);
        }
        w.add(outer,w.text("小集陪伴",18,W,true),W,52);
        LinearLayout flags=w.col();panel=w.rounded(w.PANEL,16);flags.setBackground(panel);w.pad(flags,15,3);w.add(outer,flags,W,H);
        option(flags,"blink","小集启动动画","打开应用时，小集向你眨眼",true);
        option(flags,"motion","加载动效","搜索时，小集摇尾巴",true);
        option(flags,"haptics","轻触反馈","切换标签、收藏和选项时轻振",true);
        option(flags,"reduceMotion","减少动效","关闭按压缩放、自动轮播和页面动效",false);
        option(flags,"night","深夜模式","22:00 至次日 06:00 调暗应用界面",false);
        w.gap(outer,28);
    }
    void option(LinearLayout parent,String key,String label,String desc,boolean def){
        LinearLayout row=w.row(),lead=w.col();w.add(parent,row,W,68);w.flex(row,lead,H);
        w.add(lead,w.text(label,15,W,true),W,26);w.add(lead,w.text(desc,12,w.MUTE,false),W,H);
        Switch s=new Switch(w);s.setContentDescription(label);s.setChecked(pref.getBoolean(key,def));
        s.setShowText(false);s.setSwitchMinWidth(w.dp(46));s.setSplitTrack(false);
        GradientDrawable track=w.rounded(W,15);track.setSize(w.dp(46),w.dp(27));
        GradientDrawable thumb=w.rounded(W,13);thumb.setSize(w.dp(23),w.dp(23));
        s.setTrackDrawable(track);s.setThumbDrawable(new InsetDrawable(thumb,w.dp(2)));
        s.setThumbTintList(android.content.res.ColorStateList.valueOf(W));
        switches.add(s);s.setTrackTintList(tracks(w.RED));
        s.setOnCheckedChangeListener((b,on)->{pref.edit().putBoolean(key,on).apply();w.night();if(on&&key.equals("haptics"))Motion.tick(s);});
        w.click(row,s::toggle);w.add(row,s,H,48);
    }
    static void waiting(Main w,LinearLayout parent){
        LinearLayout row=w.row();row.setGravity(Gravity.CENTER);
        if(Motion.enabled()&&pref.getBoolean("motion",true)){
            FrameLayout pet=new FrameLayout(w);
            View tail=new View(w);tail.setBackground(w.rounded(w.RED,6));w.layer(pet,tail,6,17,Gravity.BOTTOM|Gravity.RIGHT,5,3);
            tail.setPivotY(w.dp(16));tail.setPivotX(w.dp(3));
            android.animation.ObjectAnimator a=android.animation.ObjectAnimator.ofFloat(tail,"rotation",-34,40,-34);
            a.setDuration(780);a.setRepeatCount(-1);
            tail.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View v){a.start();}
                public void onViewDetachedFromWindow(View v){a.cancel();}
            });
            w.layer(pet,w.cat(),27,27,Gravity.LEFT|Gravity.CENTER_VERTICAL,0,0);w.add(row,pet,38,32);w.gap(row,8);
        }
        w.add(row,w.text("正在搜索片源…",14,w.MUTE,false),H,34);w.add(parent,row,W,78);
    }
}
