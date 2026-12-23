package cn.xiaoji.cinema;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.viewpager.widget.*;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.Screen.*;

/** Native paging handles velocity, vertical scroll handoff, pointer changes and cancellation. */
final class Showcase extends FrameLayout {
    final Main w;
    final ViewPager pager;
    final int count;
    final Dots dots;
    boolean touching,settling;
    private float tabOffset;
    Showcase(Main parent){
        super(parent);w=parent;count=w.selected.length;
        pager=new ViewPager(w);dots=new Dots();
        w.add(this,pager,W,W);
        w.layer(this,dots,count*13,30,Gravity.RIGHT|Gravity.BOTTOM,18,29);
        pager.setOverScrollMode(OVER_SCROLL_NEVER);
        pager.setAdapter(new PagerAdapter(){
            public int getCount(){return count+2;}
            public boolean isViewFromObject(View v,Object o){return v==o;}
            public Object instantiateItem(ViewGroup p,int position){
                Page page=new Page(position);
                p.addView(page);return page;
            }
            public void destroyItem(ViewGroup p,int pos,Object o){p.removeView((View)o);}
        });
        pager.setPageTransformer(false,(view,x)->{
            Page page=(Page)view;
            boolean motion=Motion.enabled();
            page.cover.setTranslationX(motion?-x*view.getWidth()*.18f:0);
            page.parallax=motion?x*view.getWidth()*.08f:0;
            page.front.setTranslationX(page.parallax+tabOffset);
            page.front.setAlpha(motion?1-Math.min(1,Math.abs(x)*1.6f):1);
        });
        pager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener(){
            public void onPageScrolled(int pos,float offset,int px){
                dots.location=pos+offset-1;dots.invalidate();
            }
            public void onPageSelected(int pos){
                w.feature=index(pos);refresh();
                pager.setContentDescription(w.activePick().title+"，第 "+(w.feature+1)+" 张，共 "+count+" 张");
            }
            public void onPageScrollStateChanged(int state){
                settling=state!=ViewPager.SCROLL_STATE_IDLE;
                if(!settling){
                    int pos=pager.getCurrentItem();
                    if(pos==0||pos==count+1)pager.setCurrentItem(index(pos)+1,false);
                    refresh();
                }
            }
        });
        pager.setCurrentItem(w.feature+1,false);
        dots.location=w.feature;
    }
    void setTabOffset(float x){
        tabOffset=x;
        for(int i=0;i<pager.getChildCount();i++){
            Page page=(Page)pager.getChildAt(i);
            page.front.setTranslationX(page.parallax+x);
        }
    }
    int index(int position){return (position+count-1)%count;}
    void step(int amount){
        if(settling||touching)return;
        pager.setCurrentItem(pager.getCurrentItem()+amount,Motion.enabled()&&isLaidOut());
    }
    int[] shadeColors(){
        return new int[]{0xb6000000,0x00000000,0x04000000,(w.BG&0xffffff)|0xaa000000,w.BG};
    }
    void retint(){
        for(int i=0;i<pager.getChildCount();i++){
            Page page=(Page)pager.getChildAt(i);
            ((android.graphics.drawable.GradientDrawable)page.shade.getBackground()).setColors(shadeColors());
        }
    }
    void refresh(){
        for(int i=0;i<pager.getChildCount();i++)((Page)pager.getChildAt(i)).sync();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:touching=true;w.restartSlide();break;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:touching=false;w.restartSlide();break;
        }
        return super.dispatchTouchEvent(e);
    }
    final class Page extends FrameLayout {
        float parallax;
        final ImageView cover;
        final View shade;
        final LinearLayout front;
        final Library.Movie movie;
        final TextView fav,play;
        Page(int position){
            super(Showcase.this.w);
            movie=w.pick(index(position));
            cover=new ImageView(w);w.picture(cover,movie.pic);w.add(this,cover,W,W);
            w.add(this,shade=w.fade(shadeColors()),W,W);
            setContentDescription(movie.title+"，打开影片详情");setOnClickListener(v->w.watch(movie,false));
            front=w.col();front.setTranslationX(tabOffset);w.pad(front,20,0);
            w.layer(this,front,W,H,Gravity.BOTTOM,0,22);
            TextView title=w.single(movie.title,40,W,true);
            title.setLetterSpacing(.055f);
            title.setAutoSizeTextTypeUniformWithConfiguration(19,40,1,2);
            title.setShadowLayer(7,0,2,0x78000000);w.add(front,title,W,55);
            String extra=pref.getString("quality:"+movie.matchKey(),"");
            TextView meta=w.single(movie.more()+(extra.isEmpty()?"":"   ·   "+extra),13,0xffe0e2e7,false);
            w.add(front,meta,W,25);
            w.gap(front,16);LinearLayout actions=w.row();w.add(front,actions,W,44);
            play=w.button("",0xfff8f8fa,0xff101114,()->w.watch(movie,true));w.pad(play,10,0);
            play.setTextSize(15);play.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,2);
            w.add(actions,play,Math.max(94,Math.min(154,w.width()-180)),W);w.gap(actions,10);
            fav=w.button("",0x33ffffff,W,this::toggle);w.pad(fav,0,0);
            fav.setTextSize(21);w.add(actions,fav,44,W);sync();
        }
        void toggle(){w.saveToggle(movie,fav);sync();w.restartSlide();}
        void sync(){
            boolean on=favorite(movie);
            fav.setSelected(on);fav.setContentDescription(on?"取消收藏":"收藏");
            fav.setText(on?"✓":"＋");play.setText(w.playback(w.playLabel(movie),false));
        }
    }
    final class Dots extends View{
        float location;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Dots(){super(Showcase.this.w);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        protected void onDraw(Canvas c){
            for(int i=0;i<count;i++){
                float d=Math.abs(location-i);
                float t=Math.max(0f,1f-Math.min(d,Math.abs(count-d)));
                float half=w.dp(2+4*t),x=(i+.5f)*getWidth()/count,y=getHeight()/2f,r=w.dp(2);
                paint.setColor(Color.argb((int)(82+173*t),255,255,255));
                c.drawRoundRect(x-half,y-r,x+half,y+r,r,r,paint);
            }
        }
    }
}
