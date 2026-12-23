package cn.xiaoji.cinema;

import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import org.json.JSONArray;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.Screen.*;

final class Finder {
    final Main w;
    final LinkedHashSet<String> names=new LinkedHashSet<>();
    final Map<String,Movie> results=new LinkedHashMap<>();
    final List<String> recent=new ArrayList<>();
    static volatile char[] initials;
    final String[] genres={"全部","电影","剧集","综艺","动漫"};
    String type="全部",year="年份",quality="画质",count="片源数";
    int pending,success,requestToken;
    boolean firstResults;
    HorizontalScrollView filters;
    final Runnable redraw=new Runnable(){
        public void run(){
            if(w.finder!=Finder.this||w.gone()||requestToken!=w.generation)return;
            if(w.interacting){main.postDelayed(this,80);return;}
            show();
        }
    };
    boolean setting;
    Finder(Main w){this.w=w;}
    void attach(){
        try{JSONArray a=new JSONArray(pref.getString("queries","[]"));for(int i=0;i<a.length();i++)recent.add(a.getString(i));}catch(Exception ignored){}
        names.addAll(recent);
        for(List<Movie> group:Arrays.asList(saved("recent"),saved("fav"),picks))for(Movie m:group)names.add(m.title);
        for(List<Movie> group:w.cache.values())for(Movie m:group)names.add(m.title);
        Collections.addAll(names,"流浪地球2","西游记","长安三万里","山海情","飞驰人生2","三体","庆余年","狂飙","繁花","红楼梦","哪吒","甄嬛传","唐朝诡事录","星际穿越","凡人修仙传");
        if(initials==null)pool.execute(()->{
            try{
                char[] map=new char[65536];
                for(String row:read(w.getAssets().open("initials.txt")).split("\n")){
                    int k=row.indexOf(' ');if(k<1)continue;
                    for(int i=k+1;i<row.length();i++)map[row.charAt(i)]=row.charAt(0);
                }
                map['长']='c';map['传']='z';map['哪']='n';map['行']='x';
                initials=map;
                main.post(()->{if(w.finder==this&&w.keyword.isEmpty()&&w.input.getText().length()>0)suggestions(w.input.getText().toString());});
            }catch(Exception ignored){}
        });
        w.input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable text){
                if(w.finder!=Finder.this)return;
                w.erase.setVisibility(text.length()==0?View.GONE:View.VISIBLE);
                if(setting)return;
                w.generation++;w.keyword="";suggestions(text.toString().trim());
            }
        });
    }
    static String initials(String text){
        StringBuilder out=new StringBuilder();char[] map=initials;
        for(char c:text.toLowerCase(Locale.ROOT).toCharArray()){
            if(map!=null&&map[c]!=0)out.append(map[c]);
            else if(c>='a'&&c<='z'||Character.isDigit(c))out.append(c);
        }
        return out.toString();
    }
    void save(){pref.edit().putString("queries",new JSONArray(recent).toString()).apply();}
    void pick(String name){
        setting=true;w.input.setText(name);w.input.setSelection(name.length());setting=false;submit();
    }
    void entry(String title,boolean remove){
        LinearLayout line=w.row();w.pad(line,17,0);
        w.add(line,w.icon(remove?31:4,w.MUTE,16,"",null),20,32);w.gap(line,10);
        TextView q=w.single(title,15,W,false);w.flex(line,q,48);w.click(q,()->pick(title));
        if(remove)w.add(line,w.icon(17,w.MUTE,17,"删除 "+title,()->{recent.remove(title);names.remove(title);save();suggestions("");}),44,44);
        else w.add(line,w.icon(6,w.MUTE,16,"",null),28,44);
        w.click(line,()->pick(title));w.add(w.listing,line,W,H);
    }
    void suggestions(String raw){
        w.listing.removeAllViews();w.scroll.scrollTo(0,0);
        String key=raw.toLowerCase(Locale.ROOT);
        if(key.isEmpty()&&!recent.isEmpty()){
            w.sectionTitle(w.listing,"最近搜索",null);
            for(String title:recent)entry(title,true);
        }
        Set<String> featured=new HashSet<>();
        if(key.isEmpty()){
            LinearLayout posters=w.row();w.pad(posters,16,0);
            for(Movie movie:picks){
                if(movie.pic.isEmpty()||recent.contains(movie.title)||!featured.add(movie.title))continue;
                w.add(posters,w.card(movie,104),104,H);w.gap(posters,10);
                if(featured.size()==8)break;
            }
            if(!featured.isEmpty()){
                w.sectionTitle(w.listing,"发现影片",null);w.add(w.listing,w.strip(posters),W,H);w.gap(w.listing,6);
            }
        }
        w.sectionTitle(w.listing,key.isEmpty()?"试试这些":"片名联想",null);
        int n=0;
        for(String title:names){
            if(key.isEmpty()&&(recent.contains(title)||featured.contains(title)))continue;
            if(title.toLowerCase(Locale.ROOT).contains(key)||initials(title).startsWith(key)){
                entry(title,false);if(++n==9)break;
            }
        }
        if(n==0)w.message(w.listing,"本地没有匹配片名，点搜索查询全部片源");
    }
    void submit(){
        String query=w.input.getText().toString().trim();
        if(query.isEmpty()){w.input.requestFocus();Motion.pulse(w.input);w.notice("请输入片名",null,null);return;}
        if(pending>0&&requestToken==w.generation&&w.keyword.equals(query))return;
        if(query.matches("[a-zA-Z0-9]{2,}"))for(String title:names)
            if(!title.matches("[a-zA-Z0-9]+")&&initials(title).equalsIgnoreCase(query)){pick(title);return;}
        w.keyword=query;
        recent.remove(query);recent.add(0,query);if(recent.size()>10)recent.remove(10);save();
        w.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(w.input.getWindowToken(),0);
        main.removeCallbacks(redraw);firstResults=true;filters=null;
        int token=++w.generation;requestToken=token;w.scroll.scrollTo(0,0);
        w.listing.removeAllViews();Appearance.waiting(w,w.listing);
        w.matches.clear();results.clear();type="全部";year="年份";quality="画质";count="片源数";
        List<Integer> ids=Sources.order();pending=ids.size();success=0;
        for(int src:ids)request(src,search(query),rows->{
            if(token!=w.generation||w.gone())return;
            if(rows!=null){
                success++;rows.sort(Comparator.comparing(m->!m.title.equals(query)));
                for(Movie m:rows)if(!m.episodes.isEmpty()){
                    names.add(m.title);
                    w.matches.computeIfAbsent(m.matchKey(),k->new LinkedHashMap<>()).put(m.source,m);
                    if(src==Sources.first()||!results.containsKey(m.matchKey()))results.put(m.matchKey(),m);
                }
            }
            if(--pending==0||!results.isEmpty()){
                main.removeCallbacks(redraw);
                if(firstResults||pending==0)redraw.run();else main.postDelayed(redraw,115);
            }
        });
    }
    static String genre(Movie m){
        String k=m.kind;
        if(k.contains("综艺"))return "综艺";
        if(k.contains("动漫")||k.contains("动画"))return "动漫";
        if(k.endsWith("剧")||k.contains("连续剧")||k.contains("电视剧")||m.episodes.size()>1)return "剧集";
        return "电影";
    }
    String tag(Movie m){
        String q=pref.getString("quality:"+m.matchKey(),"")+" "+m.remark+" "+m.get("vod_version");
        q=q.toLowerCase(Locale.ROOT);
        return q.contains("4k")||q.contains("2160")?"4K":q.contains("1080")?"1080p":q.contains("720")?"720p":"未知";
    }
    void filter(LinearLayout line,String title,String label,String[] opts,java.util.function.Consumer<String> apply){
        int selected=Arrays.asList(opts).indexOf(label);
        boolean active=selected>0;
        String[] names=opts.clone();
        if(names[0].equals(title))names[0]="不限";
        int columns=Arrays.stream(names).anyMatch(s->s.length()>6)?1:title.equals("片源数")?2:3;
        w.add(line,w.button(label+" ﹀",active?w.tint(30):w.PANEL,active?w.RED:W,()->{
            int generation=w.generation;
            w.options("筛选"+title,names,selected,columns,j->{
                if(w.finder!=this||generation!=w.generation)return;
                apply.accept(opts[j]);w.scroll.scrollTo(0,0);show();Motion.reveal(w.listing,0,w.dp(4),155);
            });
        }),H,37);w.gap(line,7);
    }
    void show(){
        w.listing.removeAllViews();
        if(success==0){w.add(w.listing,w.button("网络连接失败，点击重试",w.DIM,W,this::submit),W,50);return;}
        TreeSet<String> years=new TreeSet<>(Collections.reverseOrder());
        List<Movie> list=new ArrayList<>();
        for(Movie m:results.values()){
            if(!m.year.isEmpty())years.add(m.year);
            int num=w.matches.get(m.matchKey()).size();
            if((type.equals("全部")||genre(m).equals(type))&&(year.equals("年份")||m.year.equals(year))
                &&(quality.equals("画质")||quality.equals(tag(m)))&&(count.equals("片源数")||num>=count.charAt(0)-'0'))list.add(m);
        }
        LinearLayout line=w.row();w.pad(line,15,6);
        List<String> ys=new ArrayList<>(years);ys.add(0,"年份");
        filter(line,"类型",type,genres,s->type=s);filter(line,"年份",year,ys.toArray(new String[0]),s->year=s);
        filter(line,"画质",quality,new String[]{"画质","4K","1080p","720p","未知"},s->quality=s);
        filter(line,"片源数",count,new String[]{"片源数","2 个以上","3 个以上","4 个以上"},s->count=s);
        int offset=filters==null?0:filters.getScrollX();
        HorizontalScrollView next=w.strip(line);
        filters=next;w.add(w.listing,next,W,H);
        if(offset>0)next.post(()->next.scrollTo(offset,0));
        TextView note=w.text(list.size()+" 部  ·  "+(pending>0?"仍在搜索  ·  ":"")+"画质参考片源标注或最近检测",12,w.MUTE,false);
        w.pad(note,16,8);w.add(w.listing,note,W,H);
        w.grid(w.listing,list,"未找到匹配内容，试试调整条件或缩短片名。");
        if(firstResults){firstResults=false;Motion.reveal(w.listing,0,w.dp(10),210);}
    }
}
