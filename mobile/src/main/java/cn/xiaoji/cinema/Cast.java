package cn.xiaoji.cinema;

import android.app.AlertDialog;
import android.net.*;
import android.net.wifi.WifiManager;
import android.widget.ArrayAdapter;
import java.net.*;
import java.util.concurrent.*;
import static cn.xiaoji.cinema.Library.*;

final class Cast {
    final Watch w;
    Dlna remote;
    Future<?> discovery;
    Cast(Watch w){this.w=w;}
    void open(){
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
        ArrayAdapter<String> names=new ArrayAdapter<>(w,android.R.layout.simple_list_item_1);
        java.util.List<Dlna> devices=new java.util.ArrayList<>();
        AlertDialog dialog=new AlertDialog.Builder(w).setTitle("正在查找 DLNA 设备…")
            .setAdapter(names,(d,n)->{
                Dlna target=devices.get(n);
                if(!w.ready||w.gone())return;
                String url=w.current.episodes.get(w.idx).url;
                long position=w.player.getCurrentPosition();
                int token=w.serial;
                w.toast("正在连接 "+target.name);
                pool.execute(()->{
                    try{
                        if(w.serial!=token)return;
                        target.play(url);
                        if(position>5000)try{target.seek(position);}catch(Exception ignored){}
                        main.post(()->{
                            if(w.gone()||w.serial!=token)return;
                            remote=target;w.player.pause();w.toast("已发送至 "+target.name+"，点投屏键控制");
                        });
                    }catch(Exception e){main.post(()->{if(!w.gone())w.toast("设备未接受投屏，检查播放格式或更换片源");});}
                });
            }).setPositiveButton("重新搜索",(d,n)->main.post(this::open)).setNegativeButton("关闭",null).create();
        dialog.setOnDismissListener(x->cancel());
        dialog.show();
        discovery=pool.submit(()->{
            WifiManager wifi=w.getApplicationContext().getSystemService(WifiManager.class);
            WifiManager.MulticastLock lock=wifi.createMulticastLock("XiaojiDLNA");
            try{
                lock.acquire();
                Dlna.discover(local,device->main.post(()->{
                    if(!dialog.isShowing())return;
                    devices.add(device);names.add(device.name+"  ·  "+device.peer.getHostAddress());
                    dialog.setTitle("投屏到  ·  选择可信设备");
                }));
            }catch(Exception ignored){}
            finally{
                if(lock.isHeld())lock.release();
                main.post(()->{if(dialog.isShowing()&&devices.isEmpty())dialog.setTitle("未找到设备，请确认同一 Wi-Fi 并开启 DLNA 接收");});
            }
        });
    }
    void cancel(){if(discovery!=null)discovery.cancel(true);}
    void controls(){
        Dlna device=remote;
        new AlertDialog.Builder(w).setTitle("投屏  ·  "+device.name)
            .setItems(new String[]{"继续播放","暂停","停止投屏","断开控制"},(d,i)->{
                if(i==3){remote=null;return;}
                pool.execute(()->{
                    try{
                        device.send(new String[]{"Play","Pause","Stop"}[i],i==0?"<Speed>1</Speed>":"");
                        main.post(()->{if(i==2)remote=null;if(!w.gone())w.toast("指令已发送");});
                    }catch(Exception e){main.post(()->{if(!w.gone())w.toast("控制失败，请检查设备连接");});}
                });
            }).show();
    }
}
