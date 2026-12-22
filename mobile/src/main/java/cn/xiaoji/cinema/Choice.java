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
        pref.edit().putInt("lock:"+w.original.key(),src).apply();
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
        int best=-1;double score=-Double.MAX_VALUE;
        for(int id:Sources.order()){
            MediaInfo i=probes.get(id);if(i==null||!i.ready)continue;
            double points=Math.min(3840,i.width)/8.0-Math.min(i.elapsed,10000)/30.0-
                pref.getInt("unstable:"+id,0)*55+(id==Sources.first()?10:0);
            if(points>score){best=id;score=points;}
        }
        if(best<0){w.toast("没有检测到可用片源，请手动选择");return;}
        if(lock()>=0)return;
        if(best!=w.selectedSource||w.failed||!w.ready){failures.clear();w.load(best,w.player.getPlayWhenReady()||w.failed,false);}
        else w.toast("当前片源已是推荐选择");
    }
    void record(int id,int delta){
        String key="unstable:"+id;
        pref.edit().putInt(key,Math.max(0,Math.min(6,pref.getInt(key,0)+delta))).apply();
    }
    void select(int id){
        picking=false;
        if(lock()>=0&&lock()!=id){
            new android.app.AlertDialog.Builder(w).setMessage("本片已锁定，改为锁定所选片源？")
                .setNegativeButton("取消",null).setPositiveButton("切换并锁定",(d,n)->{lock(id);select(id);}).show();
            return;
        }
        failures.clear();w.load(id,true,false);
    }
    void display(){
        if(panel==null||w.gone())return;
        panel.removeAllViews();LinearLayout header=w.row();
        w.flex(header,w.single("片源",17,W,true),40);
        w.add(header,w.button("检测",0,MUTE,()->scan(false)),H,42);
        w.add(header,w.button(lock()>=0?"解除锁定":picking?"优选中…":"智能优选",0,RED,()->{
            if(lock()>=0)lock(-1);else scan(true);
        }),H,42);w.add(panel,header,W,H);
        for(int id:Sources.order()){
            boolean active=w.selectedSource==id;
            LinearLayout box=w.col();w.pad(box,12,7);
            box.setBackground(w.rounded(active?0xff34171d:0xff19191d,11));
            LinearLayout row=w.row();
            w.flex(row,w.single((active?"●   ":"")+Sources.all.get(id).name,15,active?0xffff7885:W,true),35);
            w.add(row,w.button(id==lock()?"已锁定":"锁定",0,lock()==id?RED:MUTE,()->{
                if(id==lock())lock(-1);
                else {lock(id);if(!active||!w.ready)select(id);}
            }),H,38);
            w.add(box,row,W,H);
            String line=inspected==w.idx?status.get(id):null;
            if(line==null)line=active?(w.ready?"当前片源":w.failed?"无法播放 · 点击重试":"正在加载…"):
                (w.copies.containsKey(id)?"已匹配 · 点击切换":"点击查询并切换");
            TextView hint=w.text(line,12,0xffc4c4ca,false);hint.setLineSpacing(w.dp(3),1);
            w.add(box,hint,W,H);w.gap(box,4);
            w.click(box,()->{if(!active||!w.ready)select(id);else MediaInfo.menu(w);});
            w.add(panel,box,W,H);w.gap(panel,7);
        }
        w.add(panel,w.text("检测会联网读取各源的媒体信息，耗时仅供参考。",12,MUTE,false),W,H);
    }
}
