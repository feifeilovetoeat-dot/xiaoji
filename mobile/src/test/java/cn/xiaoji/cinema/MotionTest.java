package cn.xiaoji.cinema;

import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static cn.xiaoji.cinema.Library.*;
import static cn.xiaoji.cinema.V4Test.text;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w390dp-h844dp")
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class MotionTest {
    @Before public void start(){pref=null;picks.clear();init(RuntimeEnvironment.getApplication());}
    void idle(int n){Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(n));}
    void send(View v,int action,float x,float y){
        long now=SystemClock.uptimeMillis();MotionEvent e=MotionEvent.obtain(now,now,action,x,y,0);
        v.dispatchTouchEvent(e);e.recycle();
    }
    @Test public void cancelRestoresPressWithoutClick(){
        try(var c=Robolectric.buildActivity(Manage.class).setup()){
            Manage m=c.get();int[] clicks={0};m.click(m.save,()->clicks[0]++);
            send(m.save,0,15,15);idle(80);send(m.save,3,15,15);idle(350);
            assertEquals(0,clicks[0]);assertEquals(1f,m.save.getScaleX(),.001f);
            pref.edit().putBoolean("reduceMotion",true).apply();
            send(m.save,0,15,15);idle(90);assertEquals(1f,m.save.getScaleY(),.001f);
            send(m.save,1,15,15);idle(80);assertEquals(1,clicks[0]);
        }
    }
    void assertActive(Main m){
        int visible=0;
        for(int i=0;i<m.deck.getChildCount();i++){
            View v=m.deck.getChildAt(i);
            if(v.getVisibility()==View.VISIBLE){visible++;assertSame(m.scroll,v);}
        }
        assertEquals(1,visible);assertTrue(m.deck.getChildCount()<=4);
        assertEquals(1f,m.scroll.getAlpha(),0f);assertEquals(0f,m.scroll.getTranslationX(),0f);
    }
    @Test public void tabSwitchPreservesScrollAndSelection(){
        Bundle state=new Bundle();state.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Main.class).create(state).start().resume().visible()){
            Main m=c.get();for(int j=0;j<5;j++)m.cache.put(j,new java.util.ArrayList<>(picks));
            m.go(0);idle(400);assertTrue(m.hero.pager.getChildCount()>0);
            View home=m.scroll,header=m.header,hero=m.hero,nav=m.nav.getChildAt(0);
            m.changeHero(1);idle(720);assertEquals(1,m.feature);
            m.scroll.scrollTo(0,m.dp(245));int y=m.scroll.getScrollY();assertTrue(y>0);
            m.go(3);idle(400);m.go(0);idle(400);
            assertEquals(1,m.feature);assertEquals(y,m.scroll.getScrollY());
            assertActive(m);assertSame(nav,m.nav.getChildAt(0));assertTrue(nav.isSelected());
            for(int index:new int[]{3,2,0,2,3,0}){
                m.nav.getChildAt(index).performClick();assertActive(m);
                assertEquals(index,m.tab);assertTrue(m.nav.getChildAt(index).isSelected());
            }
            idle(600);assertActive(m);
            assertSame(hero,m.hero);assertSame(header,m.header);assertSame(home,m.scroll);
            assertEquals(y,m.scroll.getScrollY());assertEquals(3,m.deck.getChildCount());
        }
    }
    public static class Delayed extends Main {
        final java.util.List<java.util.function.Consumer<java.util.List<Movie>>> pending=new java.util.ArrayList<>();
        int binds;
        @Override void fetchCategory(int source,int type,int page,java.util.function.Consumer<java.util.List<Movie>> cb){
            pending.add(cb);
        }
        @Override void picture(ImageView v,String pic){binds++;}
    }
    @Test public void tabContentMovesInBothDirectionsWithoutFadingOrReplaying(){
        Bundle state=new Bundle();state.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Delayed.class).create(state).start().resume().visible()){
            Delayed m=c.get();idle(300);
            assertTrue(Motion.enabled());
            m.nav.getChildAt(0).performClick();
            assertActive(m);
            assertEquals(150,m.tabSlide.getDuration());
            assertEquals(-m.dp(16),m.homeFeed.getTranslationX(),.1f);
            assertEquals(0f,m.hero.getTranslationX(),0f);
            m.tabSlide.setCurrentPlayTime(60);
            assertTrue(m.homeFeed.getTranslationX()<0&&m.homeFeed.getTranslationX()>-m.dp(16));
            assertEquals(1f,m.homeFeed.getAlpha(),0f);
            assertActive(m);
            m.nav.getChildAt(2).performClick();
            assertEquals(0f,m.homeFeed.getTranslationX(),0f);
            View favorites=m.body;
            assertTrue(favorites.getTranslationX()>0);assertEquals(1f,favorites.getAlpha(),0f);
            m.tabSlide.setCurrentPlayTime(40);m.nav.getChildAt(1).performClick();
            assertEquals(0f,favorites.getTranslationX(),0f);
            assertTrue(m.body.getTranslationX()<0);assertActive(m);
            idle(220);assertEquals(0f,m.body.getTranslationX(),0f);
            m.nav.getChildAt(1).performClick();assertEquals(0f,m.body.getTranslationX(),0f);
            pref.edit().putBoolean("reduceMotion",true).apply();
            m.go(2);assertSame(favorites,m.body);assertNull(m.tabSlide);assertActive(m);
            assertEquals(0f,m.body.getTranslationX(),0f);
            m.go(0);assertEquals(0f,m.homeFeed.getTranslationX(),0f);
        }
    }
    @Test public void hiddenResultsFinishOnlyOnceAndNeverPolluteSearch(){
        Bundle b=new Bundle();b.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Delayed.class).create(b).start().resume().visible()){
            Delayed m=c.get();m.go(0);idle(300);m.go(1);idle(250);
            View browse=m.scroll;assertEquals(6,m.pending.size());
            m.go(4);m.input.setText("西游");idle(280);
            int count=m.listing.getChildCount();
            for(var cb:m.pending)cb.accept(java.util.Collections.singletonList(picks.get(0)));
            assertEquals(count,m.listing.getChildCount());
            m.back();idle(350);assertSame(browse,m.scroll);
            assertNotNull(text(m.listing,picks.get(0).title));assertEquals(5,m.cache.size());
            m.go(0);idle(250);
            int before=m.binds;
            for(int index:new int[]{1,2,3,0,3,2,1,0}){m.go(index);assertActive(m);}
            assertEquals(before,m.binds);assertEquals(6,m.pending.size());assertEquals(4,m.deck.getChildCount());
        }
    }
    @Test public void themeChangesPreserveContentAcrossRapidSelections(){
        Bundle b=new Bundle();b.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Delayed.class).create(b).start().resume().visible()){
            Delayed m=c.get();m.go(0);idle(250);View home=m.hero;
            m.go(1);idle(250);m.go(3);m.go(5);idle(440);
            m.scroll.scrollTo(0,m.dp(24));int y=m.scroll.getScrollY();
            int binds=m.binds;View body=m.body,page=m.scroll,card=text(body,Screen.skins[2]);
            for(int i:new int[]{1,0,2,1}){
                ((View)text(m.body,Screen.skins[i]).getParent()).performClick();idle(35);
                assertSame(body,m.body);assertSame(page,m.scroll);assertSame(card,text(body,Screen.skins[2]));
                assertEquals(y,m.scroll.getScrollY());assertEquals(1f,m.body.getAlpha(),0f);
                assertTrue(((View)text(body,Screen.skins[i]).getParent()).isSelected());
            }
            idle(250);assertEquals(binds,m.binds);
            assertEquals(0xff000000,((android.graphics.drawable.ColorDrawable)m.root.getBackground()).getColor());
            m.back();idle(350);assertNotNull(text(m.body,"极致黑"));
            m.go(1);assertEquals(m.RED,m.categoryButton.getCurrentTextColor());
            m.go(0);assertSame(home,m.hero);assertEquals(binds,m.binds);
            m.go(3);m.go(5);idle(320);pref.edit().putBoolean("reduceMotion",true).apply();
            ((View)text(m.body,Screen.skins[2]).getParent()).performClick();
            assertEquals(m.BG,((android.graphics.drawable.ColorDrawable)m.root.getBackground()).getColor());
        }
    }
    @Test public void cachedTabsReflectChangedLibrary(){
        Bundle b=new Bundle();b.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Delayed.class).create(b).start().resume().visible()){
            Delayed m=c.get();m.go(2);m.go(0);m.go(3);Movie movie=picks.get(0);
            save("fav",movie,true);save("recent",movie,true);idle(30);
            m.go(2);assertNotNull(text(m.body,movie.title));
            m.go(0);assertNotNull(text(m.homeHistory,movie.title));
            m.go(3);assertNotNull(text(m.body,movie.title));
            save("fav",movie,false);save("recent",movie,false);idle(30);
            m.go(2);assertNull(text(m.body,movie.title));
            m.go(0);assertEquals(0,m.homeHistory.getChildCount());
            m.go(3);assertNull(text(m.body,movie.title));assertActive(m);
        }
    }
    @Test public void undoAndSearchReset(){
        Bundle state=new Bundle();state.putInt("tab",3);
        try(var c=Robolectric.buildActivity(Main.class).create(state).start().resume().visible()){
            Main m=c.get();Movie f=picks.get(0);
            m.saveToggle(f,new TextView(m));assertTrue(favorite(f));
            text(m.notice,"撤销").performClick();assertFalse(favorite(f));
            m.go(4);m.input.setText("西游");assertTrue(m.erase.isShown());
            m.erase.performClick();assertEquals("",m.input.getText().toString());assertFalse(m.erase.isShown());
            m.back();assertEquals(3,m.tab);
        }
    }
    @Test public void veryLongSeriesRetainsSelectionAcrossPages()throws Exception{
        try(var c=Robolectric.buildActivity(Watch.class,new PaneTest().movie()).setup()){
            Watch w=c.get();w.player.stop();
            Movie m=new Movie(new JSONObject().put("vod_name","测试剧集").put("source",Sources.first()));
            for(int i=0;i<1180;i++)m.episodes.add(new Episode("第"+(i+1)+"集","https://example.invalid/test.mp4"));
            Batch batch=new Batch(w,m,1176);
            assertEquals(1160,batch.offset);assertEquals(20,batch.buttons.size());
            assertTrue(batch.buttons.get(16).isSelected());
            batch.ranges.getChildAt(0).performClick();
            assertEquals(40,batch.buttons.size());batch.rangeToggle.performClick();assertEquals(41,batch.picked.cardinality());
            batch.buttons.get(1).performClick();assertEquals(40,batch.picked.cardinality());
            batch.ranges.getChildAt(29).performClick();assertTrue(batch.buttons.get(16).isSelected());
            batch.all.performClick();assertEquals(1180,batch.picked.cardinality());
            batch.all.performClick();assertEquals(0,batch.picked.cardinality());batch.sheet.dismiss();
        }
    }
    @Test public void reverseCoversAllEpisodesWithoutGaps(){
        try(var c=Robolectric.buildActivity(Watch.class,new PaneTest().movie()).setup()){
            Watch w=c.get();w.player.stop();
            for(int size:new int[]{1,29,30,31,36,60,96,1180}){
                w.current.episodes.clear();
                for(int n=0;n<size;n++)w.current.episodes.add(new Episode("第"+n+"集","https://example.invalid/test.mp4"));
                Episodes ep=new Episodes(w);
                for(boolean rev:new boolean[]{true,false}){
                    ep.reverse=rev;int seen=0;
                    for(int i=0;i<(size+29)/30;i++){
                        ep.start=ep.lower(i);assertEquals(i,ep.group());
                        assertEquals(rev?size-seen:seen,rev?ep.upper(i):ep.lower(i));
                        seen+=ep.upper(i)-ep.lower(i);
                    }
                    assertEquals(size,seen);
                }
            }
        }
    }
    @Test public void repeatedLaunchDoesNotOpenTwoDetails(){
        try(var c=Robolectric.buildActivity(Manage.class).setup()){
            Manage m=c.get();m.watch(picks.get(0),true);m.watch(picks.get(0),true);
            assertNotNull(Shadows.shadowOf(m).getNextStartedActivity());
            assertNull(Shadows.shadowOf(m).getNextStartedActivity());
        }
    }
    @Test @Config(qualifiers="w812dp-h375dp-land")
    public void landscapeHorizontalDismissal(){
        try(var c=Robolectric.buildActivity(Manage.class).setup()){
            Manage m=c.get();m.confirm("删除","测试","删除",true,()->fail("unexpected confirm"));
            Screen.Pane p=PaneTest.visible();assertTrue(p.side);
            for(int action:new int[]{0,2,1}){
                long now=SystemClock.uptimeMillis();
                MotionEvent e=MotionEvent.obtain(now,now,action,m.dp(action==0?24:135),m.dp(18),0);
                p.dispatchTouchEvent(e);e.recycle();
            }
            assertFalse(p.isShowing());
        }
    }
}
