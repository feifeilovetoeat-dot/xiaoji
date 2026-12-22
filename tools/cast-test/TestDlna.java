package cn.xiaoji.cinema;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

class TestDlna {
    public static void main(String[] args)throws Exception{
        InetAddress ip=InetAddress.getByName(args[0]);
        HttpServer receiver=HttpServer.create(new InetSocketAddress(ip,0),0);
        List<String> actions=Collections.synchronizedList(new ArrayList<>());
        receiver.createContext("/device.xml",exchange->{
            byte[] xml=("<root xmlns='urn:schemas-upnp-org:device-1-0'><device><friendlyName>小集测试接收端</friendlyName>"+
                "<serviceList><service><serviceType>urn:schemas-upnp-org:service:AVTransport:1</serviceType>"+
                "<controlURL>/cast</controlURL></service></serviceList></device></root>").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200,0);
            exchange.getResponseBody().write(xml);exchange.close();
        });
        receiver.createContext("/cast",exchange->{
            String action=exchange.getRequestHeaders().getFirst("SOAPACTION");
            actions.add(action+" "+new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(200,-1);exchange.close();
        });
        receiver.start();
        try{
            URI url=URI.create("http://"+ip.getHostAddress()+":"+receiver.getAddress().getPort()+"/device.xml");
            Dlna d=Dlna.describe(ip,url);
            if(!d.name.equals("小集测试接收端"))throw new AssertionError();
            d.play("https://example.org/video.m3u8?a=1&b=2");d.seek(73000);d.send("Pause","");d.send("Stop","");
            if(actions.size()!=5||!actions.get(0).contains("#SetAVTransportURI")||!actions.get(0).contains("1&amp;b=2")||
               !actions.get(1).contains("#Play")||!actions.get(2).contains("00:01:13")||!actions.get(3).contains("#Pause")||
               !actions.get(4).contains("#Stop"))throw new AssertionError();
            try{Dlna.check(ip,URI.create("http://example.org/not-a-renderer"));throw new AssertionError();}
            catch(java.io.IOException expected){}
            System.out.println("PASS local DLNA receiver, PLAY, seek, pause, stop, off-device URL rejection");
        }finally{receiver.stop(0);}
    }
}
