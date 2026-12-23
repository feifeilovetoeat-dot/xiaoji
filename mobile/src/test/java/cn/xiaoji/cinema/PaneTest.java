package cn.xiaoji.cinema;

import android.content.Intent;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.V4Test.text;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w360dp-h760dp")
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class PaneTest {
    @Before public void reset(){pref=null;picks.clear();init(RuntimeEnvironment.getApplication());}
    static Screen.Pane visible(){
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(120));
        Screen.Pane p=(Screen.Pane)ShadowDialog.getLatestDialog();
        assertTrue(p.isShowing());assertTrue(p.area.getHeight()>0);return p;
    }
    Intent movie(){
        return new Intent(RuntimeEnvironment.getApplication(),Watch.class).putExtra("movie",
            "{\"vod_id\":\"1\",\"vod_name\":\"测试影片\",\"source\":"+Sources.first()+",\"vod_play_url\":\"https://example.invalid/test.mp4\"}");
    }
    @Test public void speedHasOneSelectedOptionAndPersists(){
        try(var c=Robolectric.buildActivity(Watch.class,movie()).setup()){
            Watch w=c.get();w.player.stop();w.more();
            Screen.Pane settings=visible();
            settings.content.getChildAt(0).performClick();
            Screen.Pane speed=visible();assertFalse(settings.isShowing());
            assertTrue(text(speed.content,"1.0×").isSelected());
            text(speed.content,"1.5×").performClick();
            assertEquals(1.5f,History.rate(w.original),0f);
            assertEquals(1.5f,w.player.getPlaybackParameters().speed,0f);
            assertFalse(speed.isShowing());
            MediaInfo.menu(w);Screen.Pane menu=visible();
            assertNotNull(text(menu.content,"音轨"));
            assertNotNull(text(menu.content,"全屏画面延伸"));menu.dismiss();
        }
    }
    @Test @Config(qualifiers="w320dp-h580dp")
    public void invalidSkipKeepsFormAndNeverPartiallyWrites(){
        try(var c=Robolectric.buildActivity(Watch.class,movie()).setup()){
            Watch w=c.get();w.player.stop();w.setSkip();
            Screen.Pane p=visible();assertFalse(p.side);
            EditText intro=p.content.findViewWithTag("intro"),end=p.content.findViewWithTag("end");
            SeekBar scale=p.content.findViewWithTag("intro-scale");
            assertTrue(scale.getWidth()>w.dp(200));
            long time=SystemClock.uptimeMillis();
            for(int action:new int[]{0,2,1}){
                MotionEvent e=MotionEvent.obtain(time,time+action,action,scale.getWidth()/2f-(action==0?0:w.dp(30)),w.dp(12),0);
                scale.dispatchTouchEvent(e);e.recycle();
            }
            assertEquals("5",intro.getText().toString());
            text(p.content,"00:00").performClick();
            end.setText("601");text(p.head,"保存").performClick();
            assertTrue(p.isShowing());assertEquals(0,w.skip("intro"));assertTrue(text(p.content,"请输入").isShown());
            end.setText("55");text(p.head,"保存").performClick();
            assertFalse(p.isShowing());assertEquals(5,w.skip("intro"));assertEquals(55,w.skip("end"));
        }
    }
    @Test public void directEntryAndResetOnlyCommitOnSave(){
        try(var c=Robolectric.buildActivity(Watch.class,movie()).setup()){
            Watch w=c.get();w.player.stop();w.setSkip();
            Screen.Pane p=visible();
            text(p.content,"00:00").performClick();
            EditText f=p.content.findViewWithTag("intro");
            assertTrue(f.isShown());f.setText("600");
            assertEquals(600,((SeekBar)p.content.findViewWithTag("intro-scale")).getProgress());
            text(p.head,"保存").performClick();assertEquals(600,w.skip("intro"));
            w.setSkip();p=visible();assertNotNull(text(p.content,"10:00"));
            text(p.head,"重置").performClick();p.cancel();assertEquals(600,w.skip("intro"));
            w.setSkip();p=visible();text(p.head,"重置").performClick();
            text(p.head,"保存").performClick();assertEquals(0,w.skip("intro"));
        }
    }
    @Test public void reloadingCoverRestoresOpacity(){
        Intent intent=movie().putExtra("movie","{\"vod_id\":\"8\",\"vod_name\":\"测试海报\",\"vod_pic\":\"file:///cover.png\",\"vod_play_url\":\"https://example.invalid/test.mp4\"}");
        try(var c=Robolectric.buildActivity(Watch.class,intent).setup()){
            Watch w=c.get();w.player.stop();w.poster.setAlpha(0f);w.poster();
            assertEquals(255,w.poster.getImageAlpha());assertEquals(1f,w.poster.getAlpha(),0f);
        }
    }
    @Test @Config(qualifiers="w812dp-h375dp-land")
    public void landscapeScrollsAndKeepsSelection(){
        try(var c=Robolectric.buildActivity(Manage.class).setup()){
            Manage m=c.get();
            String[] names=new String[36];for(int i=0;i<36;i++)names[i]="选项"+i;
            int[] called={-1};m.options("选择",names,29,1,i->called[0]=i);
            Screen.Pane p=visible();assertTrue(p.side);
            assertTrue(p.area.getHeight()<p.content.getHeight());
            assertTrue(p.area.getScrollY()>0);
            assertTrue(p.initial.isSelected());assertTrue(p.available<=m.dp(420));
            p.initial.performClick();assertEquals(29,called[0]);assertFalse(p.isShowing());
        }
    }
    @Test public void clearOnlyRunsAfterConfirmation(){
        Bundle b=new Bundle();b.putInt("tab",3);
        save("recent",picks.get(0),true);save("fav",picks.get(0),true);
        try(var c=Robolectric.buildActivity(Main.class).create(b).start().resume().visible()){
            Main m=c.get();text(m.body,"清空").performClick();
            Screen.Pane p=visible();text(p.foot,"取消").performClick();
            assertEquals(1,saved("recent").size());
            text(m.body,"清空").performClick();text(visible().foot,"确认清空").performClick();
            assertTrue(saved("recent").isEmpty());assertEquals(1,saved("fav").size());
        }
    }
    @Test public void pullingHeaderCancelsWithoutAccepting(){
        try(var c=Robolectric.buildActivity(Manage.class).setup()){
            Manage m=c.get();
            m.confirm("删除片源","测试","删除",true,()->fail("must not confirm"));
            Screen.Pane p=visible();
            long start=SystemClock.uptimeMillis();
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP}){
                MotionEvent e=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,m.dp(80),m.dp(action==MotionEvent.ACTION_DOWN?16:115),0);
                p.dispatchTouchEvent(e);e.recycle();
            }
            assertFalse(p.isShowing());
        }
    }
    @Test public void selectSiteOnlyFillsTheForm(){
        try(var c=Robolectric.buildActivity(Manage.class).setup()){
            Manage m=c.get();int count=Sources.all.size();
            m.parse("[{\"name\":\"测试源\",\"api\":\"https://example.invalid/media\"}]");
            Screen.Pane p=visible();p.content.getChildAt(1).performClick();
            assertEquals("测试源",m.name.getText().toString());assertEquals("https://example.invalid/media",m.url.getText().toString());
            assertEquals(count,Sources.all.size());
        }
    }
    @Test public void filterAndCancelAcrossThemes(){
        Bundle b=new Bundle();b.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Main.class).create(b).start().resume().visible()){
            Main m=c.get();m.go(4);
            for(int skin=0;skin<3;skin++){
                pref.edit().putInt("skin",skin).apply();m.palette();
                LinearLayout line=m.row();String[] result={""};
                m.finder.filter(line,"画质","1080p",new String[]{"画质","1080p","720p"},v->result[0]=v);
                line.getChildAt(0).performClick();Screen.Pane p=visible();
                TextView selected=(TextView)text(p.content,"1080p");
                assertTrue(selected.isSelected());assertEquals(m.ON,selected.getCurrentTextColor());
                p.cancel();assertEquals("",result[0]);line.getChildAt(0).performClick();
                text(visible().content,"720p").performClick();assertEquals("720p",result[0]);
            }
        }
    }
}
