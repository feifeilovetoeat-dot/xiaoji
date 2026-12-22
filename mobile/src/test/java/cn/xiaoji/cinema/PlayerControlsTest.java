package cn.xiaoji.cinema;

import android.content.Intent;
import android.os.Looper;
import android.view.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public class PlayerControlsTest {
    @org.junit.Before public void freshLibrary(){
        // Each Robolectric application has a different preference store.
        Library.pref=null;
        Library.picks.clear();
    }
    @Test public void topButtonsFollowTapTimeoutAndPip(){
        Intent launch=new Intent(RuntimeEnvironment.getApplication(),Watch.class)
            .putExtra("movie","{\"vod_id\":\"1\",\"vod_name\":\"test\",\"vod_play_url\":\"https://example.invalid/test.mp4\"}");
        try(var activity=Robolectric.buildActivity(Watch.class,launch).setup()){
            Watch w=activity.get();
            w.player.stop();
            var clock=Shadows.shadowOf(Looper.getMainLooper());
            View[] buttons={w.backButton,w.expand,w.castButton};
            assertFalse(w.video.getControllerAutoShow());
            for(View button:buttons)assertEquals(View.GONE,button.getVisibility());
            w.video.performClick();
            clock.idleFor(java.time.Duration.ofMillis(450));
            for(View button:buttons)assertEquals(View.VISIBLE,button.getVisibility());
            w.video.performClick();
            clock.idleFor(java.time.Duration.ofMillis(450));
            for(View button:buttons)assertEquals(View.GONE,button.getVisibility());
            w.video.performClick();
            clock.idleFor(java.time.Duration.ofMillis(4000));
            for(View button:buttons)assertEquals(View.GONE,button.getVisibility());
            w.video.performClick();
            clock.idleFor(java.time.Duration.ofMillis(450));
            w.fullscreen();
            clock.idleFor(java.time.Duration.ofMillis(450));
            assertEquals(View.GONE,w.fillButton.getVisibility());
            w.video.performClick();
            clock.idleFor(java.time.Duration.ofMillis(450));
            assertEquals(View.VISIBLE,w.fillButton.getVisibility());
            assertTrue(w.fillEnabled());
            w.fillButton.performClick();
            assertFalse(w.fillEnabled());
            w.onPictureInPictureModeChanged(true,w.getResources().getConfiguration());
            assertEquals(View.GONE,w.fillButton.getVisibility());
            for(View button:buttons)assertEquals(View.GONE,button.getVisibility());
        }
    }

}
