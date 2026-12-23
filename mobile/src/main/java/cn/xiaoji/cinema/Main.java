package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.graphics.*;
import cn.xiaoji.cinema.Library.Movie;
import android.content.*;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

public class Main extends Screen {
    int tab=0,category=0,feature=0,generation=0,prevTab=0,prevCategory=0;
    LinearLayout body,nav,homeHistory,listing;
    ScrollView scroll;
    Showcase hero;
    FrameLayout deck;
    int rendered=-1,renderedCategory=-1,lastSource=-1;
    // One attached view per primary destination. Searches and settings are transient.
    final ScrollView[] roots=new ScrollView[4];
    final int[] appliedTheme={-1,-1,-1,-1};
    LinearLayout homeHeader,homeFeed,browseList;
    android.animation.ValueAnimator tabSlide;
    View homeUnderline;
    TextView categoryButton,themeName,clearHistory,edgeButton;
    final List<ProgressBar> resumeBars=new ArrayList<>();
    int homeToken,browseToken,browseType=-1;
    String favoritesData,profileData;
    boolean historyDirty,heroDirty;
    Appearance appearance;
    final SharedPreferences.OnSharedPreferenceChangeListener dataChanges=(store,key)->{
        if(key==null||key.equals("fav"))heroDirty=true;
        if(key==null||key.equals("recent")||key.startsWith("time:")||key.startsWith("progress:")
                ||key.startsWith("ep:")||key.startsWith("hidden:")||key.startsWith("finished:")){
            historyDirty=true;heroDirty=true;
        }
    };
    final Map<Integer,Integer> offsets=new HashMap<>(),rails=new HashMap<>();
    final Map<Integer,List<List<Movie>>> pages=new LinkedHashMap<Integer,List<List<Movie>>>(8,.75f,true){
        protected boolean removeEldestEntry(Map.Entry<Integer,List<List<Movie>>> e){return size()>5;}
    };
    final class Navigation extends LinearLayout {
        float position=-1;
        final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        android.animation.ValueAnimator move;
        Navigation(){
            super(Main.this);setWillNotDraw(false);
            String[] labels={"首页","分类","收藏","我的"};
            for(int k=0;k<labels.length;k++){
                final int i=k;
                LinearLayout cell=col();cell.setGravity(Gravity.CENTER);
                add(cell,icon(i,MUTE,22,labels[i],null),30,28);
                add(cell,text(labels[i],11,MUTE,false),H,18);flex(this,cell,W);
                cell.setContentDescription(labels[i]);
                cell.setOnClickListener(v->{if(i!=tab)Motion.tick(cell);go(i);});
            }
        }
        void select(int index){
            if(index>=4)return;
            for(int i=0;i<getChildCount();i++){
                LinearLayout cell=(LinearLayout)getChildAt(i);
                boolean selected=i==index;
                cell.setSelected(selected);
                View symbol=cell.getChildAt(0);symbol.setSelected(selected);symbol.invalidate();
                TextView label=(TextView)cell.getChildAt(1);
                label.setTextColor(selected?RED:MUTE);
                label.setTypeface(selected?Typeface.create("sans-serif-medium",Typeface.NORMAL):Typeface.DEFAULT);
            }
            if(move!=null)move.cancel();
            if(position<0||!Motion.enabled()||position==index){position=index;invalidate();return;}
            move=android.animation.ValueAnimator.ofFloat(position,index);move.setDuration(120);
            move.setInterpolator(Motion.OUT);
            move.addUpdateListener(a->{position=(float)a.getAnimatedValue();invalidate();});move.start();
        }
        protected void onDraw(Canvas c){
            float x=getWidth()*(position+.5f)/4;
            ink.setColor(RED);c.drawRoundRect(x-dp(10),0,x+dp(10),dp(2),dp(1),dp(1),ink);
        }
    }
    LinearLayout header;
    Finder finder;
    @Override int contentTop(){
        if(header!=null)header.setPadding(dp(15),top,dp(6),0);
        return tab==0?0:top;
    }
    void headerTone(){
        if(header==null)return;
        float f=Math.min(1f,scroll.getScrollY()/(float)dp(118));
        header.setBackgroundColor((BG&0xffffff)|(Math.round(235*f)<<24));
        if(android.os.Build.VERSION.SDK_INT>=31&&header.getParent()!=null){
            // Blur only the moving content under the navigation strip.
            frost.setVisibility(f>.04f?View.VISIBLE:View.GONE);
            frost.setAlpha(f);
            frost.invalidate();
        }
    }
    View frost;
    EditText input;
    View erase;
    final Map<String,Map<Integer,Movie>> matches=new HashMap<>();
    String keyword="";
    final int[] selected={1,2,4,6,8};

    final String[] sections={"动作大片","轻松喜剧","科幻时刻","华语剧场","动画电影"};
    final Map<Integer,List<Movie>> cache=new HashMap<>();
    final Runnable slide=new Runnable(){
        public void run(){
            if(showing&&!interacting&&hasWindowFocus()&&tab==0&&Motion.enabled()&&scroll.getScrollY()<dp(100))changeHero(1);
            main.postDelayed(this,7500);
        }
    };
    void restartSlide(){main.removeCallbacks(slide);if(!gone())main.postDelayed(slide,7500);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout page=col();add(root,page,W,W);
        deck=new FrameLayout(this);page.addView(deck,new LinearLayout.LayoutParams(W,0,1));
        nav=new Navigation();add(page,nav,W,62);
        lastSource=Sources.first();pref.registerOnSharedPreferenceChangeListener(dataChanges);
        if(b!=null){
            tab=b.getInt("tab");keyword=b.getString("word","");category=b.getInt("type");
            feature=b.getInt("feature");prevTab=b.getInt("prev");prevCategory=b.getInt("prevCategory");
            offsets.put(key(tab,category),b.getInt("offset"));
        }
        render();
        if(b==null&&Motion.enabled()&&pref.getBoolean("blink",true))splash();
        main.postDelayed(slide,7500);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("tab",tab);b.putString("word",keyword);b.putInt("type",category);
        b.putInt("feature",feature);b.putInt("prev",prevTab);b.putInt("prevCategory",prevCategory);b.putInt("offset",scroll.getScrollY());
    }
    @Override protected void onPause(){finishTabSlide();main.removeCallbacks(slide);super.onPause();}
    @Override protected void onDestroy(){
        pref.unregisterOnSharedPreferenceChangeListener(dataChanges);
        if(appearance!=null)appearance.finishTransition();
        generation++;homeToken++;browseToken++;main.removeCallbacks(slide);super.onDestroy();
    }
    @Override protected void onResume(){
        super.onResume();
        restartSlide();
        if(lastSource!=Sources.first()){
            lastSource=Sources.first();cache.clear();pages.clear();rails.clear();
            discard(0);discard(1);discard(3);render();return;
        }
        if(staleLibrary())render();
        else if(tab==0)refreshHome();
    }
    boolean staleLibrary(){
        return tab==2&&!Objects.equals(favoritesData,pref.getString("fav",""))
                ||tab==3&&!Objects.equals(profileData,pref.getString("recent",""));
    }
    void refreshHome(){
        if(heroDirty){hero.refresh();heroDirty=false;}
        if(historyDirty)historyRow();
    }
    void discard(int index){
        if(roots[index]!=null)deck.removeView(roots[index]);
        roots[index]=null;
        if(index==0){
            homeToken++;
            if(homeHeader!=null){root.removeView(homeHeader);root.removeView(frost);}
            homeHeader=header=null;frost=null;hero=null;homeFeed=homeHistory=null;resumeBars.clear();
        }else if(index==1){browseToken++;browseList=null;}
    }
    void splash(){
        LinearLayout s=col();s.setGravity(Gravity.CENTER);s.setBackgroundColor(BG);s.setClickable(true);
        add(root,s,W,W);s.setOnClickListener(v->{s.animate().cancel();root.removeView(s);});
        ImageView face=new ImageView(this){
            final Paint p=new Paint();
            float blink=1;
            protected void onDraw(Canvas c){
                if(blink==1){super.onDraw(c);return;}
                float w=getWidth();
                int save=c.save(); c.clipOutRect(.211f*w,.449f*w,.784f*w,.623f*w);super.onDraw(c);c.restoreToCount(save);
                p.setColor(0xffdf6b1e);c.drawRect(.211f*w,.449f*w,.482f*w,.623f*w,p);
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
        s.postDelayed(()->{if(s.isAttachedToWindow())s.animate().alpha(0f).setDuration(175).withEndAction(()->root.removeView(s));},530);
    }
    void go(int n){
        if(n==4){prevTab=tab;prevCategory=category;keyword="";}
        if(n==tab){scroll.smoothScrollTo(0,0);return;}
        tab=n;render();
    }
    @Override void back(){
        if(tab==5)go(3);
        else if(tab==4){category=prevCategory;go(prevTab);}
        else if(tab!=0)go(0);else if(scroll.getScrollY()>0)scroll.smoothScrollTo(0,0);else finish();
    }
    int key(int page,int type){return page==1?10+type:page;}
    void finishTabSlide(){
        if(tabSlide!=null){
            tabSlide.end();
            tabSlide=null;
        }
    }
    void enterTab(int direction){
        if(!Motion.enabled())return;
        // Translate content only. Keep the full-bleed cover, header and page background stationary.
        View content=tab==0?homeFeed:body;
        Showcase banner=tab==0?hero:null;
        float offset=direction*dp(16);
        content.setTranslationX(offset);
        if(banner!=null)banner.setTabOffset(offset);
        tabSlide=android.animation.ValueAnimator.ofFloat(offset,0f);
        tabSlide.setDuration(150);
        tabSlide.setInterpolator(Motion.TAB);
        tabSlide.addUpdateListener(a->{
            float x=(float)a.getAnimatedValue();
            content.setTranslationX(x);
            if(banner!=null)banner.setTabOffset(x);
        });
        tabSlide.start();
    }
    void render(){
        finishTabSlide();
        generation++;dismissNotice(true);
        if(appearance!=null){appearance.finishTransition();appearance=null;}
        int before=rendered;
        ScrollView old=scroll;
        if(old!=null){
            offsets.put(key(before,renderedCategory),old.getScrollY());
            old.animate().cancel();
            if(before>=4||before==tab&&tab==1&&category!=renderedCategory)deck.removeView(old);
            else old.setVisibility(View.GONE);
        }
        if(staleLibrary()||tab==1&&browseType!=category)discard(tab);
        int restore=tab==4?0:offsets.getOrDefault(key(tab,category),0);
        int direction=before==tab?Integer.compare(category,renderedCategory):Integer.compare(tab,before);
        rendered=tab;renderedCategory=category;
        if(homeHeader!=null){homeHeader.setVisibility(tab==0?View.VISIBLE:View.GONE);frost.setVisibility(View.GONE);}
        header=tab==0?homeHeader:null;
        root.setPadding(root.getPaddingLeft(),contentTop(),root.getPaddingRight(),bottom);
        if(before<0||before==0||tab==0||before>=4||tab>=4)root.requestApplyInsets();
        nav.setBackgroundColor(theme==1?BG:0xff111217);
        nav.setVisibility(tab>=4?View.GONE:View.VISIBLE);
        ((Navigation)nav).select(tab);
        finder=null;
        if(input!=null){
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(),0);
            input=null;erase=null;
        }
        listing=tab==1?browseList:null;
        boolean reuse=tab<4&&roots[tab]!=null;
        if(reuse){
            scroll=roots[tab];body=(LinearLayout)scroll.getChildAt(0);
            scroll.setAlpha(1f);scroll.setTranslationX(0);scroll.setTranslationY(0);
            scroll.setVisibility(View.VISIBLE);
            if(appliedTheme[tab]!=theme)refreshColors();
            if(tab==0){refreshHome();headerTone();}
        }else{
            scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
            body=col();add(scroll,body,W,H);add(deck,scroll,W,W);
            if(tab<4){roots[tab]=scroll;appliedTheme[tab]=theme;}
            if(tab==0){
                scroll.setOnScrollChangeListener((v,x,y,ox,oy)->{if(v==scroll)headerTone();});
                home();homeHeader=header;heroDirty=false;
            }
            if(tab==1){browseType=category;browse();browseList=listing;}
            if(tab==2){
                favoritesData=pref.getString("fav","");
                heading("我的收藏");grid(body,saved("fav"),"点影片旁的「＋ 收藏」，就能在这里找到它。");
            }
            if(tab==3){
                profileData=pref.getString("recent","");clearHistory=null;profile();
            }
            if(tab==4)searchPage();
            if(tab==5){appearance=new Appearance(this);appearance.draw();}
            if(restore>0){
                scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                    public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                        v.removeOnLayoutChangeListener(this);v.scrollTo(0,restore);
                        if(v==scroll)headerTone();
                    }
                });
            }
        }
        // Primary navigation never fades the page or overlays the previous tab.
        if(direction!=0&&old!=null){
            if(before<4&&tab<4&&before!=tab)enterTab(direction);
            else if(tab>=4&&before<4)Motion.reveal(scroll,direction*dp(46),0,260);
            else if(before>=4||before==tab)Motion.swap(deck,old,scroll,direction,before>=4,dp(23));
        }
    }
    void refreshColors(){
        appliedTheme[tab]=theme;
        if(tab==0){
            homeUnderline.setBackground(rounded(RED,3));hero.retint();
            for(ProgressBar bar:resumeBars)bar.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
        }else if(tab==1){
            categoryButton.setTextColor(RED);
            var ripple=(android.graphics.drawable.RippleDrawable)categoryButton.getBackground();
            ((android.graphics.drawable.GradientDrawable)ripple.getDrawable(0)).setColor(tint(35));
        }else if(tab==3){
            themeName.setText(skins[theme]);
            if(clearHistory!=null)clearHistory.setTextColor(RED);
            if(edgeButton!=null)edgeButton.setBackground(rounded(RED,13));
        }
    }
    void heading(String title){
        LinearLayout bar=row();bar.setPadding(dp(17),0,dp(6),0);
        flex(bar,text(title,25,W,true),60);add(bar,icon(4,W,23,"搜索",()->go(4)),48,48);add(body,bar,W,H);
    }
    void home(){
        hero=new Showcase(this);add(body,hero,W,Math.min(540,Math.round(width()*1.16f)));
        header=row();header.setPadding(dp(15),top,dp(6),0);
        frost=new View(this);
        if(Build.VERSION.SDK_INT>=31)blurHeader();
        frost.setVisibility(View.GONE);layer(root,frost,W,H,Gravity.TOP,0,0);
        layer(root,header,W,H,Gravity.TOP,0,0);
        header.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{
            if(frost!=null&&frost.getLayoutParams().height!=b-t){frost.getLayoutParams().height=b-t;frost.requestLayout();}
        });
        drawHero();
        homeFeed=col();add(body,homeFeed,W,H);
        homeHistory=col();add(homeFeed,homeHistory,W,H);historyRow();
        for(int k:new int[]{2,3,0,4,1}){
            LinearLayout section=col();add(homeFeed,section,W,H);loadRow(section,k,homeToken);
        }
        gap(body,24);
    }
    @androidx.annotation.RequiresApi(31) void blurHeader(){
        frost=new View(this){
            protected void onDraw(Canvas c){scroll.draw(c);}
        };
        frost.setRenderEffect(RenderEffect.createBlurEffect(dp(12),dp(12),Shader.TileMode.CLAMP));
    }
    String playLabel(Movie m){
        return History.count(m)>1?"续播第 "+(episode(m)+1)+" 集":pos(m,0)>0?"继续播放":"立即播放";
    }
    void changeHero(int d){
        if(hero!=null)hero.step(d);
    }
    Movie activePick(){return pick(feature);}
    Movie pick(int index){
        Movie movie=picks.get(selected[index]);
        if(pref.contains("first"))
            for(Movie alternative:picks)
                if(alternative.title.equals(movie.title)&&alternative.source==Sources.first())return alternative;
        return movie;
    }
    void drawHero(){
        LinearLayout bar=header;bar.removeAllViews();add(bar,cat(),34,34);gap(bar,8);
        String[] tabs={"推荐","电影","剧集","动漫"};
        for(int i=0;i<tabs.length;i++){
            final int n=i;
            LinearLayout item=col();item.setGravity(Gravity.CENTER);gap(item,6);
            add(item,text(tabs[i],i==0?18:16,i==0?W:0xffebebeb,i==0),H,31);
            View line=new View(this);if(i==0)homeUnderline=line;line.setBackground(rounded(i==0?RED:0,3));add(item,line,16,2);
            flex(bar,item,52);
            click(item,()->{Motion.tick(item);if(n==0){scroll.smoothScrollTo(0,0);changeHero(1);restartSlide();}else {tab=1;category=n==1?0:n==2?3:11;render();}});
        }
        add(bar,icon(4,W,24,"搜索",()->go(4)),47,54);headerTone();
    }
    HorizontalScrollView rail(LinearLayout line,int id){
        HorizontalScrollView h=strip(line);
        h.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(tab==0&&v.isAttachedToWindow())rails.put(id,x);});
        int restore=rails.getOrDefault(id,0);if(restore>0)h.post(()->h.scrollTo(restore,0));
        return h;
    }
    void sectionTitle(LinearLayout parent,String title,Runnable onMore){
        LinearLayout line=row();pad(line,16,0);flex(line,text(title,19,W,true),48);
        if(onMore!=null){add(line,icon(6,MUTE,17,"查看全部",null),22,30);click(line,onMore);}
        add(parent,line,W,H);
    }
    void historyRow(){
        historyDirty=false;resumeBars.clear();homeHistory.removeAllViews();List<Movie> history=History.continuing();
        if(history.isEmpty())return;
        sectionTitle(homeHistory,"继续观看",()->go(3));
        LinearLayout list=row();pad(list,16,0);
        for(Movie m:history.subList(0,Math.min(10,history.size()))){
            FrameLayout tile=new FrameLayout(this);tile.setBackground(rounded(DIM,8));tile.setClipToOutline(true);
            ImageView pic=new ImageView(this);picture(pic,m.pic);add(tile,pic,W,W);
            add(tile,fade(0x00000000,0x11000000,0xa0000000),W,W);
            layer(tile,icon(7,W,15,"播放",null),30,30,Gravity.LEFT|Gravity.BOTTOM,3,6);
            ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            resumeBars.add(progress);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(RED));
            progress.setProgress(pref.getInt("progress:"+m.key(),0));layer(tile,progress,W,7,Gravity.BOTTOM,0,0);
            LinearLayout card=col();add(card,tile,W,96);gap(card,6);
            LinearLayout caption=row();flex(caption,single(m.title,14,W,true),24);
            int next=episode(m)+1;
            if(next<History.count(m))add(caption,icon(21,MUTE,16,"播放下一集",()->launch(new Intent(this,Watch.class)
                .putExtra("movie",m.stub().toString()).putExtra("auto",true).putExtra("episode",next))),36,29);
            add(card,caption,W,29);add(card,single(History.caption(m),12,MUTE,false),W,19);
            click(card,()->watch(m,true));
            card.setOnLongClickListener(v->{
                confirm("移出继续观看","《"+m.title+"》将从首页隐藏，观看进度仍保留在「我的」里。","移除",false,()->{
                    pref.edit().putBoolean("hidden:"+m.key(),true).apply();historyRow();
                    notice("已从继续观看移除","撤销",()->{pref.edit().remove("hidden:"+m.key()).apply();historyRow();});
                });return true;
            });
            add(list,card,174,H);gap(list,11);
        }
        add(homeHistory,rail(list,-1),W,H);gap(homeHistory,9);
    }
    void fetchCategory(int source,int type,int page,java.util.function.Consumer<List<Movie>> done){
        request(source,category(source,type,page),done);
    }
    void loadRow(LinearLayout section,int type,int token){
        section.removeAllViews();
        sectionTitle(section,sections[type],()->{category=type;tab=1;render();});
        LinearLayout line=row();pad(line,16,0);add(section,rail(line,type),W,H);gap(section,9);
        if(cache.containsKey(type)){fillRow(line,cache.get(type));return;}
        add(line,new Motion.Loading(this),Math.max(488,width()),193);
        int src=Sources.first();
        fetchCategory(src,type,1,rows->{
            if(token!=homeToken)return;
            if(rows!=null&&!rows.isEmpty()){cache.put(type,rows);fillRow(line,rows);if(tab==0)Motion.stagger(line,dp(10));}
            else fetchCategory(Sources.next(src),type,1,alt->{
                if(token!=homeToken)return;
                if(alt!=null&&!alt.isEmpty()){cache.put(type,alt);fillRow(line,alt);if(tab==0)Motion.stagger(line,dp(10));}
                else {line.removeAllViews();add(line,button("加载失败，点此重试",DIM,W,()->loadRow(section,type,token)),H,44);}
            });
        });
    }
    void fillRow(LinearLayout line,List<Movie> movies){
        line.removeAllViews();
        for(Movie m:movies.subList(0,Math.min(10,movies.size()))){add(line,card(m,112),112,H);gap(line,10);}
    }
    View card(Movie m,int w){return card(m,w,false);}
    View card(Movie m,int w,boolean searchResult){
        LinearLayout item=col();ImageView pic=new ImageView(this);pic.setBackground(rounded(DIM,7));pic.setClipToOutline(true);
        picture(pic,m.pic);add(item,pic,W,(int)(w*1.46));
        add(item,single(m.title,14,0xffefefef,true),W,29);
        Map<Integer,Movie> options=matches.get(m.matchKey());
        if(searchResult && options!=null){
            add(item,single((m.year.isEmpty()?"":m.year+"  ·  ")+options.size()+" 源 · "+finder.tag(m),12,MUTE,false),W,19);
            click(item,()->{
                org.json.JSONArray refs=new org.json.JSONArray();
                for(Movie result:options.values())refs.put(result.stub());
                launch(new Intent(this,Watch.class).putExtra("movie",m.stub().toString()).putExtra("refs",refs.toString()));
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
            add(line,card(rows.get(i),w,input!=null&&p==listing),w,H);
        }
        gap(p,12);
    }
    void browse(){
        heading("分类");LinearLayout filters=row();pad(filters,16,8);
        for(int i=0;i<types.length;i++){
            final int type=i;TextView b=button(types[i],i==category?tint(35):0,i==category?RED:MUTE,()->{if(category!=type){Motion.tick(filters);category=type;render();}});if(i==category)categoryButton=b;b.setSelected(i==category);add(filters,b,H,42);gap(filters,8);
        }
        HorizontalScrollView options=strip(filters);add(body,options,W,H);
        options.post(()->options.scrollTo(Math.max(0,filters.getChildAt(2*category).getLeft()-dp(104)),0));
        listing=col();add(body,listing,W,H);
        List<List<Movie>> loaded=pages.get(category);
        if(loaded==null||loaded.isEmpty())loadPage(1);
        else for(int j=0;j<loaded.size();j++){
            LinearLayout area=col();add(listing,area,W,H);
            if(j+1==loaded.size())pageData(area,loaded.get(j),j+1);
            else grid(area,loaded.get(j),"");
        }
    }
    void loadPage(int page){
        int token=browseToken;LinearLayout area=col();add(listing,area,W,H);
        int type=category;message(area,"正在加载…");
        int first=Sources.first();
        fetchCategory(first,type,page,r->{
            if(token!=browseToken)return;
            if(r!=null&&!r.isEmpty())pageData(area,r,page);
            else fetchCategory(Sources.next(first),type,page,alt->{
                if(token==browseToken)pageData(area,alt,page);
            });
        });
    }
    void pageData(LinearLayout area,List<Movie> data,int page){
        area.removeAllViews();
        if(data!=null){
            List<List<Movie>> loaded=pages.computeIfAbsent(category,k->new ArrayList<>());
            if(loaded.size()==page-1){loaded.add(data);if(tab==1)Motion.reveal(area,0,dp(9),200);}
        }
        if(data!=null)grid(area,data,"暂无更多内容");
        if(data!=null&&data.isEmpty())return;
        TextView more=button(data==null?"加载失败，点击重试":"加载更多",DIM,W,()->{});
        click(more,()->{if(data==null)listing.removeView(area);else area.removeView(more);loadPage(data==null?page:page+1);});add(area,more,W,48);
    }
    void searchPage(){
        LinearLayout bar=row();pad(bar,5,8);add(bar,icon(5,W,22,"返回",this::back),42,44);
        input=new EditText(this);input.setHint("搜索电影、剧集");input.setText(keyword);input.setSelection(keyword.length());input.setSingleLine();
        input.setTextSize(16);input.setBackground(rounded(PANEL,22));input.setTextColor(W);input.setHintTextColor(MUTE);
        pad(input,12,0);input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);input.setOnEditorActionListener((v,id,e)->{submit();return true;});
        FrameLayout field=new FrameLayout(this);
        input.setPadding(dp(40),0,dp(44),0);input.setHighlightColor(tint(90));add(field,input,W,W);
        layer(field,icon(4,MUTE,17,"",null),40,44,Gravity.LEFT|Gravity.CENTER_VERTICAL,1,0);
        erase=icon(17,MUTE,19,"清空关键词",()->{
            input.setText("");input.requestFocus();
            getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);
        });
        erase.setVisibility(keyword.isEmpty()?View.GONE:View.VISIBLE);
        layer(field,erase,43,44,Gravity.RIGHT|Gravity.CENTER_VERTICAL,0,0);flex(bar,field,46);
        add(bar,button("搜索",0,RED,this::submit),H,44);add(body,bar,W,H);
        listing=col();add(body,listing,W,H);
        finder=new Finder(this);finder.attach();
        if(!keyword.isEmpty()){submit();return;}
        finder.suggestions("");
        input.requestFocus();input.postDelayed(()->{if(input!=null&&keyword.isEmpty()) getSystemService(InputMethodManager.class).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT);},180);
    }
    void submit(){if(finder!=null)finder.submit();}
    void preference(int symbol,String name,String value,Runnable action){
        LinearLayout line=row();pad(line,18,0);add(body,line,W,56);
        add(line,icon(symbol,0xffe0e2ea,21,name,null),24,32);gap(line,13);
        TextView title=single(name,16,W,false);add(line,title,H,50);
        title.setOnClickListener(v->line.performClick());
        gap(line,12);TextView status=single(value,14,MUTE,false);if(symbol==23)themeName=status;
        status.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);flex(line,status,W);
        gap(line,8);add(line,icon(6,MUTE,16,"",null),16,30);
        click(line,action);
    }
    void profile(){
        heading("我的");
        LinearLayout profile=row();pad(profile,16,14);add(profile,cat(),68,68);gap(profile,13);
        LinearLayout word=col();add(word,text("小集影视",21,W,true),H,33);add(word,text("陪你再看一集。",14,MUTE,false),H,26);add(profile,word,H,H);add(body,profile,W,H);
        if(BuildConfig.BUILD_TYPE.equals("edge")){
            LinearLayout sample=row();pad(sample,16,6);
            add(sample,edgeButton=button("▶  试播画面延伸  ·  离线",RED,W,()->
                launch(new Intent(this,Watch.class).putExtra("edgeDemo",true))),W,46);
            add(body,sample,W,H);
        }
        preference(13,"离线缓存","",()->launch(new Intent(this,Downloads.class)));
        preference(16,"管理片源",Sources.all.get(Sources.first()).name,()->launch(new Intent(this,Manage.class)));
        preference(23,"外观与主题",skins[theme],()->go(5));
        gap(body,14);
        LinearLayout bar=row();pad(bar,16,0);flex(bar,text("观看记录",20,W,true),52);
        List<Movie> items=saved("recent");
        if(!items.isEmpty())add(bar,clearHistory=button("清空",0,RED,()->confirm("清空观看记录",
            "将删除这台手机上的全部观看记录和播放进度，收藏与缓存会保留。此操作无法撤销。","确认清空",true,()->{
                SharedPreferences.Editor e=pref.edit().remove("recent");
                for(String k:pref.getAll().keySet())if(k.startsWith("time:")||k.startsWith("ep:")||k.startsWith("progress:")||k.startsWith("length:")||k.startsWith("seen:")||k.startsWith("lastSite:")||k.startsWith("count:")||k.startsWith("finished:")||k.startsWith("part:")||k.startsWith("hidden:"))e.remove(k);
                e.apply();render();})),H,42);
        add(body,bar,W,H);
        grid(body,items,"看过的影片会显示在这里");
        message(body,"小集影视  ·  Android   ·   "+BuildConfig.VERSION_NAME);
    }
}
