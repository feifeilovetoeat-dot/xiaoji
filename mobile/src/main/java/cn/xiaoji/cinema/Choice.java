package cn.xiaoji.cinema;

import android.os.SystemClock;
import android.widget.*;
import android.view.*;
import java.util.*;
import java.util.function.Consumer;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.Screen.*;

final class Choice {
    final Watch w;
    final Map<Integer,MediaInfo> probes=new HashMap<>();
    final Map<Integer,String> status=new HashMap<>();
    final List<Runnable> cancellations=new ArrayList<>();
    final Set<Integer> failures=new HashSet<>();
    LinearLayout panel;
    int cycle,inspected=-1;
    boolean picking;
    Choice(Watch w){this.w=w;}
    int lock(){return pref.getInt("lock:"+w.original.key(),-1);}
    void lock(int src){
        picking=false;
        Motion.tick(w.frame);pref.edit().putInt("lock:"+w.original.key(),src).apply();
        w.toast(src<0?"已解除锁定":"已锁定本片，下次仍用这个片源");
        display();
    }
    void stop(){
        cycle++;picking=false;
        for(Runnable r:cancellations)r.run();
        cancellations.clear();
    }
    static boolean same(Movie m,Movie other){
        return m.title.equals(other.title)&&(m.year.isEmpty()||other.year.isEmpty()||m.matchKey().equals(other.matchKey()));
    }
    void find(int id,Consumer<Movie> done){
        Movie hit=w.copies.get(id);
        if(hit!=null&&!hit.episodes.isEmpty()){done.accept(hit);return;}
        request(id,hit==null?search(w.original.title):"ids="+android.net.Uri.encode(hit.id),rows->{
            if(w.gone())return;
            Movie best=null;
            if(rows!=null)for(Movie m:rows){
                if(!same(w.original,m)||m.episodes.isEmpty()||hit!=null&&!m.id.equals(hit.id))continue;
                best=m;if(m.year.equals(w.original.year))break;
            }
            if(best!=null)w.copies.put(id,best);
            done.accept(best);
        });
    }
    void scan(boolean auto){
        stop();int token=cycle;inspected=w.idx;picking=auto;
        status.clear();probes.clear();
        List<Integer> sites=Sources.order();
        for(int id:sites)status.put(id,"正在查询…");
        display();
        int[] pending={sites.size()};
        for(int id:sites){
            long begin=SystemClock.elapsedRealtime();
            find(id,m->{
                if(token!=cycle||w.gone())return;
                if(m==null||inspected>=m.episodes.size()){
                    status.put(id,m==null?"未匹配或连接失败":"无对应集数");
                    finishOne(pending);return;
                }
                status.put(id,"检测清晰度与音轨…");display();
                cancellations.add(MediaInfo.inspect(w.getApplicationContext(),m.episodes.get(inspected),info->{
                    if(token!=cycle||w.gone())return;
                    info.elapsed=SystemClock.elapsedRealtime()-begin;
                    probes.put(id,info);
                    status.put(id,info.ready?"最高 "+MediaInfo.quality(info.width,info.height,info.hdr)+"  ·  "+info.elapsed+" ms\n"+info.details():"检测超时或未知，可手动尝试");
                    finishOne(pending);
                }));
            });
        }
    }
    void finishOne(int[] pending){
        if(--pending[0]>0||!picking){display();return;}
        picking=false;display();
        int best=best();
        if(best<0){w.toast("没有检测到可用片源，请手动选择");return;}
        if(lock()>=0||w.cast.remote!=null)return;
        if(sheet!=null)sheet.dismiss();
        if(best!=w.selectedSource||w.failed||!w.ready){failures.clear();w.load(best,w.player.getPlayWhenReady()||w.failed,false);}
        else w.toast("当前片源已是推荐选择");
    }
    void record(int id,int delta){
        String key="unstable:"+id;
        pref.edit().putInt(key,Math.max(0,Math.min(6,pref.getInt(key,0)+delta))).apply();
    }
    void select(int id){
        if(w.cast.remote!=null){w.toast("请先结束投屏再切换片源");return;}
        picking=false;
        if(lock()>=0&&lock()!=id){
            w.confirm("切换锁定片源","《"+w.original.title+"》已锁定其他片源。今后改用「"+Sources.all.get(id).name+"」播放吗？",
                "切换并锁定",false,()->{lock(id);select(id);});
            return;
        }
        failures.clear();w.load(id,true,false);
    }
    int best(){
        int best=-1;double score=-Double.MAX_VALUE;
        for(int id:Sources.order()){
            MediaInfo i=probes.get(id);if(i==null||!i.ready)continue;
            double points=Math.min(3840,i.width)/8.0-Math.min(i.elapsed,10000)/30.0-
                pref.getInt("unstable:"+id,0)*55+(id==Sources.first()?10:0);
            if(points>score){best=id;score=points;}
        }
        return best;
    }
    Screen.Pane sheet;
    void open(){
        if(w.offline)return;
        if(w.cast.remote!=null){w.toast("请先结束投屏再切换片源");return;}
        sheet=w.new Pane("选择片源");
        Screen.Pane own=sheet;
        w.add(own.head,w.button("重新检测",0,w.MUTE,()->scan(false)),H,42);
        own.setOnDismissListener(d->{if(sheet==own){sheet=null;picking=false;}});
        display();own.open();
        if(inspected!=w.idx)scan(false);
    }
    String quality="";
    final Runnable redraw=this::display;
    LinearLayout drawnPanel;
    String drawnLabel;
    void display(){
        if(w.gone())return;
        main.removeCallbacks(redraw);
        if(sheet!=null&&sheet.touching||sheet==null&&w.interacting){
            main.postDelayed(redraw,90);return;
        }
        String fingerprint=w.selectedSource+"|"+quality;
        if(panel!=null&&(panel!=drawnPanel||!fingerprint.equals(drawnLabel))){
            drawnPanel=panel;drawnLabel=fingerprint;
            panel.removeAllViews();
            LinearLayout row=w.row();w.pad(row,1,0);
            w.add(row,w.icon(16,W,20,"",null),23,34);w.gap(row,6);w.add(row,w.text("片源",14,W,true),H,46);
            TextView label=w.single(Sources.all.containsKey(w.selectedSource)?Sources.all.get(w.selectedSource).name:"选择片源",14,w.MUTE,true);
            label.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);w.flex(row,label,50);
            if(!quality.isEmpty()){w.gap(row,8);w.add(row,w.chip(quality,w.RED),H,H);}
            w.add(row,w.icon(6,w.MUTE,15,"",null),23,44);w.add(panel,row,W,H);w.click(row,this::open);
        }
        if(sheet==null)return;
        LinearLayout list=sheet.content;list.removeAllViews();
        int best=best();long fast=Long.MAX_VALUE;int high=0;
        for(MediaInfo info:probes.values())if(info.ready){fast=Math.min(fast,info.elapsed);high=Math.max(high,info.height);}
        w.add(list,w.single(w.original.title+"  ·  第 "+(w.idx+1)+" 集",13,w.MUTE,false),W,27);
        LinearLayout smart=w.row();w.flex(smart,w.text(lock()>=0?"本剧已锁定":"按画质、速度和稳定性推荐",13,w.MUTE,false),40);
        w.add(smart,w.button(lock()>=0?"解除锁定":picking?"优选中…":"智能优选",0,w.RED,()->{
            if(lock()>=0)lock(-1);else if(!picking)scan(true);
        }),H,44);w.add(list,smart,W,H);
        for(int id:Sources.order()){
            boolean active=w.selectedSource==id;
            LinearLayout box=w.col();w.pad(box,10,6);
            box.setBackground(w.rounded(active?w.tint(21):0,12));
            LinearLayout row=w.row();
            if(active){w.add(row,w.icon(19,w.RED,16,"当前",null),18,22);w.gap(row,5);}
            w.flex(row,w.single(Sources.all.get(id).name,16,active?w.RED:W,true),30);
            MediaInfo stat=inspected==w.idx?probes.get(id):null;
            boolean valid=stat!=null&&stat.ready;
            if(valid){
                String badge=id==best?"综合推荐":stat.elapsed==fast?"加载最快":stat.height>0&&stat.height==high?"高清晰度":"";
                if(!badge.isEmpty()){w.add(row,w.chip(badge,id==best?w.RED:0xff71dfb3),H,H);w.gap(row,7);}
                w.add(row,w.single(stat.elapsed+" ms",12,w.MUTE,false),H,26);
            }
            w.add(box,row,W,H);
            LinearLayout meta=w.row();
            String line=valid?MediaInfo.shortQuality(stat.width,stat.height,stat.hdr)+"   "+stat.details():status.get(id);
            if(line==null)line=active?"当前片源":"点击切换";
            w.flex(meta,w.text(line,12,0xffd6d1d0,false),H);
            TextView pin=w.button(id==lock()?"已锁定":"锁定",0,id==lock()?w.RED:w.MUTE,()->{
                if(id==lock())lock(-1);else{
                    lock(id);
                    if(!active||!w.ready){sheet.dismiss();select(id);}
                }
            });w.pad(pin,5,0);w.add(meta,pin,H,40);w.add(box,meta,W,H);
            w.click(box,()->{Motion.tick(box);sheet.dismiss();if(!active||!w.ready)select(id);else MediaInfo.menu(w);});
            w.add(list,box,W,H);w.gap(list,3);
        }
        w.add(list,w.text("耗时包括匹配和准备时间。最高画质不代表当前播放画质。",12,w.MUTE,false),W,H);
    }
}
