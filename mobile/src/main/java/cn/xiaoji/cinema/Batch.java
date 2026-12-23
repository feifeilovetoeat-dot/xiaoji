package cn.xiaoji.cinema;

import android.content.*;
import android.net.Uri;
import android.widget.*;
import androidx.media3.common.StreamKey;
import androidx.media3.exoplayer.offline.*;
import androidx.media3.exoplayer.hls.playlist.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static cn.xiaoji.cinema.Screen.*;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class Batch {
    final Watch w;
    final Movie movie;
    final int current;
    final BitSet picked=new BitSet();
    final List<TextView> buttons=new ArrayList<>();
    final Screen.Pane sheet;
    final TextView estimate,start,all,quality;
    final Map<Integer,Long> sizes=new LinkedHashMap<>();
    final long duration;
    static final int PAGE=40;
    int height,offset;
    final LinearLayout grid,ranges;
    final HorizontalScrollView tabs;
    final TextView rangeToggle;
    long available;
    boolean loading;
    Batch(Watch context,Movie m,int n){
        w=context;movie=m;current=n;duration=w.player.getDuration();picked.set(n);
        sheet=w.new Pane("批量缓存");
        all=w.button("全选",0,w.RED,()->{if(picked.cardinality()==m.episodes.size())picked.clear();else picked.set(0,m.episodes.size());update();});
        w.add(sheet.head,all,H,42);
        quality=w.button("读取清晰度…",w.DIM,W,this::choose);w.add(sheet.content,quality,W,43);w.gap(sheet.content,12);
        w.add(sheet.content,w.single(movie.title+"  ·  "+m.episodes.size()+" 集",14,w.MUTE,false),W,32);
        grid=w.col();ranges=w.row();tabs=w.strip(ranges);
        rangeToggle=w.button("",0,w.RED,this::toggleRange);
        if(m.episodes.size()>PAGE){
            for(int first=0;first<m.episodes.size();first+=PAGE){
                int k=first;
                TextView range=w.button((first+1)+"–"+Math.min(m.episodes.size(),first+PAGE),0,w.MUTE,()->{
                    if(offset==k)return;
                    Motion.tick(ranges);page(k);update();sheet.area.scrollTo(0,0);
                    Motion.reveal(grid,0,w.dp(7),175);
                });
                w.add(ranges,range,H,43);
            }
            w.add(sheet.content,tabs,W,44);w.add(sheet.content,rangeToggle,W,40);
        }
        w.add(sheet.content,grid,W,H);page(n/PAGE*PAGE);
        estimate=w.text("",13,w.MUTE,false);w.pad(estimate,0,8);w.add(sheet.foot,estimate,W,H);
        start=w.button("",0xfff5f6f8,0xff101114,this::start);w.add(sheet.foot,start,W,46);
        loading=true;update();sheet.open();
        sheet.area.post(()->{
            int row=(n-offset)/5;
            int center=grid.getTop()+row*w.dp(53)+w.dp(22);
            if(center>sheet.area.getHeight()-w.dp(22))sheet.area.scrollTo(0,center-sheet.area.getHeight()/2);
        });
        inspect();
    }
    void page(int begin){
        offset=begin;buttons.clear();grid.removeAllViews();
        for(int j=0;j<ranges.getChildCount();j++){
            TextView range=(TextView)ranges.getChildAt(j);
            boolean active=j*PAGE==begin;range.setSelected(active);
            range.setTextColor(active?w.RED:w.MUTE);range.setBackground(w.rounded(active?w.tint(32):0,10));
            if(active)tabs.post(()->{
                int x=range.getLeft()-(tabs.getWidth()-range.getWidth())/2;
                if(Motion.enabled()&&tabs.getScrollX()!=0)tabs.smoothScrollTo(x,0);else tabs.scrollTo(x,0);
            });
        }
        int end=Math.min(begin+PAGE,movie.episodes.size());
        for(int i=begin;i<end;i+=5){
            LinearLayout row=w.gridRow(grid);
            for(int j=0;j<5;j++){
                int k=i+j;if(j>0)w.gap(row,7);
                if(k>=end){w.flex(row,new Space(w),45);continue;}
                TextView b=w.button(""+(k+1),w.DIM,W,()->{
                    picked.flip(k);Motion.tick(grid);update();
                });
                b.setContentDescription(movie.episodes.get(k).name);w.pad(b,0,0);
                b.setAutoSizeTextTypeUniformWithConfiguration(10,15,1,2);
                buttons.add(b);w.flex(row,b,45);
            }
        }
    }
    void toggleRange(){
        int end=offset+buttons.size();
        picked.set(offset,end,picked.nextClearBit(offset)<end);Motion.tick(rangeToggle);update();
    }
    static String bytes(Context c,long size){return android.text.format.Formatter.formatShortFileSize(c,size);}
    static long estimate(long duration,int bitrate){
        return duration>0&&bitrate>0?(long)(duration/8000d*bitrate):-1;
    }
    void inspect(){
        Uri uri=Uri.parse(movie.episodes.get(current).url);
        var video=w.player.getVideoFormat();
        int bitrate=video==null?-1:video.bitrate;
        pool.execute(()->{
            long space=w.getFilesDir().getUsableSpace();
            Map<Integer,Long> found=new TreeMap<>(Comparator.reverseOrder());
            try{
                if(uri.toString().contains(".m3u8")){
                    if(MediaFiles.playlist(uri) instanceof HlsMultivariantPlaylist master){
                        for(var v:master.variants)if(v.format.height>0)
                            found.put(v.format.height,Math.max(found.getOrDefault(v.format.height,-1L),estimate(duration,v.format.bitrate)));
                    }
                }else{
                    var ds=MediaFiles.source();
                    try{found.put(0,ds.open(new androidx.media3.datasource.DataSpec(uri)));}finally{ds.close();}
                }
            }catch(Exception ignored){}
            if(found.isEmpty())found.put(0,estimate(duration,bitrate));
            main.post(()->{
                if(!sheet.isShowing()||w.gone())return;
                available=space;sizes.putAll(found);height=sizes.keySet().iterator().next();loading=false;update();
            });
        });
    }
    void choose(){
        if(loading)return;
        if(sizes.size()<2){w.toast("此片源没有更多可选清晰度");return;}
        Integer[] list=sizes.keySet().toArray(new Integer[0]);
        String[] choices=new String[list.length];
        for(int i=0;i<choices.length;i++)choices[i]=label(list[i]);
        w.options("缓存清晰度",choices,Arrays.asList(list).indexOf(height),1,i->{height=list[i];update();});
    }
    String label(int h){return h>0?h+"p":"原始片源（多档时保存全部）";}
    void update(){
        for(int i=0;i<buttons.size();i++){
            TextView b=buttons.get(i);boolean on=picked.get(offset+i);if(on==b.isSelected())continue;
            b.setSelected(on);b.setBackground(w.rounded(on?w.tint(33):0x0fffffff,9));b.setTextColor(on?w.RED:W);
        }
        if(!loading)quality.setText(label(height)+(sizes.size()>1?"    更改 ›":""));
        int num=picked.cardinality();all.setText(num==movie.episodes.size()?"取消全选":"全选");
        rangeToggle.setText(picked.nextClearBit(offset)>=offset+buttons.size()?"取消选择这组":"选择这组");
        long size=sizes.getOrDefault(height,-1L),free=available;
        String info=size<=0?"容量未知":"预计 "+bytes(w,size*num)+"（按当前集估算）";
        estimate.setText(info+"  ·  可用 "+bytes(w,free)+"\n仅非计费网络下载，请仅保存有权缓存的内容。");
        boolean enough=free>0&&size>0&&size*num>free;
        start.setEnabled(!loading&&num>0&&!enough);
        start.setAlpha(start.isEnabled()?1f:.5f);
        start.setText(enough?"剩余空间不足":"缓存所选 "+num+" 集");
    }
    static DownloadRequest build(Movie movie,int n,int height,String source)throws Exception{
        Episode ep=movie.episodes.get(n);Uri uri=Uri.parse(ep.url);
        String id=movie.source+"-"+movie.id+"-"+n+"-"+movie.key();
        String label=movie.title+" · "+ep.name+" · "+source+(height>0?" · "+height+"p":"");
        DownloadRequest.Builder b=new DownloadRequest.Builder(id,uri).setMimeType(ep.url.contains(".m3u8")?"application/x-mpegURL":"video/mp4")
            .setData(label.getBytes(StandardCharsets.UTF_8));
        if(height>0){
            if(!ep.url.contains(".m3u8")||!(MediaFiles.playlist(uri) instanceof HlsMultivariantPlaylist master))throw new IOException();
            int variant=MediaFiles.pick(master,height);
            if(variant<0)throw new IOException();
            b.setStreamKeys(MediaFiles.tracks(master,variant));
        }
        return b.build();
    }
    void start(){
        if(loading||picked.isEmpty())return;
        Context app=w.getApplicationContext();
        var site=Sources.all.get(movie.source);if(site==null)return;
        var manager=Offline.manager(app);BitSet selection=(BitSet)picked.clone();
        sheet.dismiss();w.notice("正在添加 "+selection.cardinality()+" 集","查看",()->w.launch(new Intent(w,Downloads.class)));
        pool.execute(()->{
            int failed=0,added=0;
            for(int n=selection.nextSetBit(0);n>=0;n=selection.nextSetBit(n+1)){
                try{
                    DownloadRequest r=build(movie,n,height,site.name);
                    Download old=manager.getDownloadIndex().getDownload(r.id);
                    if(old!=null&&old.state!=Download.STATE_FAILED)continue;
                    DownloadService.sendAddDownload(app,Offline.class,r,true);added++;
                }catch(Exception e){failed++;}
            }
            String msg="已加入 "+added+" 集"+(failed>0?"，"+failed+" 集不可用或无此画质":"，已跳过重复项");
            main.post(()->Toast.makeText(app,msg,Toast.LENGTH_LONG).show());
        });
    }
}
