package cn.xiaoji.cinema;
import android.content.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import static cn.xiaoji.cinema.Library.*;
class TestSources implements InvocationHandler {
 final Map<String,Object> store=new HashMap<>();
 public Object invoke(Object self,Method m,Object[] args) {
  String k=m.getName();
  if(k.startsWith("get"))return store.getOrDefault(args[0],args[1]);
  if(k.equals("edit"))return Proxy.newProxyInstance(getClass().getClassLoader(),new Class[]{SharedPreferences.Editor.class},this);
  if(k.startsWith("put")){store.put((String)args[0],args[1]);return self;}
  if(k.equals("apply"))return null;
  throw new IllegalStateException(k);
 }
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);System.out.println("PASS "+what);}
 public static void main(String[] args)throws Exception{
 try{
 pref=(SharedPreferences)Proxy.newProxyInstance(TestSources.class.getClassLoader(),new Class[]{SharedPreferences.class},new TestSources());
 org.json.JSONArray defaults=new org.json.JSONObject(java.nio.file.Files.readString(
     java.nio.file.Path.of("../../shared/android/assets/sources.json"))).getJSONArray("sites");
 Sources.init(new org.json.JSONArray().put(defaults.get(0)).put(defaults.get(1)));
 Sources.addSite(new Sources.Site(-1,"custom","https://example.com/api",new int[12]));
 Sources.addSite(new Sources.Site(-1,"old","https://www.mdzyapi.com/api.php/provide/vod",new int[12]));
 Sources.init(defaults);
 check(Sources.order().equals(Arrays.asList(3,0,1,1000001,2)) && Sources.builtIn(3)
     && !Sources.builtIn(2) && category(3,2,1).equals("t=13&pg=1"),"upgrade preserves custom IDs and preferred source");
 Sources.remove(3);Sources.remove(2);Sources.init(defaults);
 check(Sources.first()==3 && Sources.all.size()==4,"keep alias after unrelated source removal");
 ((TestSources)Proxy.getInvocationHandler(pref)).store.clear();
 Sources.init(defaults);
 check(Sources.order().equals(Arrays.asList(0,1,1000000,1000001)),"four defaults in order");
 check(category(1000001,2,1).equals("t=12&pg=1") && category(1000001,5,1)==null,"category mapping");
 for(int id:new int[]{1000000,1000001}){
  check(!Sources.addSite(Sources.all.get(id)),"reject duplicate "+id);
  CompletableFuture<List<Movie>> hits=new CompletableFuture<>();
  request(id,search("山海情"),hits::complete);
  List<Movie> rows=hits.get(30,TimeUnit.SECONDS);
  check(rows!=null && rows.stream().anyMatch(m->m.source==id && m.matchKey().equals("山海情|2021")
      && !m.episodes.isEmpty()),"search and parse episodes "+id);
 }
 String url=args[0];check(Sources.clean(url+"?ac=detail&wd=test").equals(url),"remove query controls");
 try{Sources.clean("file:///sdcard/Download");throw new AssertionError();}catch(java.io.IOException e){System.out.println("PASS refuse invalid URL");}
 CompletableFuture<Sources.Site> test=new CompletableFuture<>();
 Sources.test("Demo",url,(site,msg)->{System.out.println(msg);test.complete(site);});
 Sources.Site site=test.get(44,TimeUnit.SECONDS);
 check(site!=null&&Sources.addSite(site)&&Sources.first()==2,"test, add and prioritize");
 check(!Sources.addSite(site),"reject duplicate");
 Sources.init(defaults);
 check(Sources.all.size()==5&&Sources.first()==2&&Sources.all.get(2).name.equals("Demo"),"reload from preferences");
 System.out.println("query "+category(2,2,1));
 CompletableFuture<List<Movie>> search=new CompletableFuture<>();
 request(2,search("流浪地球2"),search::complete);
 List<Movie> result=search.get(30,TimeUnit.SECONDS);
 check(result!=null&&!result.isEmpty(),"query custom source");
 Movie m=result.get(0);
 check(m.source==2&&!m.episodes.isEmpty(),"read direct episode links");
 save("fav",m,true);save("recent",m,true);
 pref.edit().putLong("time:"+m.key()+0,34800).apply();
 Sources.remove(2);Sources.init(defaults);
 check(Sources.all.size()==4&&Sources.first()==0,"remove and revert");
 check(favorite(m)&&saved("recent").size()==1&&pos(m,0)==34800,"keep bookmarks, history and resume position");
 }finally{pool.shutdownNow();}
 }
}
