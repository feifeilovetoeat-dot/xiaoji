package cn.xiaoji.cinema;

import android.net.*;
import android.net.wifi.WifiManager;
import android.widget.*;
import android.view.Gravity;
import static cn.xiaoji.cinema.Screen.*;
import java.net.*;
import java.util.concurrent.*;
import static cn.xiaoji.cinema.Library.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class Cast {
    final Watch w;
    Dlna remote;
    Future<?> discovery;
    final ExecutorService commands=Executors.newSingleThreadExecutor();
    volatile long position;
    long duration;
    int generation;
    TextView shield;
    Screen.Pane panel;
    boolean busy;
    Cast(Watch w){this.w=w;}
    void open(){
        if(busy){w.toast("正在连接…");return;}
        if(remote!=null){controls();return;}
        if(!w.ready||w.offline){w.toast("请先加载在线播放地址");return;}
        ConnectivityManager cm=w.getSystemService(ConnectivityManager.class);
        InetAddress address=null;
        for(Network net:cm.getAllNetworks()){
            NetworkCapabilities c=cm.getNetworkCapabilities(net);
            LinkProperties p=cm.getLinkProperties(net);
            if(c==null||p==null||!c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
            for(LinkAddress a:p.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())address=a.getAddress();
        }
        if(address==null){w.toast("请连接与投屏设备相同的 Wi-Fi");return;}
        InetAddress local=address;
        Screen.Pane dialog=w.new Pane("选择投屏设备");
        LinearLayout line=w.row();
        ProgressBar busyIcon=new ProgressBar(w);
        busyIcon.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(w.RED));
        w.add(line,busyIcon,20,20);
        TextView status=w.text("正在搜索同一网络中的 DLNA 设备…",14,w.MUTE,false);
        w.pad(status,8,0);w.flex(line,status,H);w.add(dialog.content,line,W,H);w.gap(dialog.content,14);
        LinearLayout devices=w.col();w.add(dialog.content,devices,W,H);
        dialog.note("设备将直接接收播放地址，请只选择你信任的设备。");
        w.add(dialog.foot,w.button("重新搜索",w.DIM,W,()->{dialog.dismiss();main.post(this::open);}),W,47);
        dialog.open();
        if(!dialog.isShowing())return;
        Future<?> search=pool.submit(()->{
            WifiManager wifi=w.getApplicationContext().getSystemService(WifiManager.class);
            WifiManager.MulticastLock lock=wifi.createMulticastLock("XiaojiDLNA");
            try{
                lock.acquire();
                Dlna.discover(local,device->main.post(()->{
                    if(!dialog.isShowing())return;
                    boolean last=device.endpoint.toString().equals(pref.getString("lastReceiver",""));
                    LinearLayout item=w.row();w.pad(item,12,10);item.setBackground(w.rounded(last?w.tint(22):0,12));
                    w.add(item,w.icon(11,w.RED,21,"",null),28,44);w.gap(item,10);
                    LinearLayout words=w.col();w.flex(item,words,H);
                    w.add(words,w.single(device.name,16,W,true),W,26);
                    w.add(words,w.single((last?"上次连接  ·  ":"")+device.peer.getHostAddress(),13,w.MUTE,false),W,22);
                    w.add(item,w.icon(6,w.MUTE,18,"",null),22,32);
                    w.click(item,()->{
                        if(!w.ready||w.gone())return;
                        dialog.dismiss();connect(device,w.idx,w.player.getCurrentPosition());
                    });
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(W,H);lp.bottomMargin=w.dp(8);
                    devices.addView(item,last?0:devices.getChildCount(),lp);
                }));
            }catch(Exception ignored){}
            finally{
                if(lock.isHeld())lock.release();
                main.post(()->{
                    if(!dialog.isShowing())return;
                    line.removeView(busyIcon);w.pad(status,0,0);
                    int count=devices.getChildCount();
                    status.setText(count==0?"没有找到设备。请确认手机和电视连接同一 Wi-Fi，并开启电视的 DLNA 接收。":"找到 "+count+" 台可用设备");
                });
            }
        });
        discovery=search;
        dialog.setOnDismissListener(x->search.cancel(true));
    }
    void cancel(){
        if(discovery!=null)discovery.cancel(true);
        generation++;commands.shutdownNow();
        if(panel!=null)panel.dismiss();
    }
    void connect(Dlna target,int episode,long at){
        if(busy)return;
        busy=true;
        int serial=w.serial;
        String url=w.current.episodes.get(episode).url;
        w.toast("正在连接 "+target.name);
        commands.execute(()->{
            boolean ok=false,resumed=at<5000;
            try{
                if(w.serial!=serial)return;
                target.play(url);ok=true;
                if(!resumed){target.seek(at);resumed=true;}
            }catch(Exception ignored){}
            finally{
                boolean success=ok,seeked=resumed;
                main.post(()->{
                    busy=false;
                    if(w.gone()||w.serial!=serial)return;
                    if(!success){w.toast("设备未接受投屏，请检查播放格式或更换片源");return;}
                    if(panel!=null)panel.dismiss();
                    pref.edit().putString("lastReceiver",target.endpoint.toString()).apply();
                    if(!seeked)w.toast("设备不支持续播，已从头开始");
                    w.player.pause();w.persist();remote=target;position=seeked?at:0;
                    duration=episode==w.idx?w.player.getDuration():0;
                    w.choice.stop();
                    w.player.stop();w.video.hideController();
                    if(w.idx!=episode){
                        w.idx=episode;w.serial++;w.choice.inspected=-1;w.choice.quality="";
                        w.draw(w.current.source);
                    }
                    w.technical.setText("电视播放中  ·  "+target.name);
                    save("recent",w.original,true);remember();
                    if(shield==null){
                        shield=w.button("",0xe6101013,W,this::controls);
                        w.layer(w.frame,shield,W,W,Gravity.CENTER,0,0);
                    }
                    shield.setText("正在投屏至 "+target.name+"    ·    打开遥控器");
                    w.primary.setText("打开投屏遥控器");
                    controls();
                });
            }
        });
    }
    void remember(){History.store(w.original,w.current,w.idx,position,duration,false);}
    // Keep progress fresh when the controller sheet is folded, only in the foreground.
    boolean refreshing;
    void refresh(){
        if(remote==null||panel!=null||refreshing||busy||!w.showing||w.gone())return;
        int token=generation;Dlna device=remote;
        refreshing=true;
        commands.execute(()->{
            long[] sample=null;
            try{sample=device.position();}catch(Exception ignored){}
            long[] result=sample;
            main.post(()->{
                refreshing=false;
                if(token!=generation||w.gone()||result==null||busy)return;
                position=result[0];if(result[1]>0)duration=result[1];remember();
            });
        });
    }
    void switchTo(int n){
        if(remote==null||n<0||n>=w.current.episodes.size())return;
        if(n==w.idx){controls();return;}
        connect(remote,n,History.resume(w.original,n));
    }
    interface Command {void run() throws Exception;}
    void issue(Command action,Runnable done){
        if(busy)return;
        int token=generation;
        commands.execute(()->{
            try{
                action.run();
                main.post(()->{if(!w.gone()&&generation==token)done.run();});
            }catch(Exception e){main.post(()->{if(!w.gone()&&generation==token)w.toast("设备未响应或不支持此指令");});}
        });
    }
    void local(boolean play){
        if(panel!=null)panel.dismiss();
        remote=null;generation++;
        if(shield!=null){w.frame.removeView(shield);shield=null;}
        w.started=false;w.play(w.idx,position,play&&w.showing);
    }
    void controls(){
        if(remote==null||w.gone()||panel!=null&&panel.isShowing())return;
        Dlna device=remote;
        Screen.Pane p=w.new Pane("投屏  ·  "+device.name);panel=p;
        int token=++generation;
        w.add(p.head,w.button("重连",0,w.RED,()->connect(device,w.idx,position)),H,42);
        w.add(p.content,w.single(w.original.title+"  ·  "+w.current.episodes.get(w.idx).name,16,W,true),W,38);
        TextView time=w.text("正在读取电视进度…",13,w.MUTE,false);
        w.add(p.content,time,W,30);
        SeekBar seek=slider(p,10000);
        seek.setOnSeekBarChangeListener(new Change(){
            public void onProgressChanged(SeekBar b,int n,boolean user){
                if(user)time.setText(clock(duration*n/10000)+" / "+clock(duration));
            }
            public void onStopTrackingTouch(SeekBar b){
                long at=duration*b.getProgress()/10000;
                issue(()->device.seek(at),()->{position=at;remember();});
            }
        });
        LinearLayout line=w.row();w.add(p.content,line,W,46);
        TextView prev=w.button("上一集",0,W,()->switchTo(w.idx-1)),next=w.button("下一集",0,W,()->switchTo(w.idx+1));
        prev.setEnabled(w.idx>0);next.setEnabled(w.idx+1<w.current.episodes.size());
        for(TextView b:new TextView[]{prev,w.button("播放",w.DIM,W,()->issue(()->device.send("Play","<Speed>1</Speed>"),()->{})),
                w.button("暂停",w.DIM,W,()->issue(()->device.send("Pause",""),()->{})),next}){
            w.pad(b,0,0);w.flex(line,b,W);if(!b.isEnabled())b.setAlpha(.35f);
        }
        w.gap(p.content,10);
        TextView volume=w.text("设备未提供音量控制",13,w.MUTE,false);
        w.add(p.content,volume,W,28);
        SeekBar level=slider(p,100);
        level.setOnSeekBarChangeListener(new Change(){
            public void onProgressChanged(SeekBar b,int n,boolean user){volume.setText("电视音量    "+n+"%");}
            public void onStopTrackingTouch(SeekBar b){
                int value=b.getProgress();issue(()->device.volume(value),()->{});
            }
        });
        w.gap(p.content,10);
        w.add(p.content,w.button("结束投屏，在手机上继续",0xfff5f6f8,0xff101114,()->{
            issue(()->{
                long latest=position;
                try{latest=device.position()[0];}catch(Exception ignored){}
                device.send("Stop","");
                position=latest;
            },()->local(true));
        }),W,46);
        LinearLayout lower=w.row();w.add(p.content,lower,W,44);
        w.flex(lower,w.button("停止投屏",0,W,()->issue(()->device.send("Stop",""),()->local(false))),W);
        w.flex(lower,w.button("仅断开控制",0,w.MUTE,()->local(false)),W);
        Runnable poll=new Runnable(){
            public void run(){
                if(w.gone()||token!=generation||!p.isShowing())return;
                if(!w.showing||busy){main.postDelayed(this,2400);return;}
                commands.execute(()->{
                    long[] data=null;
                    try{data=device.position();}catch(Exception ignored){}
                    long[] result=data;
                    main.post(()->{
                        if(w.gone()||token!=generation||!p.isShowing())return;
                        if(!seek.isPressed()){
                            if(result!=null){
                                position=result[0];if(result[1]>0)duration=result[1];remember();
                                seek.setEnabled(duration>0);
                                if(duration>0)seek.setProgress((int)Math.min(10000,position*10000/duration));
                                time.setText(clock(position)+" / "+(duration>0?clock(duration):"未知时长"));
                            }else{
                                time.setText("暂时无法获取电视进度");seek.setEnabled(false);
                            }
                        }
                        main.postDelayed(this,2400);
                    });
                });
            }
        };
        p.setOnDismissListener(d->{main.removeCallbacks(poll);if(panel==p)panel=null;});p.open();
        poll.run();
        if(device.mixer!=null)commands.execute(()->{
            try{
                int value=device.volume();
                main.post(()->{if(p.isShowing()){level.setEnabled(true);level.setProgress(value);volume.setText("电视音量    "+value+"%");}});
            }catch(Exception ignored){}
        });
    }
    SeekBar slider(Screen.Pane p,int max){
        SeekBar bar=new SeekBar(w);bar.setMax(max);bar.setEnabled(false);
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(w.RED));
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(w.RED));
        w.add(p.content,bar,W,42);return bar;
    }
    abstract static class Change implements SeekBar.OnSeekBarChangeListener {
        public void onStartTrackingTouch(SeekBar b){}
    }
}
