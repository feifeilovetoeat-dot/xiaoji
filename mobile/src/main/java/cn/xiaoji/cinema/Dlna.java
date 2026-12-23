package cn.xiaoji.cinema;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

// SSDP and AVTransport. Only communicate with the private IPv4 address that answered discovery.
// Keep Android's application-wide HTTPS policy intact for all movie and image requests.
final class Dlna {
    static final String TARGET="urn:schemas-upnp-org:device:MediaRenderer:1";
    final String name,service;
    final URI endpoint;
    final InetAddress peer;
    Dlna mixer;
    Dlna(String n,String s,URI u,InetAddress p){name=n;service=s;endpoint=u;peer=p;}
    static String header(String s,String key){
        for(String l:s.split("\n")){
            int colon=l.indexOf(':');
            if(colon>0&&key.equalsIgnoreCase(l.substring(0,colon).trim()))return l.substring(colon+1).trim();
        }
        return "";
    }
    static void discover(InetAddress local,Consumer<Dlna> found)throws Exception{
        Set<String> seen=new HashSet<>();
        List<Map.Entry<InetAddress,String>> replies=new ArrayList<>();
        try(DatagramSocket socket=new DatagramSocket(new InetSocketAddress(local,0))){
            socket.setSoTimeout(400);
            for(String target:new String[]{TARGET,"urn:schemas-upnp-org:service:AVTransport:1"}){
                byte[] query=("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: "+target+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
                socket.send(new DatagramPacket(query,query.length,InetAddress.getByName("239.255.255.250"),1900));
            }
            long until=System.nanoTime()+3000000000L;
            while(!Thread.currentThread().isInterrupted()&&System.nanoTime()<until&&replies.size()<24){
                DatagramPacket data=new DatagramPacket(new byte[4096],4096);
                try{socket.receive(data);}catch(SocketTimeoutException e){continue;}
                String reply=new String(data.getData(),0,data.getLength(),StandardCharsets.ISO_8859_1);
                String location=header(reply,"location");
                if(!location.isEmpty()&&data.getAddress().isSiteLocalAddress()&&seen.add(location))
                    replies.add(new AbstractMap.SimpleEntry<>(data.getAddress(),location));
            }
        }
        for(Map.Entry<InetAddress,String> reply:replies){
            if(Thread.currentThread().isInterrupted())break;
            try{
                Dlna d=describe(reply.getKey(),URI.create(reply.getValue()));
                if(d!=null&&seen.add("control:"+d.endpoint))found.accept(d);
            }catch(Exception ignored){/* Other SSDP devices need not offer AVTransport. */}
        }
    }
    static String get(Element e,String field){
        Node n=e.getElementsByTagNameNS("*",field).item(0);
        return n==null?"":n.getTextContent().trim();
    }
    static Element parse(byte[] bytes)throws Exception{
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        // Reject DTDs before parsing. The resolver also rejects external entities.
        String xml=new String(bytes,StandardCharsets.UTF_8);
        if(xml.indexOf(0)>=0||xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY"))throw new IOException();
        javax.xml.parsers.DocumentBuilder parser=factory.newDocumentBuilder();
        parser.setEntityResolver((a,b)->{throw new org.xml.sax.SAXException("external entity");});
        return parser.parse(new org.xml.sax.InputSource(new StringReader(xml.replaceFirst("^\uFEFF","")))).getDocumentElement();
    }
    static Dlna describe(InetAddress ip,URI address)throws Exception{
        Element root=parse(exchange(ip,address,null,null));
        Dlna device=null,volume=null;
        String base=get(root,"URLBase"),name=get(root,"friendlyName");
        NodeList list=root.getElementsByTagNameNS("*","service");
        for(int i=0;i<list.getLength();i++){
            Element e=(Element)list.item(i);
            String type=get(e,"serviceType"),control=get(e,"controlURL");
            if(type.matches("urn:schemas-upnp-org:service:(AVTransport|RenderingControl):[0-9]+")&&!control.isEmpty()){
                URI endpoint=(base.isEmpty()?address:address.resolve(base)).resolve(control);
                check(ip,endpoint);
                Dlna part=new Dlna(name.isEmpty()?ip.getHostAddress():name,type,endpoint,ip);
                if(type.contains(":AVTransport:"))device=part;else volume=part;
            }
        }
        if(device!=null)device.mixer=volume;
        return device;
    }
    static void check(InetAddress ip,URI url)throws IOException{
        if(!ip.isSiteLocalAddress()||!(ip instanceof Inet4Address)||!"http".equalsIgnoreCase(url.getScheme())||
            !ip.getHostAddress().equals(url.getHost())||url.getUserInfo()!=null||url.getFragment()!=null||
            url.getPort()>65535||url.getPort()==0)throw new IOException("invalid renderer");
    }
    static String line(InputStream in)throws IOException{
        StringBuilder s=new StringBuilder();
        while(s.length()<8192){
            int c=in.read();if(c<0)throw new EOFException();
            if(c=='\n')return s.toString();
            if(c!='\r')s.append((char)c);
        }
        throw new IOException();
    }
    static byte[] exchange(InetAddress ip,URI url,String action,String body)throws IOException{
        check(ip,url);
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress(ip,url.getPort()<0?80:url.getPort()),1800);
            socket.setSoTimeout(3000);
            String path=url.getRawPath();if(path.isEmpty())path="/";
            if(url.getRawQuery()!=null)path+="?"+url.getRawQuery();
            String header=(body==null?"GET ":"POST ")+path+" HTTP/1.1\r\nHost: "+url.getRawAuthority()+"\r\nConnection: close\r\n";
            byte[] payload=body==null?new byte[0]:body.getBytes(StandardCharsets.UTF_8);
            if(body!=null)header+="Content-Type: text/xml; charset=\"utf-8\"\r\nSOAPACTION: \""+action+"\"\r\nContent-Length: "+payload.length+"\r\n";
            OutputStream out=socket.getOutputStream();out.write((header+"\r\n").getBytes(StandardCharsets.US_ASCII));out.write(payload);out.flush();
            InputStream in=new BufferedInputStream(socket.getInputStream());
            if(!line(in).matches("HTTP/1[.][01] 2[0-9][0-9].*"))throw new IOException("control failed");
            if(body!=null&&!action.contains("#Get"))return new byte[0];
            StringBuilder headers=new StringBuilder();
            for(String h;!(h=line(in)).isEmpty();){
                if(headers.length()>16384)throw new IOException();
                headers.append(h).append('\n');
            }
            boolean chunked=header(headers.toString(),"Transfer-Encoding").equalsIgnoreCase("chunked");
            String len=header(headers.toString(),"Content-Length");
            int max=256*1024;
            ByteArrayOutputStream resp=new ByteArrayOutputStream();
            do{
                int n=chunked?Integer.parseInt(line(in).split(";")[0].trim(),16):len.isEmpty()?max:Integer.parseInt(len);
                if(n<0||n>max-resp.size())throw new IOException();
                if(n==0)break;
                byte[] buf=new byte[4096];
                while(n>0){
                    int r=in.read(buf,0,Math.min(n,buf.length));
                    if(r<0){if(!chunked&&len.isEmpty())break;throw new EOFException();}
                    resp.write(buf,0,r);n-=r;
                }
                if(chunked)line(in);
            }while(chunked);
            return resp.toByteArray();
        }
    }
    byte[] send(String verb,String args)throws IOException{
        String xml="<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:"+verb+" xmlns:u=\""+service+"\"><InstanceID>0</InstanceID>"+args+"</u:"+verb+"></s:Body></s:Envelope>";
        return exchange(peer,endpoint,service+"#"+verb,xml);
    }
    static long millis(String stamp){
        if(!stamp.matches("[0-9]{1,5}:[0-5][0-9]:[0-5][0-9]([.][0-9]+)?"))return -1;
        String[] parts=stamp.split(":");
        return Long.parseLong(parts[0])*3600000+Long.parseLong(parts[1])*60000+Math.round(Double.parseDouble(parts[2])*1000);
    }
    long[] position()throws Exception{
        Element root=parse(send("GetPositionInfo",""));
        long p=millis(get(root,"RelTime"));
        if(p<0)throw new IOException();
        return new long[]{p,millis(get(root,"TrackDuration"))};
    }
    int volume()throws Exception{
        if(mixer==null)throw new IOException();
        int value=Integer.parseInt(get(parse(mixer.send("GetVolume","<Channel>Master</Channel>")),"CurrentVolume"));
        if(value<0||value>100)throw new IOException();
        return value;
    }
    void volume(int level)throws IOException{
        if(mixer==null||level<0||level>100)throw new IOException();
        mixer.send("SetVolume","<Channel>Master</Channel><DesiredVolume>"+level+"</DesiredVolume>");
    }
    void play(String uri)throws IOException{
        if(!uri.startsWith("https://"))throw new IOException();
        String escaped=uri.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
        send("SetAVTransportURI","<CurrentURI>"+escaped+"</CurrentURI><CurrentURIMetaData></CurrentURIMetaData>");
        send("Play","<Speed>1</Speed>");
    }
    void seek(long ms)throws IOException{
        long s=ms/1000;
        send("Seek","<Unit>REL_TIME</Unit><Target>"+String.format(Locale.ROOT,"%02d:%02d:%02d",s/3600,s/60%60,s%60)+"</Target>");
    }
}
