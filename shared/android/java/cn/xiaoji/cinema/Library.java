package cn.xiaoji.cinema;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.text.Html;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.io.*;
import java.net.*;

import java.util.function.Consumer;

final class Library {
    static final ExecutorService pool = Executors.newFixedThreadPool(7);
    static final Handler main = new Handler(Looper.getMainLooper());
    static final String[] names = new String[2], endpoints = new String[2];
    static final List<Movie> picks = new ArrayList<>();
    static SharedPreferences pref;
    static String read(InputStream stream) throws IOException {
        try (InputStream in=stream; ByteArrayOutputStream buf=new ByteArrayOutputStream()) {
            byte[] block=new byte[8192];
            for(int n;(n=in.read(block))!=-1;) {
                if(buf.size()+n>8000000) throw new IOException("response too large");
                buf.write(block,0,n);
            }
            return buf.toString("UTF-8");
        }
    }
    static void init(Context context) {
        if(pref!=null) return;
        try {
            JSONArray sources=new JSONObject(read(context.getAssets().open("sources.json"))).getJSONArray("sites");
            for(int i=0;i<2;i++) {
                names[i]=sources.getJSONObject(i).getString("name");
                endpoints[i]=sources.getJSONObject(i).getString("api");
            }
            JSONArray seed=new JSONArray(read(context.getAssets().open("featured.json")));
            for(int i=0;i<seed.length();i++) picks.add(new Movie(seed.getJSONObject(i)));
            pref=context.getSharedPreferences("library",Context.MODE_PRIVATE);
            Sources.init();
        } catch(Exception e) {throw new IllegalStateException(e);}
    }
    static final class Episode {
        final String name,url;
        Episode(String n,String u){name=n;url=u;}
    }
    static final class Movie {
        final JSONObject data;
        final String title,id,year,pic,kind,desc,remark,area,actors;
        final int source;
        final List<Episode> episodes=new ArrayList<>();
        Movie(JSONObject o){
            data=o;
            source=o.optInt("source"); id=get("vod_id"); title=get("vod_name");
            year=get("vod_year"); pic=get("vod_pic"); area=get("vod_area");
            kind=get("type_name"); remark=get("vod_remarks");
            desc=Html.fromHtml(get("vod_content"),0).toString().trim();
            actors=get("vod_actor").replace(",", "  ");
            for(String line:get("vod_play_url").split("\\$\\$\\$")){
                for(String item:line.split("#")){
                    String[] parts=item.split("\\$",2);
                    String url=parts[parts.length-1].trim();
                    if(url.startsWith("https://") && (url.contains(".m3u8")||url.contains(".mp4")))
                        episodes.add(new Episode(parts.length==2?parts[0]:"正片",url));
                }
                if(!episodes.isEmpty()) break;
            }
        }
        String get(String key){return data.isNull(key)?"":data.optString(key).trim();}
        String key(){return title+"|"+year;}
        String more(){
            List<String> meta=new ArrayList<>();
            for(String s:new String[]{year,area,kind}) if(!s.isEmpty()) meta.add(s);
            return android.text.TextUtils.join("   ·   ",meta);
        }
        JSONObject stub(){
            JSONObject out=new JSONObject();
            try{
                for(String key:new String[]{"source","vod_id","vod_name","vod_year","vod_pic","type_name","vod_area","vod_remarks"})
                    out.put(key,data.opt(key));
            }catch(JSONException ignored){}
            return out;
        }
    }
    static List<Movie> saved(String list) {
        List<Movie> out=new ArrayList<>();
        try{
            JSONArray a=new JSONArray(pref.getString(list,"[]"));
            for(int i=0;i<a.length();i++)out.add(new Movie(a.getJSONObject(i)));
        }catch(Exception ignored){}
        return out;
    }
    static boolean favorite(Movie m){
        for(Movie item:saved("fav")) if(item.key().equals(m.key()))return true;
        return false;
    }
    static void save(String list,Movie m,boolean add){
        JSONArray a=new JSONArray();
        if(add)a.put(m.stub());
        for(Movie other:saved(list)) if(!other.key().equals(m.key()) && a.length()<200)a.put(other.stub());
        pref.edit().putString(list,a.toString()).apply();
    }
    static int episode(Movie m){return pref.getInt("ep:"+m.key(),0);}
    static long pos(Movie m,int ep){return pref.getLong("time:"+m.key()+ep,0);}
    static void request(int src,String query,Consumer<List<Movie>> cb){
        pool.execute(()->{
            List<Movie> out=new ArrayList<>();
            try{
                Sources.Site site=Sources.all.get(src);
                if(site==null||query==null){main.post(()->cb.accept(null));return;}
                JSONArray a=Sources.fetch(site.api,"ac=detail&"+query).getJSONArray("list");
                for(int i=0;i<a.length();i++){
                    Movie m=new Movie(a.getJSONObject(i).put("source",src));
                    if(m.title.isEmpty() || m.kind.contains("伦理") || m.kind.contains("成人"))continue;
                    out.add(m);
                }
                main.post(()->cb.accept(out));
            }catch(Exception e){main.post(()->cb.accept(null));}

        });
    }
    static String search(String title){return "wd="+Uri.encode(title)+"&pg=1";}
    static final String[] types={"动作","喜剧","科幻","国产剧","动画","悬疑","爱情","剧情","韩剧","欧美剧","综艺","动漫"};
    static final int[][] categories={{6,7,9,13,29,24,8,11,15,16,34,38},{6,7,9,13,39,23,8,11,15,14,25,29}};
    static String category(int src,int type,int page){int id=Sources.all.get(src).types[type];return id==0?null:"t="+id+"&pg="+page;}
}
