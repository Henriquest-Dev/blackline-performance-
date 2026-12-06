package mz.blackline.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;

/** Renders the launcher screens to PNG (no device needed) and checks nothing crashes. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ShotsTest {

    private MainActivity start(String theme, boolean onboarded) {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class);
        c.get().getSharedPreferences("bl", 0).edit().putString("theme", theme).putBoolean("onb", onboarded)
                .putFloat("wx_t", 27.4f).putInt("wx_c", 2).putBoolean("wx_d", true).putLong("wx_at", Long.MAX_VALUE / 2).commit();
        c.setup();
        ShadowLooper.idleMainLooper();
        return c.get();
    }

    private void call(MainActivity a, String m) throws Exception {
        Method mm = MainActivity.class.getDeclaredMethod(m);
        mm.setAccessible(true);
        mm.invoke(a);
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void shot(MainActivity a, String name) throws Exception {
        View d = a.getWindow().getDecorView();
        ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS);
        Bitmap b = Bitmap.createBitmap(Math.max(1, d.getWidth()), Math.max(1, d.getHeight()), Bitmap.Config.ARGB_8888);
        d.draw(new Canvas(b));
        File dir = new File(System.getProperty("shots"));
        dir.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(dir, name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    private void all(String q) throws Exception {
        for (String th : new String[]{"noir", "rosso", "blanc"}) {
            MainActivity a = start(th, true);
            shot(a, q + "_" + th + "_home");
            call(a, "showCare");
            shot(a, q + "_" + th + "_care");
        }
        MainActivity a = start("noir", true);
        call(a, "showDrawer");
        shot(a, q + "_noir_drawer");
        a = start("blanc", true);
        Method s = MainActivity.class.getDeclaredMethod("showSettings", boolean.class);
        s.setAccessible(true);
        s.invoke(a, false);
        shot(a, q + "_blanc_settings");
        a = start("rosso", false);
        shot(a, q + "_rosso_onboarding");
    }

    @Test @Config(sdk = 34, qualifiers = "w1024dp-h552dp-land-mdpi")
    public void car1024x600() throws Exception { all("1024x600"); }

    private void net(MainActivity a, boolean on) throws Exception {
        java.lang.reflect.Field f = MainActivity.class.getDeclaredField("netOk");
        f.setAccessible(true);
        f.setBoolean(a, on);
        call(a, "applyMapMode");
    }

    @Test @Config(sdk = 34, qualifiers = "w1024dp-h552dp-land-mdpi")
    public void mapModes() throws Exception {
        for (String th : new String[]{"noir", "blanc"}) {
            MainActivity a = start(th, true);
            net(a, false);
            shot(a, "map_offline_" + th);
            net(a, true);
            shot(a, "map_online_" + th);
            java.lang.reflect.Field hf = MainActivity.class.getDeclaredField("lastMapHtml");
            hf.setAccessible(true);
            try (java.io.Writer w = new java.io.OutputStreamWriter(new FileOutputStream(new File(System.getProperty("shots"), "map_" + th + ".html")), "UTF-8")) {
                w.write(String.valueOf(hf.get(a)));
            }
        }
    }

    @Test @Config(sdk = 34, qualifiers = "w1280dp-h672dp-land-mdpi")
    public void car1280x720() throws Exception { start("noir", true); shot(start("rosso", true), "1280x720_rosso_home"); }

    @Test @Config(sdk = 34, qualifiers = "w1920dp-h672dp-land-mdpi")
    public void car1920x720() throws Exception { shot(start("noir", true), "1920x720_noir_home"); }

    @Test @Config(sdk = 34, qualifiers = "w800dp-h432dp-land-hdpi")
    public void car1200x720hdpi() throws Exception { shot(start("noir", true), "hdpi_noir_home"); }

    @Test @Config(sdk = 34, qualifiers = "w400dp-h820dp-port-xhdpi")
    public void phonePortrait() throws Exception { shot(start("noir", true), "phone_noir_home"); }
}
