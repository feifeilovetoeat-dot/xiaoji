package cn.xiaoji.cinema;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.media3.exoplayer.hls.playlist.*;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static cn.xiaoji.cinema.Library.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w390dp-h844dp")
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class V4Test {
    Movie film;
    @Before public void setup()throws Exception{
        pref=null;picks.clear();init(RuntimeEnvironment.getApplication());
        StringBuilder eps=new StringBuilder();
        for(int n=1;n<=36;n++)eps.append("第").append(n).append("集$https://example.invalid/").append(n).append(".mp4#");
        film=new Movie(new JSONObject().put("vod_name","远山").put("vod_id","17").put("source",Sources.first())
            .put("vod_year","2025").put("vod_content","简介").put("vod_play_url",eps.toString()));
    }
    @Test public void resumeAndHiddenHistory(){
        save("recent",film,true);History.store(film,film,3,65000,80000,false);
        assertEquals(60000,History.resume(film,3));assertTrue(History.caption(film).contains("第4集"));
        assertEquals(film.source,History.source(film));assertEquals(36,History.count(film));
        assertEquals(1,History.continuing().size());
        pref.edit().putBoolean("hidden:"+film.key(),true).apply();
        assertTrue(History.continuing().isEmpty());assertEquals(1,saved("recent").size());
        History.store(film,film,35,79999,80000,true);
        assertTrue(History.seen(film,35));assertTrue(History.continuing().isEmpty());
        History.store(film,film,35,1000,80000,false);
        assertEquals(1,History.continuing().size());assertEquals(0,History.resume(film,35));
    }
    static View text(View view,String label){
        if(view instanceof TextView t&&t.getText().toString().contains(label))return t;
        if(view instanceof ViewGroup g)for(int j=0;j<g.getChildCount();j++){
            View v=text(g.getChildAt(j),label);if(v!=null)return v;
        }
        return null;
    }
    @Test public void themesAndLocalSearch(){
        Bundle state=new Bundle();state.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Main.class).create(state).start().resume().visible()){
            Main w=c.get();assertEquals(2,w.theme);
            text(w.body,"外观与主题").performClick();assertEquals(5,w.tab);
            for(int k:new int[]{1,0,2}){
                ((View)text(w.body,Screen.skins[k]).getParent()).performClick();
                assertEquals(k,w.theme);assertEquals(k,pref.getInt("skin",-1));
                if(k==1)assertEquals(0xff000000,w.BG);
            }
            w.back();assertEquals(3,w.tab);
            pref.edit().putString("queries","[\"小集测试\"]").apply();
            w.go(4);assertNotNull(text(w.listing,"小集测试"));
            w.input.setText("西游");assertNotNull(text(w.listing,"西游记"));
            assertEquals("剧集",Finder.genre(film));
            pref.edit().putString("quality:"+film.matchKey(),"1080p").apply();
            assertEquals("1080p",w.finder.tag(film));
            w.back();assertEquals(3,w.tab);
        }
    }
    @Test public void legacyProgressAndHomeNavigation(){
        pref.edit().putInt("ep:"+film.key(),3).putLong("time:"+film.key()+3,30000)
            .putInt("progress:"+film.key(),50).apply();
        save("recent",film,true);save("fav",film,true);
        Bundle state=new Bundle();state.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Main.class).create(state).start().resume().visible()){
            Main w=c.get();
            for(int j=0;j<5;j++)w.cache.put(j,java.util.Collections.singletonList(film));
            w.go(0);
            assertNotNull(text(w.homeHistory,"继续观看"));
            assertEquals(25000,History.resume(film,episode(film)));
            assertTrue(favorite(film));assertTrue(History.caption(film).contains("00:30"));
            int index=w.feature;w.changeHero(1);assertNotEquals(index,w.feature);
            w.scroll.scrollTo(0,100);w.headerTone();
            w.go(3);assertNull(w.header);
        }
    }
    @Test public void episodeAndSourcePanels(){
        Intent i=new Intent(RuntimeEnvironment.getApplication(),Watch.class)
            .putExtra("movie",film.data.toString()).putExtra("episode",31);
        try(var c=Robolectric.buildActivity(Watch.class,i).setup()){
            Watch w=c.get();w.player.stop();assertTrue(w.ready);assertEquals(31,w.idx);
            Episodes ep=new Episodes(w);ep.open();assertTrue(ep.sheet.isShowing());assertEquals(30,ep.start);
            text(ep.sheet.head,"倒序").performClick();assertTrue(ep.reverse);
            ep.sheet.dismiss();w.choice.inspected=31;w.choice.open();
            assertTrue(w.choice.sheet.isShowing());assertNotNull(text(w.choice.sheet.content,"智能优选"));
            w.choice.lock(film.source);assertEquals(film.source,w.choice.lock());w.choice.sheet.dismiss();
            w.thumbnails.onScrubStart(null,123000);
            assertEquals("02:03",w.thumbnails.time.getText().toString());
            w.thumbnails.onScrubStop(null,123000,true);assertEquals(View.GONE,w.thumbnails.time.getVisibility());
            Batch b=new Batch(w,film,31);assertEquals(1,b.picked.cardinality());
            b.all.performClick();assertEquals(36,b.picked.cardinality());
            b.buttons.get(3).performClick();assertFalse(b.picked.get(3));b.sheet.dismiss();
        }
    }
    @Test public void variantsAndTracks()throws Exception{
        String hls="#EXTM3U\n#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID=\"a\",NAME=\"中文\",URI=\"a.m3u8\"\n"+
            "#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID=\"s\",NAME=\"English\",URI=\"s.m3u8\"\n"+
            "#EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080,AUDIO=\"a\",SUBTITLES=\"s\"\nhi.m3u8\n"+
            "#EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=1280x720\nlo.m3u8\n";
        HlsMultivariantPlaylist master=(HlsMultivariantPlaylist)new HlsPlaylistParser().parse(
            Uri.parse("https://example.invalid/index.m3u8"),new ByteArrayInputStream(hls.getBytes(StandardCharsets.UTF_8)));
        assertEquals(0,MediaFiles.pick(master,1080));assertEquals(1,MediaFiles.pick(master,-1));
        assertEquals(-1,MediaFiles.pick(master,2160));assertEquals(3,MediaFiles.tracks(master,0).size());
        assertEquals(1,MediaFiles.tracks(master,1).size());
        assertEquals(30000000,Batch.estimate(60000,4000000));
        assertNotEquals(Batch.build(film,0,0,"test").id,Batch.build(film,1,0,"test").id);
    }
    @Test public void receiverTimeAndXml()throws Exception{
        assertEquals(3723050,Dlna.millis("01:02:03.05"));assertEquals(-1,Dlna.millis("NOT_IMPLEMENTED"));
        assertEquals(-1,Dlna.millis("01:92:11"));
        try{Dlna.parse("<!DOCTYPE bad><root/>".getBytes(StandardCharsets.UTF_8));fail();}catch(java.io.IOException expected){}
    }
}
