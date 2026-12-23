package cn.xiaoji.cinema;

import android.net.Uri;
import androidx.media3.common.StreamKey;
import androidx.media3.common.util.UriUtil;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.hls.playlist.*;
import java.io.*;
import java.util.*;
import static androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class MediaFiles {
    static DataSource source(){
        return new DefaultHttpDataSource.Factory().setConnectTimeoutMs(4000).setReadTimeoutMs(4500).createDataSource();
    }
    static byte[] bytes(DataSource data,Uri uri,int cap)throws IOException{
        if(!"https".equals(uri.getScheme()))throw new IOException("需 HTTPS 地址");
        try{
            long len=data.open(new DataSpec(uri));
            if(len>cap)throw new IOException("文件过大");
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            byte[] block=new byte[16384];int n;
            while((n=data.read(block,0,block.length))!=-1){
                if(Thread.currentThread().isInterrupted()||buf.size()+n>cap)throw new IOException("已停止");
                buf.write(block,0,n);
            }
            return buf.toByteArray();
        }finally{data.close();}
    }
    static HlsPlaylist playlist(Uri uri)throws IOException{
        DataSource data=source();
        try{
            byte[] raw=bytes(data,uri,1024*1024);
            return new HlsPlaylistParser().parse(uri,new ByteArrayInputStream(raw));
        }catch(IllegalArgumentException e){throw new IOException(e);}
    }
    static int pick(HlsMultivariantPlaylist master,int height){
        int best=-1;
        for(int j=0;j<master.variants.size();j++){
            var f=master.variants.get(j).format;
            if(height>0&&f.height!=height)continue;
            if(best<0){best=j;continue;}
            var prev=master.variants.get(best).format;
            if(height<0?f.height<prev.height:f.height>prev.height||f.height==prev.height&&f.bitrate>prev.bitrate)best=j;
        }
        return best;
    }
    static List<StreamKey> tracks(HlsMultivariantPlaylist m,int index){
        List<StreamKey> keys=new ArrayList<>();
        keys.add(new StreamKey(0,GROUP_INDEX_VARIANT,index));
        Variant v=m.variants.get(index);
        for(int j=0;j<m.audios.size();j++)if(Objects.equals(m.audios.get(j).groupId,v.audioGroupId))
            keys.add(new StreamKey(0,GROUP_INDEX_AUDIO,j));
        for(int j=0;j<m.subtitles.size();j++)if(Objects.equals(m.subtitles.get(j).groupId,v.subtitleGroupId))
            keys.add(new StreamKey(0,GROUP_INDEX_SUBTITLE,j));
        return keys;
    }
    static Uri resolve(HlsMediaPlaylist list,HlsMediaPlaylist.Segment segment){
        return UriUtil.resolveToUri(list.baseUri,segment.url);
    }
}
