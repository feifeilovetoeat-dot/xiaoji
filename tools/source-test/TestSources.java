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
 names[0]="360";names[1]="muji";
 endpoints[0]="https://360zy.com/api.php/provide/vod";
 endpoints[1]="https://mujiziyuan00.com/api.php/provide/vod";
 Sources.init();
 String url=args[0];check(Sources.clean(url+"?ac=detail&wd=test").equals(url),"remove query controls");
 try{Sources.clean("file:///sdcard/Download");throw new AssertionError();}catch(java.io.IOException e){System.out.println("PASS refuse invalid URL");}
 CompletableFuture<Sources.Site> test=new CompletableFuture<>();
 Sources.test("Demo",url,(site,msg)->{System.out.println(msg);test.complete(site);});
 Sources.Site site=test.get(44,TimeUnit.SECONDS);
 check(site!=null&&Sources.addSite(site)&&Sources.first()==2,"test, add and prioritize");
 check(!Sources.addSite(site),"reject duplicate");
 Sources.all.clear();Sources.init();
 check(Sources.all.size()==3&&Sources.first()==2&&Sources.all.get(2).name.equals("Demo"),"reload from preferences");
 System.out.println("query "+category(2,2,1));
 CompletableFuture<List<Movie>> search=new CompletableFuture<>();
 request(2,search("流浪地球2"),search::complete);
 List<Movie> result=search.get(30,TimeUnit.SECONDS);
 check(result!=null&&!result.isEmpty(),"query custom source");
 Movie m=result.get(0);
 check(m.source==2&&!m.episodes.isEmpty(),"read direct episode links");
 save("fav",m,true);save("recent",m,true);
 pref.edit().putLong("time:"+m.key()+0,34800).apply();
 Sources.remove(2);Sources.all.clear();Sources.init();
 check(Sources.all.size()==2&&Sources.first()==0,"remove and revert");
 check(favorite(m)&&saved("recent").size()==1&&pos(m,0)==34800,"keep bookmarks, history and resume position");
 }finally{pool.shutdownNow();}
 }
}
