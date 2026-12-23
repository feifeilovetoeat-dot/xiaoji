package cn.xiaoji.cinema;

import android.content.SharedPreferences;
import java.util.*;
import static cn.xiaoji.cinema.Library.*;

final class History {
    static String key(Movie m,int i){return m.key()+"#"+i;}
    static boolean seen(Movie m,int i){return pref.getBoolean("seen:"+key(m,i),false);}
    static int count(Movie m){return pref.getInt("count:"+m.key(),0);}
    static int source(Movie m){return pref.getInt("lastSite:"+m.key(),-1);}
    static float rate(Movie m){return pref.getFloat("speed:"+m.key(),1f);}
    static long resume(Movie m,int i){return Math.max(0,pos(m,i)-5000);}
    static String caption(Movie m){
        int i=episode(m);long t=pos(m,i),d=pref.getLong("length:"+key(m,i),0);
        String label=pref.getString("part:"+m.key(),count(m)==1?"正片":"第 "+(i+1)+" 集");
        return label+" · "+Screen.clock(t)+(d>0?" / "+Screen.clock(d):"");
    }
    static void store(Movie m,Movie current,int idx,long time,long duration,boolean finished){
        if(m==null||current==null||idx<0||idx>=current.episodes.size())return;
        int count=current.episodes.size();
        long t=Math.max(0,time);
        boolean seen=finished||(duration>6000&&duration-t<3500);
        SharedPreferences.Editor e=pref.edit().putInt("ep:"+m.key(),idx).putInt("lastSite:"+m.key(),current.source)
            .putInt("count:"+m.key(),count).putString("part:"+m.key(),current.episodes.get(idx).name)
            .putBoolean("finished:"+m.key(),seen&&idx==count-1).putBoolean("hidden:"+m.key(),false)
            .putBoolean("seen:"+key(m,idx),seen).putLong("time:"+m.key()+idx,seen?0:t);
        if(duration>0)e.putLong("length:"+key(m,idx),duration).putInt("progress:"+m.key(),seen?100:(int)Math.min(100,t*100/duration));
        e.apply();
    }
    static List<Movie> continuing(){
        List<Movie> list=saved("recent");
        list.removeIf(m->pref.getBoolean("finished:"+m.key(),false)||pref.getBoolean("hidden:"+m.key(),false));
        return list;
    }
}
