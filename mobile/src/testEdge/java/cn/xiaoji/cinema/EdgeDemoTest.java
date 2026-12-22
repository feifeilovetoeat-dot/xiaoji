package cn.xiaoji.cinema;

import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.*;
import android.widget.TextView;
import androidx.media3.common.Player;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class EdgeDemoTest {
    @org.junit.Before public void freshLibrary(){
        // Each Robolectric application has a different preference store.
        Library.pref=null;
        Library.picks.clear();
    }
    @Test public void profileOpensLocalLoopAndSwitchPersists() throws Exception {
        Bundle saved=new Bundle();
        saved.putInt("tab",3);
        try(var home=Robolectric.buildActivity(Main.class).create(saved).start().resume().visible()){
            Main main=home.get();
            try(var file=main.getAssets().open("edge-preview.mp4")){assertTrue(file.available()>10000);}
            View button=demoButton(main.body);
            assertNotNull(button);
            button.performClick();
            Intent launch=Shadows.shadowOf(main).getNextStartedActivity();
            assertEquals(Watch.class.getName(),launch.getComponent().getClassName());
            try(var watch=Robolectric.buildActivity(Watch.class,launch).setup()){
                Watch w=watch.get();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertTrue(w.offline && w.full && w.fillEnabled());
                assertEquals(Player.REPEAT_MODE_ONE,w.player.getRepeatMode());
                assertEquals("asset:///edge-preview.mp4",w.player.getCurrentMediaItem().localConfiguration.uri.toString());
                assertEquals(View.GONE,w.backButton.getVisibility());
                assertEquals(View.GONE,w.expand.getVisibility());
                assertEquals(View.GONE,w.fillButton.getVisibility());
                w.video.performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350));
                assertEquals(View.VISIBLE,w.fillButton.getVisibility());
                w.fillButton.performClick();
                assertFalse(w.fillEnabled());
                w.back();
                assertFalse(w.full);
                assertEquals(View.GONE,w.fillButton.getVisibility());
                assertFalse(main.getSharedPreferences("library",0).getBoolean("sideFill",true));
            }
        }
    }
    private View demoButton(View v){
        if(v instanceof TextView t && t.getText().toString().contains("试播画面延伸"))return t;
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            View hit=demoButton(g.getChildAt(i));if(hit!=null)return hit;
        }
        return null;
    }
}
