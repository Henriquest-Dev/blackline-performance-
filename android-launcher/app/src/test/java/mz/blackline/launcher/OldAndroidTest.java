package mz.blackline.launcher;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Method;

/** Starts the launcher and opens every panel on old and new Android versions: must not crash. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {23, 25, 28, 30, 34}, qualifiers = "w1024dp-h552dp-land-mdpi")
public class OldAndroidTest {
    @Test public void opensEverything() throws Exception {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
        c.get().getSharedPreferences("bl", 0).edit().putBoolean("onb", false).commit();
        c.setup();
        MainActivity a = c.get();
        for (String m : new String[]{"showCare", "showDrawer"}) {
            Method mm = MainActivity.class.getDeclaredMethod(m);
            mm.setAccessible(true);
            mm.invoke(a);
            ShadowLooper.idleMainLooper();
        }
        Method s = MainActivity.class.getDeclaredMethod("showSettings", boolean.class);
        s.setAccessible(true);
        s.invoke(a, true);
        a.onBackPressed();
        a.recreate();
        c.pause().resume();
        ShadowLooper.idleMainLooper();
    }
}
