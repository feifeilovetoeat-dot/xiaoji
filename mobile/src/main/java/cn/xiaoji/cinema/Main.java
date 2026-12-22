package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.graphics.*;
import cn.xiaoji.cinema.Library.Movie;
import android.content.*;
import android.app.AlertDialog;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

public class Main extends Screen {
    int tab=0,category=0,feature=0,generation=0,prevTab=0,prevCategory=0;
    LinearLayout body,nav,homeHistory,listing;
    ScrollView scroll;
    FrameLayout hero;
    TextView heroFav;
    EditText input;
    final Map<String,Map<Integer,Movie>> matches=new HashMap<>();
    String keyword="";
    final int[] selected={1,2,4,6,8};

    final String[] sections={"动作大片","轻松喜剧","科幻时刻","华语剧场","动画电影"};
    final Map<Integer,List<Movie>> cache=new HashMap<>();
    final Runnable slide=new Runnable(){
        public void run(){
            if(showing && tab==0 && scroll.getScrollY()<dp(100))changeHero(1);
            main.postDelayed(this,7500);
        }
    };
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout page=col();add(root,page,W,W);
        scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        body=col();add(scroll,body,W,H);page.addView(scroll,new LinearLayout.LayoutParams(W,0,1));
        nav=row();nav.setBackgroundColor(0xff101012);add(page,nav,W,62);
        if(b!=null){tab=b.getInt("tab");keyword=b.getString("word","");category=b.getInt("type");}
        render();
        if(b==null)splash();
        main.postDelayed(slide,7500);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("tab",tab);b.putString("word",keyword);b.putInt("type",category);
    }
    @Override protected void onDestroy(){generation++;main.removeCallbacks(slide);super.onDestroy();}
    @Override protected void onResume(){
        super.onResume();
        if(tab==0 && heroFav!=null){
            heroFav.setText(favorite(activePick())?"✓  已收藏":"＋  收藏");
            historyRow();
        } else if(tab==2||tab==3){cache.clear();render();}
    }
    void splash(){
        LinearLayout s=col();s.setGravity(Gravity.CENTER);s.setBackgroundColor(BG);s.setClickable(true);
        add(root,s,W,W);
        ImageView face=new ImageView(this){
            float blink=1;
            protected void onDraw(Canvas c){
                if(blink==1){super.onDraw(c);return;}
                float w=getWidth();
                int save=c.save(); c.clipOutRect(.211f*w,.449f*w,.784f*w,.623f*w);super.onDraw(c);c.restoreToCount(save);
                Paint p=new Paint();p.setColor(0xffdf6b1e);c.drawRect(.211f*w,.449f*w,.482f*w,.623f*w,p);
                p.setColor(0xff201b20);c.drawRect(.482f*w,.449f*w,.784f*w,.623f*w,p);
                p.setColor(0xfffff5ea);c.drawRect(.435f*w,.449f*w,.553f*w,.623f*w,p);
                save=c.save();c.clipRect(.211f*w,.449f*w,.784f*w,.623f*w);
                c.scale(1,blink,0,.536f*w);super.onDraw(c);c.restoreToCount(save);
            }
            protected void onAttachedToWindow(){
                super.onAttachedToWindow();
                android.animation.ValueAnimator a=android.animation.ValueAnimator.ofFloat(1f,.07f,1f);
                a.setDuration(210);a.setStartDelay(280);a.addUpdateListener(v->{blink=(float)v.getAnimatedValue();invalidate();});a.start();
            }
        };
        face.setImageResource(R.drawable.calico);add(s,face,104,104);
        gap(s,15);TextView title=text("小集影视",25,W,true);title.setLetterSpacing(.08f);add(s,title,H,H);
        gap(s,9);TextView tag=text("陪你再看一集。",14,MUTE,false);add(s,tag,H,H);
        tag.setAlpha(0);tag.animate().alpha(1f).setStartDelay(300).setDuration(250);
        s.postDelayed(()->s.animate().alpha(0f).setDuration(210).withEndAction(()->root.removeView(s)),930);
    }
    void go(int n){
        if(n==4){prevTab=tab;prevCategory=category;keyword="";}
        if(n==1&&tab!=1)category=0;
        tab=n;render();
    }
    @Override void back(){
        if(tab==4){category=prevCategory;go(prevTab);}
        else if(tab!=0)go(0);else if(scroll.getScrollY()>0)scroll.smoothScrollTo(0,0);else finish();
    }
    void render(){
        generation++;
        if(input!=null){input.getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);input=null;}
        body.removeAllViews();nav.removeAllViews();nav.setVisibility(tab==4?View.GONE:View.VISIBLE);
        scroll.scrollTo(0,0);
        String[] labels={"首页","分类","收藏","我的"};
        for(int k=0;k<4;k++){
            final int i=k;LinearLayout cell=col();cell.setGravity(Gravity.CENTER);
            int color=i==tab?RED:MUTE;add(cell,icon(i,color,22,labels[i],null),30,28);
            add(cell,text(labels[i],11,color,i==tab),H,18);flex(nav,cell,W);click(cell,()->go(i));
        }
        if(tab==0)home();
        if(tab==1)browse();
        if(tab==2){heading("我的收藏");grid(body,saved("fav"),"点影片旁的「＋ 收藏」，就能在这里找到它。");}
        if(tab==3)profile();
        if(tab==4)searchPage();
    }
    void heading(String title){
        LinearLayout bar=row();bar.setPadding(dp(17),0,dp(6),0);
        flex(bar,text(title,25,W,true),60);add(bar,icon(4,W,23,"搜索",()->go(4)),48,48);add(body,bar,W,H);
    }
    void home(){
        hero=new FrameLayout(this);add(body,hero,W,Math.min(478,Math.round(width()*1.08f)));
        drawHero();
        homeHistory=col();add(body,homeHistory,W,H);historyRow();
        for(int k:new int[]{2,3,0,4,1}){
            LinearLayout section=col();add(body,section,W,H);loadRow(section,k,generation);
        }
        gap(body,24);
    }
    void changeHero(int d){
        feature=(feature+d+selected.length)%selected.length;drawHero();
    }
    Movie activePick(){
        Movie movie=picks.get(selected[feature]);
        if(pref.contains("first"))
            for(Movie alternative:picks)
                if(alternative.title.equals(movie.title)&&alternative.source==Sources.first())return alternative;
        return movie;
    }
    void drawHero(){
        hero.removeAllViews();Movie m=activePick();
        ImageView cover=new ImageView(this);picture(cover,m.pic);add(hero,cover,W,W);
        add(hero,fade(0xbb000000,0x00000000,0x18000000,0xc2080809,BG),W,W);
        View sw=new View(this);add(hero,sw,W,W);
        sw.setOnTouchListener(new View.OnTouchListener(){
            float x,y;
            public boolean onTouch(View v,MotionEvent e){
                if(e.getAction()==0){x=e.getX();y=e.getY();}
                if(e.getAction()==1){
                    float dx=e.getX()-x;
                    if(Math.abs(dx)>dp(32))changeHero(dx<0?1:-1);
                    else if(Math.abs(e.getY()-y)<dp(12))watch(m,false);
                }return true;
            }
        });
        LinearLayout bar=row();bar.setPadding(dp(15),0,dp(6),0);add(bar,cat(),38,38);gap(bar,14);
        String[] tabs={"推荐","电影","剧集"};
        for(int i=0;i<3;i++){
            final int n=i;
            LinearLayout item=col();item.setGravity(Gravity.CENTER);gap(item,6);
            add(item,text(tabs[i],17,i==0?W:0xffebebeb,true),H,31);
            View line=new View(this);line.setBackground(rounded(i==0?RED:0,3));add(item,line,23,3);
            add(bar,item,57,50);
            click(item,()->{if(n==0)changeHero(1);else {tab=1;category=n==1?0:3;render();}});
        }
        flex(bar,new Space(this),1);add(bar,icon(4,W,24,"搜索",()->go(4)),48,48);layer(hero,bar,W,56,Gravity.TOP,0,0);
        LinearLayout front=col();pad(front,19,0);layer(hero,front,W,H,Gravity.BOTTOM,0,4);
        TextView title=single(m.title,34,W,true);title.setShadowLayer(10,0,3,0xcc000000);add(front,title,W,51);
        click(title,()->watch(m,false));TextView meta=single(m.more(),13,0xffeeeeee,false);add(front,meta,W,24);
        gap(front,13);LinearLayout actions=row();add(front,actions,W,42);
        LinearLayout play=row();play.setGravity(Gravity.CENTER);play.setBackground(rounded(W,7));add(play,icon(7,BG,17,"",null),22,24);
        gap(play,5);add(play,text("播放",16,BG,true),H,H);click(play,()->watch(m,true));add(actions,play,113,W);gap(actions,11);
        heroFav=button(favorite(m)?"✓  已收藏":"＋  收藏",0xba3a3a40,W,()->saveToggle(m,heroFav));add(actions,heroFav,112,W);
        LinearLayout dots=row();dots.setGravity(Gravity.CENTER);add(front,dots,W,32);
        for(int i=0;i<selected.length;i++){
            View dot=new View(this);dot.setBackground(rounded(i==feature?W:0xff606064,5));gap(dots,3);add(dots,dot,i==feature?15:6,6);gap(dots,3);
        }
    }
    void sectionTitle(LinearLayout parent,String title,Runnable onMore){
        LinearLayout line=row();pad(line,16,0);flex(line,text(title,20,W,true),48);
        if(onMore!=null){add(line,icon(6,MUTE,17,"查看全部",null),22,30);click(line,onMore);}
        add(parent,line,W,H);
    }
    void historyRow(){
        homeHistory.removeAllViews();List<Movie> history=saved("recent");
        if(history.isEmpty())return;
        sectionTitle(homeHistory,"继续观看",()->go(3));
        LinearLayout list=row();pad(list,16,0);
        for(Movie m:history.subList(0,Math.min(10,history.size()))){
            FrameLayout tile=new FrameLayout(this);tile.setBackground(rounded(DIM,8));tile.setClipToOutline(true);
            ImageView pic=new ImageView(this);picture(pic,m.pic);add(tile,pic,W,W);
            add(tile,fade(0x18000000,0x55000000,0xf0000000),W,W);
            layer(tile,icon(7,W,23,"播放",null),40,40,Gravity.CENTER,0,0);
            TextView caption=single(m.title,13,W,true);pad(caption,9,0);layer(tile,caption,W,27,Gravity.BOTTOM,0,6);
            ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            progress.setProgress(pref.getInt("progress:"+m.key(),0));layer(tile,progress,W,6,Gravity.BOTTOM,0,0);
            click(tile,()->watch(m,true));add(list,tile,174,102);gap(list,10);
        }
        add(homeHistory,strip(list),W,H);gap(homeHistory,9);
    }
    void loadRow(LinearLayout section,int type,int token){
        section.removeAllViews();
        sectionTitle(section,sections[type],()->{category=type;tab=1;render();});
        LinearLayout line=row();pad(line,16,0);add(section,strip(line),W,H);gap(section,9);
        if(cache.containsKey(type)){fillRow(line,cache.get(type));return;}
        for(int i=0;i<4;i++){View v=new View(this);v.setBackground(rounded(DIM,8));add(line,v,112,164);gap(line,10);}
        int src=Sources.first();
        request(src,category(src,type,1),rows->{
            if(token!=generation)return;
            if(rows!=null&&!rows.isEmpty()){cache.put(type,rows);fillRow(line,rows);}
            else request(Sources.next(src),category(Sources.next(src),type,1),alt->{
                if(token!=generation)return;
                if(alt!=null&&!alt.isEmpty()){cache.put(type,alt);fillRow(line,alt);}
                else {line.removeAllViews();add(line,button("加载失败，点此重试",DIM,W,()->loadRow(section,type,token)),H,44);}
            });
        });
    }
    void fillRow(LinearLayout line,List<Movie> movies){
        line.removeAllViews();
        for(Movie m:movies.subList(0,Math.min(10,movies.size()))){add(line,card(m,112),112,H);gap(line,10);}
    }
    View card(Movie m,int w){
        LinearLayout item=col();ImageView pic=new ImageView(this);pic.setBackground(rounded(DIM,7));pic.setClipToOutline(true);
        picture(pic,m.pic);add(item,pic,W,(int)(w*1.46));
        add(item,single(m.title,14,0xffefefef,true),W,29);
        Map<Integer,Movie> options=matches.get(m.matchKey());
        if(input!=null && options!=null){
            add(item,single((m.year.isEmpty()?"":m.year+"  ·  ")+options.size()+" 个片源",12,MUTE,false),W,19);
            click(item,()->{
                org.json.JSONArray refs=new org.json.JSONArray();
                for(Movie result:options.values())refs.put(result.stub());
                startActivity(new Intent(this,Watch.class).putExtra("movie",m.stub().toString()).putExtra("refs",refs.toString()));
            });
        }else click(item,()->watch(m,false));
        return item;
    }
    void message(LinearLayout p,String s){TextView t=text(s,15,MUTE,false);pad(t,20,34);t.setGravity(Gravity.CENTER);add(p,t,W,H);}
    void grid(LinearLayout p,List<Movie> rows,String empty){
        if(rows.isEmpty()){message(p,empty);return;}
        int num=Math.max(3,width()/122),w=(width()-32-10*(num-1))/num;
        LinearLayout line=null;
        for(int i=0;i<rows.size();i++){
            if(i%num==0){line=row();pad(line,16,5);add(p,line,W,H);}else gap(line,10);
            add(line,card(rows.get(i),w),w,H);
        }
        gap(p,12);
    }
    void browse(){
        heading("分类");LinearLayout filters=row();pad(filters,16,8);
        for(int i=0;i<types.length;i++){
            final int type=i;TextView b=button(types[i],i==category?RED:DIM,W,()->{category=type;render();});add(filters,b,H,36);gap(filters,8);
        }
        HorizontalScrollView options=strip(filters);add(body,options,W,H);
        options.post(()->options.scrollTo(Math.max(0,filters.getChildAt(2*category).getLeft()-dp(104)),0));
        listing=col();add(body,listing,W,H);loadPage(1);
    }
    void loadPage(int page){
        int token=generation;LinearLayout area=col();add(listing,area,W,H);
        int type=category;message(area,"正在加载…");
        int first=Sources.first();
        request(first,category(first,type,page),r->{
            if(token!=generation)return;
            if(r!=null&&!r.isEmpty())pageData(area,r,page);
            else request(Sources.next(first),category(Sources.next(first),type,page),alt->{
                if(token==generation)pageData(area,alt,page);
            });
        });
    }
    void pageData(LinearLayout area,List<Movie> data,int page){
        area.removeAllViews();
        if(data!=null)grid(area,data,"暂无更多内容");
        if(data!=null&&data.isEmpty())return;
        TextView more=button(data==null?"加载失败，点击重试":"加载更多",DIM,W,()->{});
        click(more,()->{area.removeView(more);loadPage(data==null?page:page+1);});add(area,more,W,48);
    }
    void searchPage(){
        LinearLayout bar=row();pad(bar,5,8);add(bar,icon(5,W,22,"返回",this::back),42,44);
        input=new EditText(this);input.setHint("搜索电影、剧集");input.setText(keyword);input.setSelection(keyword.length());input.setSingleLine();
        input.setTextSize(16);input.setBackground(rounded(DIM,10));input.setTextColor(W);input.setHintTextColor(MUTE);
        pad(input,12,0);input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);input.setOnEditorActionListener((v,id,e)->{submit();return true;});
        flex(bar,input,44);add(bar,button("搜索",0,RED,this::submit),H,44);add(body,bar,W,H);
        listing=col();add(body,listing,W,H);
        if(!keyword.isEmpty()){submit();return;}
        sectionTitle(listing,"试试这些",null);
        for(String s:new String[]{"流浪地球2","西游记","长安三万里","山海情","飞驰人生2"}){
            TextView t=button(s,0,W,()->{input.setText(s);submit();});t.setGravity(Gravity.CENTER_VERTICAL);add(listing,t,W,46);
        }
        input.requestFocus();input.postDelayed(()->{if(input!=null&&keyword.isEmpty()) getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);},180);
    }
    void submit(){
        keyword=input.getText().toString().trim();if(keyword.isEmpty()){toast("请输入片名");return;}
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        int token=++generation;
        listing.removeAllViews();message(listing,"正在搜索片源…");
        matches.clear();
        int[] pending={Sources.all.size(),0};Map<String,Movie> found=new LinkedHashMap<>();int first=Sources.first();
        for(int src:Sources.order()){
            request(src,search(keyword),rows->{
                if(generation!=token)return;
                if(rows!=null){
                    pending[1]++;
                    for(Movie m:rows){
                        if(m.episodes.isEmpty())continue;
                        matches.computeIfAbsent(m.matchKey(),k->new LinkedHashMap<>()).put(m.source,m);
                        if(m.source==first||!found.containsKey(m.matchKey()))found.put(m.matchKey(),m);
                    }
                }
                if(--pending[0]>0&&found.isEmpty())return;
                listing.removeAllViews();
                if(pending[1]==0){add(listing,button("网络连接失败，点击重试",DIM,W,this::submit),W,50);return;}
                sectionTitle(listing,"搜索结果  "+found.size()+(pending[0]>0?"  ·  搜索中":""),null);
                List<Movie> data=new ArrayList<>(found.values());
                data.sort(Comparator.comparing(m->!m.title.equals(keyword)));
                grid(listing,data,"没有找到相关内容，试试更短的片名。");
            });
        }
    }
    void profile(){
        heading("我的");
        LinearLayout profile=row();pad(profile,16,14);add(profile,cat(),68,68);gap(profile,13);
        LinearLayout word=col();add(word,text("小集影视",21,W,true),H,33);add(word,text("陪你再看一集。",14,MUTE,false),H,26);add(profile,word,H,H);add(body,profile,W,H);
        if(BuildConfig.BUILD_TYPE.equals("edge")){
            LinearLayout sample=row();pad(sample,16,6);
            add(sample,button("▶  试播画面延伸  ·  离线",RED,W,()->
                startActivity(new Intent(this,Watch.class).putExtra("edgeDemo",true))),W,46);
            add(body,sample,W,H);
        }
        LinearLayout choices=row();pad(choices,16,12);
        flex(choices,single("优先  ·  "+Sources.all.get(Sources.first()).name,15,W,true),46);
        add(choices,button("管理片源",RED,W,()->startActivity(new Intent(this,Manage.class))),H,42);
        add(body,choices,W,H);
        LinearLayout downloads=row();pad(downloads,16,6);
        add(downloads,button("离线缓存    ›",DIM,W,()->startActivity(new Intent(this,Downloads.class))),W,46);
        add(body,downloads,W,H);
        LinearLayout bar=row();pad(bar,16,0);flex(bar,text("观看记录",20,W,true),52);
        List<Movie> items=saved("recent");
        if(!items.isEmpty())add(bar,button("清空",0,MUTE,()->new AlertDialog.Builder(this).setMessage("清空本机观看记录和播放进度？")
            .setNegativeButton("取消",null).setPositiveButton("清空",(d,i)->{
                SharedPreferences.Editor e=pref.edit().remove("recent");
                for(String k:pref.getAll().keySet())if(k.startsWith("time:")||k.startsWith("ep:")||k.startsWith("progress:"))e.remove(k);
                e.apply();render();}).show()),H,42);
        add(body,bar,W,H);
        grid(body,items,"看过的影片会显示在这里");
        message(body,"XIAOJI TV   ·   "+BuildConfig.VERSION_NAME);
    }
}
