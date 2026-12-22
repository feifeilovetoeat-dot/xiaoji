package cn.xiaoji.cinema;

import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation;
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool;
import java.security.MessageDigest;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;
import cn.xiaoji.cinema.Library.Movie;

public class Main extends Screen {
    final String[] tabs={"首页","电影","剧集","动漫","收藏","历史","搜索","片源"};
    final int[][] filters={{},{0,1,2,5,6,7},{3,8,9,10},{4,11}};
    final int[] seed={1,2,4,6,8};
    final TextView[] menu=new TextView[tabs.length];
    final Map<Integer,List<Movie>> cache=new HashMap<>();
    int tab,index,category,page=1,epoch,group=0,offset=0;
    int prefSource;
    int[] groups;
    String keyword="";
    boolean returning;
    LinearLayout heroInfo,body,tiles,filtersBar;
    FrameLayout hero;
    ImageView poster;
    TextView play,fav,next,rowName,counter;
    EditText input;
    HorizontalScrollView carousel;
    List<Movie> visible=Collections.emptyList();
    final Runnable rotate=new Runnable(){
        public void run(){
            if(tab==0 && showing && hasWindowFocus() && getCurrentFocus()==play)feature(1);
            main.postDelayed(this,10500);
        }
    };
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);prefSource=Sources.first();render();
        main.postDelayed(rotate,10500);
    }
    @Override protected void onDestroy(){epoch++;main.removeCallbacks(rotate);super.onDestroy();}
    @Override protected void onPause(){super.onPause();returning=true;}
    @Override protected void onResume(){
        super.onResume();if(!returning)return;returning=false;
        if(prefSource!=Sources.first()){prefSource=Sources.first();cache.clear();render();return;}
        if(tab==0){
            updateButtons();
            if(group==0&&groups[group]==-1)showShelf(false);
            if(groups[0]!=-1&&!saved("recent").isEmpty()){
                int[] updated=new int[groups.length+1];updated[0]=-1;
                System.arraycopy(groups,0,updated,1,groups.length);groups=updated;
                if(tiles.hasFocus())group++;else showShelf(false);
            }
        }
        if(tab==4||tab==5){boolean wasInside=tiles!=null&&tiles.hasFocus();local(wasInside);}
    }
    @Override void back(){
        if(input!=null)hideKeyboard();
        if(tab!=0){open(0);return;}
        if(getCurrentFocus()!=play){group=0;showShelf(false);play.requestFocus();return;}
        super.back();
    }
    void open(int t){
        if(t==7){startActivity(new Intent(this,Manage.class));return;}
        if(input!=null)hideKeyboard();
        tab=t;group=offset=0;page=1;
        if(t>0&&t<4)category=filters[t][0];
        render();
        if(t>0&&t<4)filtersBar.getChildAt(0).requestFocus();
        if(t==6)input.requestFocus();
    }
    void render(){
        epoch++;input=null;tiles=null;
        root.removeAllViews();
        if(tab==0)home();else{
            body=col();body.setPadding(dp(47),dp(91),dp(47),dp(22));add(root,body,W,W);
        }
        LinearLayout nav=row();nav.setPadding(dp(47),dp(15),dp(47),0);
        add(nav,cat(),47,47);gap(nav,9);
        add(nav,text("小集影视",23,W,true),H,50);gap(nav,36);
        for(int i=0;i<tabs.length;i++){
            final int n=i;
            if(n==6)flex(nav,new Space(this),1);
            TextView v=button(tabs[i],i>=6?0xde27272e:0,i==tab||i>=6?W:0xffdedee3,()->open(n));menu[i]=v;
            v.setTextSize(0,dp(18));pad(v,7,0);
            if(i==tab){
                StateListDrawable bg=new StateListDrawable();
                bg.addState(new int[]{android.R.attr.state_focused},rounded(RED,8));
                LayerDrawable base=new LayerDrawable(new Drawable[]{rounded(0,1),rounded(RED,3)});
                base.setLayerInset(1,dp(25),dp(39),dp(25),0);bg.addState(new int[0],base);v.setBackground(bg);
            }
            add(nav,v,i>=6?78:76,42);gap(nav,i>=6?10:7);
            v.setOnKeyListener((view,k,e)->{
                if(e.getAction()!=0)return false;
                if(k==20){if(tab==0)play.requestFocus();else if(input!=null)input.requestFocus();
                    else if(tab<4)filtersBar.getChildAt(0).requestFocus();else if(tiles!=null)tiles.requestFocus();return true;}
                if(k==21||k==22){menu[Math.max(0,Math.min(tabs.length-1,n+(k==21?-1:1)))].requestFocus();return true;}
                return false;
            });
        }
        layer(root,nav,W,77,Gravity.TOP,0,0);
        if(tab==0)play.requestFocus();
        else if(tab<4)browse();else if(tab==6)searchPage();else local(true);
    }
    // Keep the upper third of a portrait cover in the landscape header.
    static class HeaderCrop extends BitmapTransformation {
        @Override protected Bitmap transform(BitmapPool pool,Bitmap src,int w,int h){
            float scale=Math.max(w/(float)src.getWidth(),h/(float)src.getHeight());
            Bitmap result=pool.get(w,h,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(result);
            float dx=(w-src.getWidth()*scale)/2,dy=(h-src.getHeight()*scale)*.19f;
            c.drawBitmap(src,null,new RectF(dx,dy,dx+src.getWidth()*scale,dy+src.getHeight()*scale),
                     new Paint(Paint.FILTER_BITMAP_FLAG));c.setBitmap(null);return result;
        }
        @Override public void updateDiskCacheKey(MessageDigest digest){digest.update("XiaojiTV.header.1".getBytes(CHARSET));}
        @Override public boolean equals(Object o){return o instanceof HeaderCrop;}
        @Override public int hashCode(){return 3127;}
    }
    void home(){
        hero=new FrameLayout(this);layer(root,hero,W,398,Gravity.TOP,0,0);
        poster=new ImageView(this);poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
        layer(hero,poster,819,W,Gravity.RIGHT,0,0);
        View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{BG,BG,BG,0xe0080809,0x60080809,0x13080809,0x15080809}));
        add(hero,shade,W,W);add(hero,fade(0xe8080809,0x30080809,0x00000000,0x22080809,BG),W,W);
        heroInfo=col();layer(hero,heroInfo,555,187,Gravity.TOP,50,104);
        LinearLayout actions=row();
        play=button("▶  播放",W,BG,()->watch(active(),true));add(actions,play,140,47);gap(actions,14);
        fav=button("＋  收藏",0xb4404047,W,()->saveToggle(active(),fav));add(actions,fav,128,47);gap(actions,14);
        next=button("换一部  ›",0x992b2b30,W,()->feature(1));add(actions,next,120,47);
        layer(hero,actions,H,55,Gravity.TOP,50,269);
        for(TextView b:new TextView[]{play,fav,next})b.setOnKeyListener((v,k,e)->{
            if(e.getAction()!=0)return false;
            if(k==19)return menu[0].requestFocus();
            if(k==20){focusTile(0);return true;}
            if(k==21&&v==play){feature(-1);return true;}
            if(k==22&&v==next){feature(1);return true;}
            return false;
        });
        feature(0);
        LinearLayout shelf=col();
        LinearLayout head=row();pad(head,49,0);
        rowName=text("",22,W,true);flex(head,rowName,40);
        counter=text("",15,0xffc0c0c8,false);add(head,counter,H,40);add(shelf,head,W,41);
        tiles=row();tiles.setPadding(dp(46),dp(7),dp(46),0);tiles.setClipChildren(false);tiles.setClipToPadding(false);
        carousel=strip(tiles);add(shelf,carousel,W,240);
        layer(root,shelf,W,280,Gravity.BOTTOM,0,23);
        groups=saved("recent").isEmpty()?new int[]{2,3,0,4,1}:new int[]{-1,2,3,0,4,1};
        showShelf(false);
    }
    Movie active(){
        Movie a=picks.get(seed[index]);
        if(pref.contains("first"))for(Movie other:picks)if(other.title.equals(a.title)&&other.source==Sources.first())return other;
        return a;
    }
    void feature(int delta){
        index=(index+delta+seed.length)%seed.length;Movie m=active();
        Glide.with(this).load(m.pic).transform(new HeaderCrop()).override(dp(819),dp(398)).error(R.drawable.calico).into(poster);
        heroInfo.removeAllViews();
        LinearLayout mark=row();View pip=new View(this);pip.setBackground(rounded(RED,2));add(mark,pip,4,15);gap(mark,9);
        TextView feature=text("小集精选",15,0xfff6dbd2,true);feature.setLetterSpacing(.15f);add(mark,feature,H,24);gap(mark,14);
        for(int i=0;i<seed.length;i++){View dot=new View(this);dot.setBackground(rounded(i==index?RED:0x55eeeeee,4));add(mark,dot,i==index?17:6,6);gap(mark,6);}
        add(heroInfo,mark,W,27);gap(heroInfo,4);
        add(heroInfo,single(m.title,m.title.length()>7?43:50,W,true),W,73);
        add(heroInfo,single(m.more(),18,0xffdedee3,false),W,36);updateButtons();
    }
    void updateButtons(){
        Movie m=active();fav.setText(favorite(m)?"✓  已收藏":"＋  收藏");
        play.setText(pos(m,episode(m))>5000?"▶  继续播放":"▶  立即播放");
    }
    void query(List<Integer> order,int cur,int type,int pg,int token,java.util.function.Consumer<List<Movie>> cb){
        if(token!=epoch||gone())return;
        int id=order.get(cur);request(id,category(id,type,pg),items->{
            if(token!=epoch||gone())return;
            if((items==null||items.isEmpty())&&cur+1<order.size())query(order,cur+1,type,pg,token,cb);
            else cb.accept(items);
        });
    }
    boolean focusAfter;
    void showShelf(boolean focus){
        int token=++epoch;int t=groups[group];focusAfter=focus;
        String[] labels={"动作大片","轻松喜剧","科幻时刻","华语剧场","动画电影"};
        rowName.setText(t<0?"继续观看":labels[t]);
        counter.setText("上下切换片单    "+(group+1)+" / "+groups.length);
        tiles.removeAllViews();carousel.scrollTo(0,0);
        if(t<0){shelf(saved("recent"));return;}
        if(cache.containsKey(t)){shelf(cache.get(t));return;}
        TextView loading=button("正在加载…",DIM,MUTE,()->showShelf(true));add(tiles,loading,218,64);shelfKeys(loading,0);
        if(focus)loading.requestFocus();
        query(Sources.order(),0,t,1,token,items->{
            boolean take=loading.hasFocus();
            if(items==null||items.isEmpty()){loading.setText("无法加载 · 确认重试");return;}
            cache.put(t,items);focusAfter=take;shelf(items);
        });
    }
    void shelf(List<Movie> items){
        tiles.removeAllViews();visible=items;
        int i=0;
        for(Movie m:items){
            View tile=tile(m,groups[group]==-1);shelfKeys(tile,i++);add(tiles,tile,139,232);gap(tiles,14);
            if(i==20)break;
        }
        if(focusAfter)focusTile(0);
    }
    void focusTile(int n){
        View v=tiles.getChildAt(2*n);if(v!=null && v.requestFocus() && carousel!=null){
            carousel.post(()->{
                if(v.hasFocus())carousel.scrollTo(Math.max(0,v.getLeft()-dp(46)-dp(153)*3),0);
            });
        }
    }
    void shelfKeys(View tile,int n){
        tile.setOnKeyListener((v,key,e)->{
            if(e.getAction()!=0)return false;
            if(key==19){if(group==0)play.requestFocus();else {group--;showShelf(true);}return true;}
            if(key==20){if(group+1<groups.length){group++;showShelf(true);}return true;}
            if(key==21||key==22){focusTile(n+(key==21?-1:1));return true;}
            return false;
        });
    }
    View tile(Movie m,boolean history){
        LinearLayout l=col();pad(l,3,3);
        FrameLayout pic=new FrameLayout(this);pic.setBackground(rounded(DIM,7));pic.setClipToOutline(true);
        ImageView img=new ImageView(this);picture(img,m.pic);add(pic,img,W,W);
        if(history){
            int percent=pref.getInt("progress:"+m.key(),0);
            View progress=new View(this);progress.setBackgroundColor(RED);layer(pic,progress,Math.max(2,percent*133/100),4,Gravity.BOTTOM,0,0);
        }
        add(l,pic,W,188);gap(l,3);TextView label=single(m.title,16,W,true);pad(label,3,0);add(l,label,W,30);
        l.setContentDescription(m.title);click(l,()->watch(m,true));
        l.setOnFocusChangeListener((v,has)->{
            v.setBackground(has?rounded(W,10):null);label.setTextColor(has?BG:W);
            v.animate().scaleX(has?1.025f:1).scaleY(has?1.025f:1).setDuration(90).start();
        });return l;
    }
    void browse(){
        filtersBar=row();add(body,filtersBar,W,49);
        for(int t:filters[tab]){
            TextView b=button(types[t],t==category?W:DIM,t==category?BG:W,()->{
                category=t;page=1;offset=0;
                for(int i=0;i<filters[tab].length;i++){
                    boolean selected=category==filters[tab][i];
                    focusButton((TextView)filtersBar.getChildAt(i*2),selected?W:DIM,selected?BG:W);
                }
                loadGrid(true);
            });
            add(filtersBar,b,106,42);gap(filtersBar,12);
            b.setOnKeyListener((v,k,e)->{
                if(e.getAction()==0&&k==19)return menu[tab].requestFocus();
                return false;
            });
        }
        gridContainer();loadGrid(false);
    }
    void gridContainer(){
        tiles=col();tiles.setClipChildren(false);gap(body,7);add(body,tiles,W,H);
    }
    void loadGrid(boolean focus){
        int token=++epoch;
        if(tab==6){searchResults(focus);return;}
        busy();
        query(Sources.order(),0,category,page,token,items->showGrid(items,focus));
    }
    void busy(){
        tiles.removeAllViews();add(tiles,text("正在加载…",18,MUTE,false),W,90);
    }
    void local(boolean focus){
        if(tiles==null){
            LinearLayout header=row();flex(header,text(tab==4?"我的收藏":"观看历史",26,W,true),51);
            if(tab==5)add(header,button("清空历史",DIM,W,()->new android.app.AlertDialog.Builder(this)
                    .setMessage("清空本机历史和续播进度？").setNegativeButton("取消",null)
                    .setPositiveButton("清空",(d,i)->{
                        SharedPreferences.Editor edit=pref.edit().remove("recent");
                        for(String k:pref.getAll().keySet())if(k.startsWith("time:")||k.startsWith("ep:")||k.startsWith("progress:"))edit.remove(k);
                        edit.apply();offset=0;local(true);
                    }).show()),130,41);
            add(body,header,W,H);gridContainer();
        }
        showGrid(saved(tab==4?"fav":"recent"),focus);
    }
    static final int COUNT=14;
    void showGrid(List<Movie> data,boolean focus){
        visible=data==null?Collections.emptyList():data;
        tiles.removeAllViews();
        if(offset>=visible.size())offset=0;
        if(visible.isEmpty()){
            String msg=tab==4?"在影片页选择「收藏」，就能在这里找到它。":tab==5?"播放后会在这里显示进度。":
                    data==null?"连接失败，请重试或更换片源。":"没有找到相关影片。";
            add(tiles,text(msg,19,MUTE,false),W,95);
            if(tab==4||tab==5){if(focus)menu[tab].requestFocus();return;}
            TextView retry=button(page>1?"返回上一页":"重试",DIM,W,()->{if(page>1)page--;loadGrid(true);});
            add(tiles,retry,155,44);if(focus)retry.requestFocus();return;
        }
        int count=Math.min(COUNT,visible.size()-offset);
        ArrayList<View> cards=new ArrayList<>();LinearLayout line=null;
        for(int i=0;i<count;i++){
            if(i%7==0){line=row();line.setClipChildren(false);add(tiles,line,W,236);}
            else gap(line,14);
            View v=tile(visible.get(i+offset),tab==5);
            add(line,v,139,228);cards.add(v);
            final int n=i;
            v.setOnKeyListener((view,k,e)->{
                if(e.getAction()!=0)return false;
                if(k==21&&n%7==0)return true;
                if(k==22&&(n%7==6||n==count-1))return true;
                if(k==19&&n<7){
                    if(tab==4)return menu[4].requestFocus();
                    if(tab==6)return input.requestFocus();
                    if(tab<4){
                        for(int j=0;j<filters[tab].length;j++)if(filters[tab][j]==category)
                            return filtersBar.getChildAt(2*j).requestFocus();
                    }
                }
                if(k==20&&n<7&&count>7)return cards.get(Math.min(n+7,count-1)).requestFocus();
                return false;
            });
        }
        LinearLayout pager=row();gap(tiles,3);
        String label=tab<4?"第 "+page+" 页    ":"";
        flex(pager,text(label+(offset+1)+" – "+(offset+count)+"  /  "+visible.size(),15,MUTE,false),38);
        if(offset>0||page>1){
            add(pager,button("上一页",DIM,W,()->{
                if(offset>0){offset-=COUNT;showGrid(visible,true);}else{page--;loadGrid(true);}
            }),110,38);gap(pager,12);
        }
        if(offset+count<visible.size()||tab<4||tab==6&&visible.size()>=20)
            add(pager,button("下一页",DIM,W,()->{
                if(offset+count<visible.size()){offset+=COUNT;showGrid(visible,true);}
                else {page++;offset=0;loadGrid(true);}
            }),110,38);
        add(tiles,pager,W,H);
        if(focus)cards.get(0).requestFocus();
    }
    void searchPage(){
        LinearLayout line=row();input=new EditText(this);input.setSingleLine();input.setHint("按确认键输入片名  ·  支持拼音选字");
        input.setHintTextColor(MUTE);input.setTextColor(W);input.setText(keyword);input.setSelection(keyword.length());
        focusField(input);keyboard(input,false,this::submit);input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v,i,e)->{
            if(e==null||e.getAction()==KeyEvent.ACTION_UP)submit();return true;
        });
        flex(line,input,46);gap(line,14);add(line,button("搜索",DIM,W,this::submit),95,46);
        for(String word:new String[]{"流浪地球2","西游记","山海情"}){
            gap(line,10);add(line,button(word,DIM,W,()->{input.setText(word);submit();}),H,46);
        }
        add(body,line,W,50);gridContainer();
        if(!keyword.isEmpty())searchResults(false);
        else {
            add(tiles,text("小集精选",20,W,true),W,54);LinearLayout picksRow=row();
            for(int n:seed){add(picksRow,tile(picks.get(n),false),139,228);gap(picksRow,14);}
            add(tiles,picksRow,W,H);
        }
    }
    void hideKeyboard(){getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);}
    void submit(){
        keyword=input.getText().toString().trim();
        if(keyword.isEmpty()){input.requestFocus();input.performClick();return;}
        hideKeyboard();page=1;offset=0;searchResults(true);
    }
    void searchResults(boolean focus){
        int token=++epoch;busy();
        List<Integer> order=Sources.order();int[] pending={order.size(),0};
        Map<String,Movie> hits=new LinkedHashMap<>();
        String term=keyword;
        for(int id:order){
            request(id,"wd="+android.net.Uri.encode(term)+"&pg="+page,rows->{
                if(token!=epoch||gone())return;
                if(rows!=null){
                    pending[1]++;
                    for(Movie m:rows){
                        Movie old=hits.get(m.matchKey());
                        if(old==null||order.indexOf(m.source)<order.indexOf(old.source))hits.put(m.matchKey(),m);
                    }
                }
                if(--pending[0]!=0)return;
                List<Movie> items=new ArrayList<>(hits.values());items.sort(Comparator.comparing(m->!term.equals(m.title)));
                showGrid(pending[1]==0?null:items,focus);
            });
        }
    }
}
