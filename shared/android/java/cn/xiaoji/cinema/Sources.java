package cn.xiaoji.cinema;

import android.net.Uri;
import org.json.*;
import java.io.IOException;
import java.net.URL;
import java.util.*;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import javax.net.ssl.HttpsURLConnection;
import static cn.xiaoji.cinema.Library.*;

final class Sources {
    static final class Site {
        final int id;
        final String name,api;
        final int[] types;
        Site(int i,String n,String a,int[] t){id=i;name=n;api=a;types=t;}
        JSONObject json() throws JSONException {
            JSONArray mapped=new JSONArray();
            for(int t:types)mapped.put(t);
            return new JSONObject().put("id",id).put("name",name).put("api",api).put("types",mapped);
        }
    }
    static final Map<Integer, Site> all=new ConcurrentHashMap<>();
    static final String[][] aliases={
        {"动作片","动作电影","动作"},{"喜剧片","喜剧电影","喜剧"},{"科幻片","科幻电影","科幻"},
        {"国产剧","陆剧","大陆剧","内地剧","国产连续剧"},{"动画片","动画电影","动画","动漫电影"},
        {"悬疑片","悬疑","悬疑电影"},{"爱情片","爱情","爱情电影"},{"剧情片","剧情","剧情电影"},
        {"韩国剧","韩剧","韩国电视剧"},{"欧美剧","美剧","美国剧"},{"大陆综艺","国综","综艺","综艺片"},
        {"国产动漫","中国动漫","国创","动漫","日本动漫","日漫"}
    };
    static final String[] genres={"action","comedy","sciFi","series","animation","mystery",
        "romance","drama","korean","western","variety","anime"};
    // Preserve IDs 0 and 1 and the existing custom sequence. New bundles use explicit high IDs.
    private static final List<Integer> bundled=new ArrayList<>();
    private static final Set<Integer> packagedIds=new HashSet<>();
    static boolean builtIn(int id){return bundled.contains(id);}
    static String siteKey(String api){return api.replaceFirst("/(?=\\?|$)","").toLowerCase(Locale.ROOT);}
    static void init(JSONArray defaults)throws JSONException {
        all.clear();bundled.clear();packagedIds.clear();
        JSONArray extra=new JSONArray(pref.getString("custom","[]"));
        Map<String,Integer> savedIds=new HashMap<>();
        for(int i=0;i<extra.length();i++){
            JSONObject o=extra.getJSONObject(i);int id=o.getInt("id");
            if(id<2)continue;
            int[] ids=new int[genres.length];
            for(int t=0;t<ids.length;t++)ids[t]=o.getJSONArray("types").optInt(t);
            Site custom=new Site(id,o.getString("name"),o.getString("api"),ids);
            all.put(id,custom);savedIds.put(siteKey(custom.api),id);
        }
        for(int i=0;i<defaults.length();i++){
            JSONObject o=defaults.getJSONObject(i);
            String api=o.getString("api");
            int originalId=o.getInt("id");packagedIds.add(originalId);
            int id=savedIds.getOrDefault(siteKey(api),originalId);
            int[] types=new int[genres.length];
            JSONObject categories=o.getJSONObject("categories");
            for(int t=0;t<types.length;t++)types[t]=categories.getInt(genres[t]);
            all.put(id,new Site(id,o.getString("name"),api,types));
            bundled.add(id);
        }
    }
    static int first(){int id=pref.getInt("first",0);return all.containsKey(id)?id:0;}
    static List<Integer> order(){
        List<Integer> list=new ArrayList<>(all.keySet());list.removeAll(bundled);
        Collections.sort(list);list.addAll(0,bundled);
        list.remove(Integer.valueOf(first()));list.add(0,first());return list;
    }
    static int next(int id){
        for(int i:order())if(i!=id)return i;
        return 0;
    }
    static void persistSites(){
        JSONArray a=new JSONArray();
        // Keep the old custom record as an ID alias when its URL becomes built in.
        try{for(int i:order())if(!packagedIds.contains(i))a.put(all.get(i).json());}
        catch(JSONException e){throw new IllegalStateException(e);}
        pref.edit().putString("custom",a.toString()).apply();
    }
    static void remove(int id){
        if(builtIn(id))return;
        if(first()==id)pref.edit().putInt("first",0).apply();
        all.remove(id);persistSites();
    }
    static JSONObject fetch(String api,String query)throws Exception{
        String separator=api.contains("?")?"&":"?";
        HttpsURLConnection c=(HttpsURLConnection)new URL(api+separator+query).openConnection();
        try {
            c.setConnectTimeout(7000);c.setReadTimeout(11000);
            c.setRequestProperty("User-Agent","okhttp/4.12.0");
            String body=read(c.getInputStream()).trim();
            if(body.startsWith("\ufeff"))body=body.substring(1);
            return new JSONObject(body);
        }finally{c.disconnect();}
    }
    static String clean(String url) throws Exception {
        Uri uri=Uri.parse(url.trim());
        if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||url.contains(" ")||uri.getFragment()!=null)
            throw new IOException("请输入完整的 HTTPS 点播接口");
        Uri.Builder b=uri.buildUpon().clearQuery();
        for(String k:uri.getQueryParameterNames()){
            if(!Arrays.asList("ac","t","ids","pg","wd","h").contains(k))
                for(String v:uri.getQueryParameters(k))b.appendQueryParameter(k,v);
        }
        return b.build().toString();
    }
    interface Result {void done(Site site,String message);}
    static void test(String name,String address,Result result){
        pool.execute(()->{
            try{
                String api=clean(address);
                JSONObject root=fetch(api,"ac=list&pg=1");
                JSONArray list=root.optJSONArray("list");
                if(list==null||list.length()==0||!list.getJSONObject(0).has("vod_id"))throw new JSONException("list");
                JSONObject detail=fetch(api,"ac=detail&ids="+Uri.encode(list.getJSONObject(0).getString("vod_id")));
                JSONObject sample=detail.getJSONArray("list").getJSONObject(0);
                if(!sample.has("vod_name")||!sample.has("vod_play_url"))throw new JSONException("detail");
                int[] mapping=new int[aliases.length];
                JSONArray types=root.optJSONArray("class");int count=0;
                if(types!=null)for(int i=0;i<aliases.length;i++){
                    outer:for(String match:aliases[i])for(int j=0;j<types.length();j++){
                        JSONObject t=types.getJSONObject(j);
                        if(match.equals(t.optString("type_name").trim())&&t.optInt("type_id")>0){
                            mapping[i]=t.optInt("type_id");count++;break outer;
                        }
                    }
                }
                Site site=new Site(-1,name.isEmpty()?Uri.parse(api).getHost():name,api,mapping);
                String msg="接口可用，匹配 "+count+" 个分类。"+(new Movie(sample).episodes.isEmpty()?"样片未提供支持的 HTTPS 直链。":"已识别播放地址。");
                main.post(()->result.done(site,msg));
            } catch(Exception e){
                String why=e instanceof JSONException?"未识别到苹果 CMS 的 JSON 点播数据":e instanceof IOException && "请输入完整的 HTTPS 点播接口".equals(e.getMessage())?e.getMessage():"连接失败，请检查网络和接口地址";
                main.post(()->result.done(null,why));
            }
        });
    }
    static boolean addSite(Site sample){
        for(Site old:all.values())if(siteKey(old.api).equals(siteKey(sample.api)))return false;
        int id=pref.getInt("nextSource",2);
        while(all.containsKey(id)||packagedIds.contains(id))id++;
        all.put(id,new Site(id,sample.name,sample.api,sample.types));
        pref.edit().putInt("nextSource",id+1).putInt("first",id).apply();
        persistSites();return true;
    }
}
