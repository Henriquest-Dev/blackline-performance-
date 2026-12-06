package mz.blackline.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    // Blackline Performance
    static final String PHONE = "+258860424242";
    static final String PHONE_SHOW = "+258 86 042 4242";
    static final String WA = "258860424242";
    static final String IG = "blp_autocare";
    static final String TT = "blackline.perfomace";
    static final String PLACE = "Rotunda do Grande Maputo";
    static final String PLACE_QUERY = "Rotunda do Grande Maputo, Maputo, Moçambique";
    // Rotunda Grande Maputo (Google plus code 5JF2+9F2, Maputo)
    static final double BL_LAT = -25.826563, BL_LNG = 32.601188;

    static final Locale PT = new Locale("pt", "PT");
    static final String[] NOT_FOR_CAR = {"camera", "calculator", "gallery", "photos", "android.email", "android.gm",
            "calendar", "deskclock", "soundrecorder", "notes", "android.stk", "contacts", "apps.docs", "android.keep",
            "apps.tachyon", "android.videos", "apps.magazines", "subscriptions.red", "android.egg", "apps.wellbeing"};

    private SharedPreferences sp;
    private T t;
    private FrameLayout root;
    private final ArrayList<View> layers = new ArrayList<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    private String builtTheme;
    private String reopen;              // panel to reopen after a rebuild (theme change)
    private boolean onbHide = true;     // onboarding toggle

    // live views
    private TextView dockTime, clockBig, dateTx, wxTemp, wxLabel, careStatus;
    private ImageView wxIcon, wifiIc;
    private TextView npTitle, npArtist, npSrc, npHint;
    private ImageView npArt, npPlay;
    private FrameLayout npArtBox;
    private String npPkg;
    private boolean npPlaying;
    private Media21 media;
    private LinearLayout drawerBody;

    private final BroadcastReceiver tick = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!themeId().equals(builtTheme)) build(); else updateClock();
        }
    };
    private final BroadcastReceiver net = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            updateWifi(); webFailed = false; probeAt = 0; probe(); if (online()) loadWeather();
        }
    };
    private final BroadcastReceiver pkgs = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { if (drawerBody != null) fillDrawer(); }
    };

    // ------------------------------------------------------------------ lifecycle

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        sp = getSharedPreferences("bl", MODE_PRIVATE);
        build();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(tick, f);
        IntentFilter p = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        p.addAction(Intent.ACTION_PACKAGE_REMOVED);
        p.addAction(Intent.ACTION_PACKAGE_CHANGED);
        p.addDataScheme("package");
        registerReceiver(pkgs, p);
        registerReceiver(net, new IntentFilter(ConnectivityManager.CONNECTIVITY_ACTION));
    }

    @Override protected void onDestroy() {
        try { unregisterReceiver(tick); unregisterReceiver(pkgs); unregisterReceiver(net); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        if (!themeId().equals(builtTheme)) build();
        updateClock();
        updateWifi();
        loadWeather();
        startMedia();
        if (web != null) web.onResume();
        probe();
        startLocation();
    }

    @Override protected void onPause() {
        if (media != null) media.stop();
        stopLocation();
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        build();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        // Home pressed while already home: close everything.
        if (sp.getBoolean("onb", false)) while (!layers.isEmpty()) popNow();
    }

    @Override public void onBackPressed() {
        if (!layers.isEmpty() && sp.getBoolean("onb", false)) pop();
        // a launcher never closes itself on back
    }

    String themeId() {
        if (sp.getBoolean("auto", false)) {
            int hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            return (hr >= 6 && hr < 18) ? "blanc" : "noir";
        }
        return sp.getString("theme", "noir");
    }

    // ------------------------------------------------------------------ build

    private void build() {
        if (media != null) media.stop();
        if (web != null) {
            try { ((ViewGroup) web.getParent()).removeView(web); web.destroy(); } catch (Throwable ignored) { }
            web = null; webTap = null; webLoaded = false; mapLat = Double.NaN;
        }
        t = T.get(themeId());
        builtTheme = t.id;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        U.D = dm.density;
        float wdp = dm.widthPixels / dm.density, hdp = dm.heightPixels / dm.density;
        land = wdp >= hdp;
        U.S = land ? Math.min(wdp / 1024f, hdp / 600f) : Math.min(wdp / 400f, hdp / 760f);
        U.S = Math.max(0.6f, Math.min(1.8f, U.S));

        Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(t.bg));
        if (Build.VERSION.SDK_INT >= 21) {
            w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(t.bg);
            w.setNavigationBarColor(t.bg);
        }
        if (Build.VERSION.SDK_INT >= 23) {
            w.getDecorView().setSystemUiVisibility(t.light ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0);
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(t.bg);
        layers.clear();
        drawerBody = null;

        int g = U.px(14);
        if (land) {
            LinearLayout main = U.row(this);
            main.setGravity(Gravity.NO_GRAVITY);
            main.addView(dock(true), U.lp(U.px(90), ViewGroup.LayoutParams.MATCH_PARENT));
            View sep = new View(this);
            sep.setBackgroundColor(t.line);
            main.addView(sep, U.lp(Math.max(1, U.px(1)), ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout grid = U.row(this);
            grid.setGravity(Gravity.NO_GRAVITY);
            grid.setPadding(g, g, g, g);
            grid.addView(mapCard(), U.lpw(1.18f));
            grid.addView(U.space(this, 14));
            LinearLayout right = U.col(this);
            right.addView(nowPlaying(), U.lph(1f));
            right.addView(U.space(this, 14));
            LinearLayout pair = U.row(this);
            pair.setGravity(Gravity.NO_GRAVITY);
            pair.addView(clockCard(), U.lpw(1f));
            pair.addView(U.space(this, 14));
            pair.addView(careCard(), U.lpw(1f));
            right.addView(pair, U.lph(1f));
            grid.addView(right, U.lpw(1f));
            main.addView(grid, U.lpw(1f));
            root.addView(main, new FrameLayout.LayoutParams(-1, -1));
        } else {
            LinearLayout main = U.col(this);
            ScrollView sv = new ScrollView(this);
            sv.setFillViewport(true);
            LinearLayout c = U.col(this);
            c.setPadding(g, g, g, g);
            c.addView(mapCard(), U.lp(-1, U.px(270)));
            c.addView(U.space(this, 14));
            c.addView(nowPlaying(), U.lp(-1, U.px(200)));
            c.addView(U.space(this, 14));
            LinearLayout pair = U.row(this);
            pair.setGravity(Gravity.NO_GRAVITY);
            pair.addView(clockCard(), U.lpw(1f));
            pair.addView(U.space(this, 14));
            pair.addView(careCard(), U.lpw(1f));
            c.addView(pair, U.lp(-1, U.px(200)));
            sv.addView(c);
            main.addView(sv, U.lph(1f));
            View sep = new View(this);
            sep.setBackgroundColor(t.line);
            main.addView(sep, U.lp(-1, Math.max(1, U.px(1))));
            main.addView(dock(false), U.lp(-1, U.px(78)));
            root.addView(main, new FrameLayout.LayoutParams(-1, -1));
        }
        setContentView(root);

        updateClock();
        updateWifi();
        showCachedWeather();
        if (!sp.getBoolean("onb", false)) showOnboarding();
        else if ("settings".equals(reopen)) showSettings(false);
        reopen = null;
        startMedia();
    }

    // ------------------------------------------------------------------ dock

    private View dock(boolean vertical) {
        LinearLayout d = vertical ? U.col(this) : U.row(this);
        d.setGravity(Gravity.CENTER);
        int p = U.px(vertical ? 16 : 6);
        d.setPadding(vertical ? 0 : U.px(10), p, vertical ? 0 : U.px(10), p);

        if (vertical) {
            dockTime = U.text(this, "", 19, t.tx, U.MED);
            dockTime.setGravity(Gravity.CENTER);
            d.addView(dockTime, U.lp(-1, -2));
            d.addView(U.space(this, 10));
            LinearLayout st = U.row(this);
            st.setGravity(Gravity.CENTER);
            wifiIc = U.icon(this, R.drawable.ic_wifi, t.tx2, 18);
            U.press(wifiIc, v -> start(new Intent(Settings.ACTION_WIFI_SETTINGS)));
            st.addView(wifiIc);
            st.addView(U.space(this, 12));
            ImageView bt = U.icon(this, R.drawable.ic_bluetooth, t.tx2, 18);
            U.press(bt, v -> start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
            st.addView(bt);
            d.addView(st, U.lp(-1, -2));
            d.addView(U.flex(this), new LinearLayout.LayoutParams(1, 0, 1f));
        }

        d.addView(dockBtn(R.drawable.ic_house, true, v -> { while (!layers.isEmpty()) popNow(); }, vertical));
        d.addView(dockBtn(R.drawable.ic_navigation, false, v -> openNavApp(), vertical));
        d.addView(dockBtn(R.drawable.ic_music, false, v -> open(npPkg != null ? npPkg : Catalog.SPOTIFY), vertical));
        d.addView(dockBtn(R.drawable.ic_phone, false, v -> start(new Intent(Intent.ACTION_DIAL)), vertical));
        d.addView(dockBtn(R.drawable.ic_layout_grid, false, v -> showDrawer(), vertical));

        if (vertical) d.addView(U.flex(this), new LinearLayout.LayoutParams(1, 0, 1f));
        else d.addView(U.flex(this));

        ImageView tile = new ImageView(this);
        tile.setImageResource(R.drawable.bl_tile);
        tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
        U.press(tile, v -> showCare());
        tile.setOnLongClickListener(v -> { showSettings(true); return true; });
        d.addView(tile, U.lp(U.px(50), U.px(44)));
        return d;
    }

    private View dockBtn(int res, boolean active, View.OnClickListener l, boolean vertical) {
        FrameLayout f = new FrameLayout(this);
        if (active) f.setBackgroundDrawable(t.light ? U.round(0xFFFFFFFF, 18, 0x0D000000) : U.round(t.card2, 18));
        ImageView i = U.icon(this, res, active ? t.tx : t.tx2, 26);
        f.addView(i, new FrameLayout.LayoutParams(U.px(26), U.px(26), Gravity.CENTER));
        U.press(f, l);
        LinearLayout.LayoutParams lp = vertical ? U.lp(U.px(60), U.px(60)) : U.lp(U.px(54), U.px(54));
        if (vertical) lp.setMargins(0, U.px(5), 0, U.px(5));
        else lp.setMargins(U.px(2), 0, U.px(2), 0);
        f.setLayoutParams(lp);
        return f;
    }

    // ------------------------------------------------------------------ home cards

    private FrameLayout card() {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundDrawable(t.light ? U.round(t.card, 24, 0x0D000000) : U.round(t.card, 24));
        return f;
    }

    private boolean land = true;

    private View mapCard() {
        FrameLayout f = card();
        mapArt = new MapArt(this, t, U.px(24));
        f.addView(mapArt, new FrameLayout.LayoutParams(-1, -1));
        web = makeWebMap();
        if (web != null) {
            f.addView(web, new FrameLayout.LayoutParams(-1, -1));
            View tap = new View(this);
            tap.setOnClickListener(v -> openMapAt());
            f.addView(tap, new FrameLayout.LayoutParams(-1, -1));
            webTap = tap;
        }
        if (Build.VERSION.SDK_INT >= 21) f.setClipToOutline(true);

        LinearLayout top = U.row(this);
        top.setPadding(U.px(14), U.px(14), U.px(14), 0);
        LinearLayout pill = U.row(this);
        pill.setBackgroundDrawable(U.round(U.alpha(t.card, .96f), 24, t.line));
        pill.setPadding(U.px(16), 0, U.px(16), 0);
        pill.addView(U.icon(this, R.drawable.ic_search, t.tx2, 20));
        pill.addView(U.space(this, 10));
        pill.addView(U.text(this, "Para onde?", 16, t.tx2, U.REG));
        U.press(pill, v -> askDestination());
        top.addView(pill, new LinearLayout.LayoutParams(0, U.px(48), 1f));
        top.addView(U.space(this, 8));
        top.addView(placeChip(R.drawable.ic_house, "Casa", "home"));
        top.addView(U.space(this, 8));
        top.addView(placeChip(R.drawable.ic_briefcase, "Trabalho", "work"));
        if (!land) { // narrow screens: icon-only chips
            for (int k = top.getChildCount() - 1; k >= top.getChildCount() - 3; k--) {
                View ch = top.getChildAt(k);
                if (ch instanceof LinearLayout) {
                    LinearLayout ll = (LinearLayout) ch;
                    ll.removeViewAt(2); ll.removeViewAt(1);
                    ll.setPadding(U.px(15), 0, U.px(15), 0);
                }
            }
        }
        FrameLayout mc = new FrameLayout(this);
        mapsChip = mc;
        mc.setBackgroundDrawable(U.round(0xFFFFFFFF, 24, 0x14000000));
        ImageView gm = U.icon(this, R.drawable.br_googlemaps, 0xFF34A853, 22);
        mc.addView(gm, new FrameLayout.LayoutParams(U.px(22), U.px(22), Gravity.CENTER));
        U.press(mapsChip, v -> open(Catalog.MAPS));
        top.addView(U.space(this, 8));
        top.addView(mapsChip, U.lp(U.px(48), U.px(48)));
        f.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout bar = U.row(this);
        bar.setBackgroundDrawable(U.round(U.alpha(t.card, .97f), 20, t.line));
        bar.setPadding(U.px(12), U.px(10), U.px(10), U.px(10));
        ImageView tile = new ImageView(this);
        tile.setImageResource(R.drawable.bl_tile);
        tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
        bar.addView(tile, U.lp(U.px(40), U.px(36)));
        bar.addView(U.space(this, 12));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, "Oficina Blackline", 16, t.tx, U.MED));
        tx.addView(U.space(this, 4));
        tx.addView(U.text(this, PLACE, 13, t.tx2, U.REG));
        bar.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        bar.addView(U.space(this, 8));
        bar.addView(acButton(R.drawable.ic_navigation, "Ir", v -> goToWorkshop()));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        blp.setMargins(U.px(14), 0, U.px(14), U.px(14));
        mapBar = bar;
        f.addView(bar, blp);
        webFailed = false;
        applyMapMode();
        return f;
    }

    // ------------------------------------------------------------------ live Google map (online) / Blackline map (offline)

    private MapArt mapArt;
    private android.webkit.WebView web;
    private View mapsChip, mapBar, webTap;

    private void openMapAt() {
        double lat = Double.isNaN(mapLat) ? BL_LAT : mapLat, lng = Double.isNaN(mapLng) ? BL_LNG : mapLng;
        String label = myLoc == null ? "(" + enc("Blackline Performance") + ")" : "";
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + lat + "," + lng + "?q=" + lat + "," + lng + label + "&z=15"));
        if (installed(Catalog.MAPS)) i.setPackage(Catalog.MAPS);
        if (!start(i)) open(Catalog.MAPS);
    }
    private boolean webFailed, webLoaded;
    private double mapLat = Double.NaN, mapLng = Double.NaN;
    private android.location.LocationManager lm;
    private android.location.Location myLoc;

    private volatile boolean netOk;
    private long probeAt;

    /** Real internet check (car Wi-Fi without data counts as offline). */
    private void probe() {
        if (!online()) { netOk = false; applyMapMode(); return; }
        if (System.currentTimeMillis() - probeAt < 15000) { applyMapMode(); return; }
        probeAt = System.currentTimeMillis();
        new Thread(() -> {
            boolean ok = false;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://www.google.com/generate_204").openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                c.setInstanceFollowRedirects(false);
                ok = c.getResponseCode() == 204;
                c.disconnect();
            } catch (Throwable ignored) { }
            final boolean r = ok;
            h.post(() -> { netOk = r; applyMapMode(); });
        }).start();
    }

    boolean online() {
        try {
            NetworkInfo ni = ((ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE)).getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Exception e) { return false; }
    }

    /** Google Maps embed (no API key). Dark themes get a dark map. Links open the Maps app. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private android.webkit.WebView makeWebMap() {
        android.webkit.WebView w;
        try { w = new android.webkit.WebView(this); } catch (Throwable e) { return null; } // no WebView on this unit
        w.setBackgroundColor(0);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        android.webkit.WebSettings ws = w.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setSupportMultipleWindows(false);
        w.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, String url) {
                if (url.startsWith("https://blackline.local")) return false;
                web(url); // "Abrir no Maps" etc.: open outside, keep the home screen
                return true;
            }
            @Override public void onReceivedError(android.webkit.WebView v, int code, String d, String url) {
                webFailed = true;
                applyMapMode();
            }
        });
        w.setVisibility(View.GONE);
        return w;
    }

    String lastMapHtml; // kept for tests/preview

    private static int r(float dp, float k) { return Math.round(dp * k); }

    private String embedUrl(double lat, double lng, int z) {
        return "https://maps.google.com/maps?ll=" + lat + "," + lng + "&z=" + z + "&output=embed&hl=pt-PT";
    }

    private void loadWebMap() {
        if (web == null) return;
        double lat = BL_LAT, lng = BL_LNG; int z = 14;
        if (myLoc != null) { lat = myLoc.getLatitude(); lng = myLoc.getLongitude(); z = 15; }
        if (webLoaded && !Double.isNaN(mapLat)) {
            float[] d = new float[1];
            android.location.Location.distanceBetween(mapLat, mapLng, lat, lng, d);
            if (d[0] < 400) return; // don't reload the map for small moves
        }
        mapLat = lat; mapLng = lng;
        // Blackline look: Google's map turned monochrome (dark graphite or light grey), red is only ours.
        String filter = t.light ? "grayscale(1) brightness(.97) contrast(.92)"
                : "grayscale(1) invert(.93) brightness(.7) contrast(1.05)";
        float k = U.S;
        String card = String.format("#%06X", 0xFFFFFF & t.card), txc = String.format("#%06X", 0xFFFFFF & t.tx);
        String marker = myLoc != null
                // the driver
                ? "<div class='m'><i style='width:" + r(30, k) + "px;height:" + r(30, k) + "px;background:" + (t.light ? "rgba(11,11,12,.14)" : "rgba(255,255,255,.14)") + "'></i>"
                + "<i style='width:" + r(16, k) + "px;height:" + r(16, k) + "px;background:#fff;box-shadow:0 1px 4px rgba(0,0,0,.4)'></i>"
                + "<i style='width:" + r(10, k) + "px;height:" + r(10, k) + "px;background:#0B0B0C'></i></div>"
                // the workshop
                : "<div class='m'><i style='width:" + r(32, k) + "px;height:" + r(32, k) + "px;background:rgba(225,29,42,.22)'></i>"
                + "<i style='width:" + r(16, k) + "px;height:" + r(16, k) + "px;background:#E11D2A'></i>"
                + "<i style='width:" + r(6, k) + "px;height:" + r(6, k) + "px;background:#fff'></i></div>"
                + "<div class='l' style='margin-top:" + r(24, k) + "px;padding:0 " + r(12, k) + "px;height:" + r(30, k) + "px;line-height:" + r(30, k)
                + "px;border-radius:" + r(15, k) + "px;font-size:" + r(13, k) + "px;background:" + card + ";color:" + txc + "'>Blackline Performance</div>";
        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body{margin:0;height:100%;overflow:hidden;background:transparent}"
                + "#w{position:absolute;top:0;left:0;right:0;bottom:0;border-radius:" + r(24, k) + "px;overflow:hidden;background:"
                + String.format("#%06X", 0xFFFFFF & t.map) + "}"
                + "iframe{border:0;width:100%;height:100%;pointer-events:none;-webkit-filter:" + filter + ";filter:" + filter + "}"
                + ".m{position:absolute;left:50%;top:50%;width:0;height:0}"
                + ".m i{position:absolute;border-radius:50%;-webkit-transform:translate(-50%,-50%);transform:translate(-50%,-50%)}"
                + ".l{position:absolute;left:50%;top:50%;-webkit-transform:translateX(-50%);transform:translateX(-50%);white-space:nowrap;"
                + "font-family:sans-serif;font-weight:500;box-shadow:0 2px 8px rgba(0,0,0,.18)}</style></head>"
                + "<body><div id='w'><iframe src='" + embedUrl(lat, lng, z) + "'></iframe>" + marker + "</div></body></html>";
        lastMapHtml = html;
        web.loadDataWithBaseURL("https://blackline.local/", html, "text/html", "utf-8", null);
        webLoaded = true;
    }

    /** Online: real Google map. Offline (or the map fails): the drawn map with the Blackline location. */
    private void applyMapMode() {
        if (mapArt == null) return;
        boolean on = web != null && netOk && online() && !webFailed;
        if (on) {
            loadWebMap();
            web.setVisibility(View.VISIBLE);
        } else if (web != null) {
            web.setVisibility(View.GONE);
            webLoaded = false;
        }
        mapArt.setVisibility(on ? View.GONE : View.VISIBLE);
        if (webTap != null) webTap.setVisibility(on ? View.VISIBLE : View.GONE);
        if (mapsChip != null) mapsChip.setVisibility(on ? View.VISIBLE : View.GONE);
        if (mapBar != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mapBar.getLayoutParams();
            lp.bottomMargin = U.px(on ? 44 : 14); // keep the Google logo and terms visible
            mapBar.setLayoutParams(lp);
        }
    }

    private boolean hasLocPerm() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private final android.location.LocationListener locL = new android.location.LocationListener() {
        @Override public void onLocationChanged(android.location.Location l) { onLoc(l); }
        @Override public void onStatusChanged(String p, int s, Bundle b) { }
        @Override public void onProviderEnabled(String p) { }
        @Override public void onProviderDisabled(String p) { }
    };

    private void onLoc(android.location.Location l) {
        if (l == null) return;
        if (myLoc == null || l.getTime() >= myLoc.getTime()) myLoc = l;
        if (web != null && web.getVisibility() == View.VISIBLE) loadWebMap();
    }

    private void startLocation() {
        if (!sp.getBoolean("onb", false)) return;
        if (!hasLocPerm()) {
            if (Build.VERSION.SDK_INT >= 23 && !sp.getBoolean("askedLoc", false)) {
                sp.edit().putBoolean("askedLoc", true).apply();
                requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,
                        android.Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
            }
            return;
        }
        try {
            lm = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
            for (String pr : lm.getProviders(true)) onLoc(lm.getLastKnownLocation(pr));
            for (String pr : new String[]{android.location.LocationManager.NETWORK_PROVIDER, android.location.LocationManager.GPS_PROVIDER}) {
                if (lm.isProviderEnabled(pr)) lm.requestLocationUpdates(pr, 60000, 150, locL);
            }
        } catch (Throwable ignored) { }
    }

    private void stopLocation() {
        try { if (lm != null) lm.removeUpdates(locL); } catch (Throwable ignored) { }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        if (code == 7 && hasLocPerm()) startLocation();
    }

    void goToWorkshop() {
        String ll = BL_LAT + "," + BL_LNG;
        if (installed(Catalog.MAPS)) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + ll));
            i.setPackage(Catalog.MAPS);
            if (start(i)) return;
        }
        if (installed(Catalog.WAZE) && start(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://waze.com/ul?ll=" + ll + "&navigate=yes")))) return;
        if (start(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + ll + "?q=" + ll + "(" + enc("Blackline Performance") + ")")))) return;
        startOrToast(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + ll)));
    }

    private View placeChip(int res, String label, String key) {
        LinearLayout c = U.row(this);
        c.setBackgroundDrawable(U.round(U.alpha(t.card, .96f), 24, t.line));
        c.setPadding(U.px(14), 0, U.px(16), 0);
        c.addView(U.icon(this, res, t.tx, 18));
        c.addView(U.space(this, 8));
        c.addView(U.text(this, label, 14, t.tx, U.MED));
        U.press(c, v -> {
            String a = sp.getString(key, null);
            if (a == null) askPlace(key, label); else navigate(a);
        });
        c.setOnLongClickListener(v -> { askPlace(key, label); return true; });
        c.setLayoutParams(U.lp(-2, U.px(48)));
        return c;
    }

    private View acButton(int res, String label, View.OnClickListener l) {
        LinearLayout b = U.row(this);
        b.setBackgroundDrawable(U.round(t.ac, 22));
        b.setPadding(U.px(16), 0, U.px(18), 0);
        if (res != 0) {
            b.addView(U.icon(this, res, t.acTx, 18));
            b.addView(U.space(this, 8));
        }
        b.addView(U.text(this, label, 15, t.acTx, U.MED));
        U.press(b, l);
        b.setLayoutParams(U.lp(-2, U.px(44)));
        return b;
    }

    private View nowPlaying() {
        FrameLayout f = card();
        LinearLayout c = U.col(this);
        c.setPadding(U.px(18), U.px(18), U.px(18), U.px(14));

        LinearLayout top = U.row(this);
        top.setGravity(Gravity.TOP);
        npArtBox = new FrameLayout(this);
        npArt = new ImageView(this);
        npArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        npArtBox.addView(npArt, new FrameLayout.LayoutParams(-1, -1));
        top.addView(npArtBox, U.lp(U.px(92), U.px(92)));
        top.addView(U.space(this, 16));
        LinearLayout tx = U.col(this);
        LinearLayout src = U.row(this);
        npSrc = U.text(this, "", 12, t.tx3, U.MED);
        npSrc.setAllCaps(true);
        src.addView(npSrc);
        tx.addView(src);
        tx.addView(U.space(this, 8));
        npTitle = U.text(this, "", 20, t.tx, U.MED);
        tx.addView(npTitle);
        tx.addView(U.space(this, 6));
        npArtist = U.text(this, "", 15, t.tx2, U.REG);
        tx.addView(npArtist);
        tx.addView(U.space(this, 8));
        npHint = U.text(this, "Mostrar a música aqui  ›", 13, t.light || "rosso".equals(t.id) ? T.RED : t.tx, U.MED);
        U.press(npHint, v -> openListenerSettings());
        tx.addView(npHint);
        top.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(top);
        c.addView(U.flex(this), new LinearLayout.LayoutParams(1, 0, 1f));

        LinearLayout ctl = U.row(this);
        ctl.setGravity(Gravity.CENTER);
        ctl.addView(ctlBtn(R.drawable.ic_prev_f, 2));
        ctl.addView(U.space(this, 26));
        FrameLayout play = new FrameLayout(this);
        play.setBackgroundDrawable(U.oval(t.ac));
        npPlay = U.icon(this, R.drawable.ic_play_f, t.acTx, 26);
        play.addView(npPlay, new FrameLayout.LayoutParams(U.px(26), U.px(26), Gravity.CENTER));
        U.press(play, v -> mediaCmd(0));
        ctl.addView(play, U.lp(U.px(60), U.px(60)));
        ctl.addView(U.space(this, 26));
        ctl.addView(ctlBtn(R.drawable.ic_next_f, 1));
        c.addView(ctl, U.lp(-1, -2));

        f.addView(c, new FrameLayout.LayoutParams(-1, -1));
        U.press(top, v -> open(npPkg != null ? npPkg : Catalog.SPOTIFY));
        setMedia(null, null, null, null, false);
        return f;
    }

    private View ctlBtn(int res, int which) {
        FrameLayout b = new FrameLayout(this);
        b.addView(U.icon(this, res, t.tx, 26), new FrameLayout.LayoutParams(U.px(26), U.px(26), Gravity.CENTER));
        U.press(b, v -> mediaCmd(which));
        b.setLayoutParams(U.lp(U.px(52), U.px(52)));
        return b;
    }

    private View clockCard() {
        FrameLayout f = card();
        LinearLayout c = U.col(this);
        c.setPadding(U.px(18), U.px(16), U.px(18), U.px(16));
        clockBig = U.text(this, "", 50, t.tx, U.LIGHT);
        c.addView(clockBig);
        c.addView(U.space(this, 6));
        dateTx = U.text(this, "", 14, t.tx2, U.REG);
        dateTx.setSingleLine(false);
        dateTx.setMaxLines(2);
        c.addView(dateTx);
        c.addView(U.flex(this), new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout wx = U.row(this);
        wxIcon = U.icon(this, R.drawable.ic_cloud_sun, t.tx, 26);
        wx.addView(wxIcon);
        wx.addView(U.space(this, 10));
        wxTemp = U.text(this, "--°", 22, t.tx, U.MED);
        wx.addView(wxTemp);
        wx.addView(U.space(this, 10));
        LinearLayout wl = U.col(this);
        wxLabel = U.text(this, "", 13, t.tx2, U.REG);
        wl.addView(wxLabel);
        wl.addView(U.space(this, 3));
        wl.addView(U.text(this, "Maputo", 12, t.tx3, U.REG));
        wx.addView(wl, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(wx);
        f.addView(c, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    private View careCard() {
        FrameLayout f = new FrameLayout(this);
        f.setBackgroundDrawable(U.round(t.careBg, 24));
        LinearLayout c = U.col(this);
        c.setPadding(U.px(18), U.px(16), U.px(16), U.px(16));
        boolean whiteCard = t.careBg == 0xFFFFFFFF;
        FrameLayout b = new FrameLayout(this);
        b.setBackgroundDrawable(U.round(whiteCard ? 0xFFF1F1EE : 0xFFFFFFFF, 14));
        ImageView tile = new ImageView(this);
        tile.setImageResource(R.drawable.bl_tile);
        tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.addView(tile, new FrameLayout.LayoutParams(U.px(30), U.px(26), Gravity.CENTER));
        c.addView(b, U.lp(U.px(48), U.px(48)));
        c.addView(U.flex(this), new LinearLayout.LayoutParams(1, 0, 1f));
        TextView h1 = U.text(this, "Precisas de ajuda?", 19, t.careTx, U.MED);
        h1.setSingleLine(false);
        h1.setMaxLines(2);
        c.addView(h1);
        c.addView(U.space(this, 6));
        careStatus = U.text(this, "", 13, U.alpha(t.careTx, .7f), U.REG);
        careStatus.setSingleLine(false);
        careStatus.setMaxLines(2);
        c.addView(careStatus);
        c.addView(U.space(this, 12));
        LinearLayout go = U.row(this);
        go.addView(U.text(this, "Blackline Care", 14, t.careTx, U.MED));
        go.addView(U.space(this, 4));
        go.addView(U.icon(this, R.drawable.ic_chevron_right, t.careTx, 16));
        c.addView(go);
        f.addView(c, new FrameLayout.LayoutParams(-1, -1));
        U.press(f, v -> showCare());
        return f;
    }

    // ------------------------------------------------------------------ clock, weather, wifi

    private void updateClock() {
        Date now = new Date();
        boolean h24 = android.text.format.DateFormat.is24HourFormat(this);
        String hm = new SimpleDateFormat(h24 ? "HH:mm" : "h:mm", PT).format(now);
        if (dockTime != null) dockTime.setText(hm);
        if (clockBig != null) clockBig.setText(hm);
        if (dateTx != null) {
            String d = new SimpleDateFormat("EEEE, d 'de' MMMM", PT).format(now);
            dateTx.setText(d.substring(0, 1).toUpperCase(PT) + d.substring(1));
        }
        if (careStatus != null) careStatus.setText(openStatus()[0] + " · " + openStatus()[1]);
    }

    /** Mon–Fri 07:00–17:00; Saturday and Sunday by appointment only. */
    static String[] openStatus() {
        Calendar c = Calendar.getInstance();
        int dow = c.get(Calendar.DAY_OF_WEEK);
        int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        boolean weekday = dow >= Calendar.MONDAY && dow <= Calendar.FRIDAY;
        if (!weekday) return new String[]{"Hoje só por marcação", "liga ou manda mensagem"};
        if (m >= 7 * 60 && m < 17 * 60) return new String[]{"Aberto agora", "até às 17:00"};
        if (m < 7 * 60) return new String[]{"Fechado", "abre às 07:00"};
        return new String[]{"Fechado", dow == Calendar.FRIDAY ? "fim de semana por marcação" : "abre amanhã às 07:00"};
    }

    private void updateWifi() {
        if (wifiIc == null) return;
        boolean on = false;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            on = ni != null && ni.isConnected();
        } catch (Exception ignored) { }
        wifiIc.setColorFilter(on ? t.tx : t.tx3);
    }

    private void showCachedWeather() {
        if (wxTemp == null) return;
        if (!sp.contains("wx_t")) return;
        int code = sp.getInt("wx_c", 1);
        boolean day = sp.getBoolean("wx_d", true);
        wxTemp.setText(Math.round(sp.getFloat("wx_t", 0)) + "°");
        wxLabel.setText(wxText(code));
        wxIcon.setImageResource(wxIcon(code, day));
    }

    /** Open-Meteo (free, no key). Maputo. Refreshed at most every 30 minutes. Fails silently offline. */
    private void loadWeather() {
        showCachedWeather();
        if (System.currentTimeMillis() - sp.getLong("wx_at", 0) < 30 * 60 * 1000) return;
        new Thread(() -> {
            HttpURLConnection con = null;
            try {
                con = (HttpURLConnection) new URL("https://api.open-meteo.com/v1/forecast?latitude=-25.9692&longitude=32.5732"
                        + "&current=temperature_2m,weather_code,is_day&timezone=auto").openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(8000);
                BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String l;
                while ((l = r.readLine()) != null) sb.append(l);
                r.close();
                JSONObject cur = new JSONObject(sb.toString()).getJSONObject("current");
                sp.edit().putFloat("wx_t", (float) cur.getDouble("temperature_2m"))
                        .putInt("wx_c", cur.getInt("weather_code"))
                        .putBoolean("wx_d", cur.optInt("is_day", 1) == 1)
                        .putLong("wx_at", System.currentTimeMillis()).apply();
                h.post(this::showCachedWeather);
            } catch (Throwable ignored) {
            } finally {
                if (con != null) con.disconnect();
            }
        }).start();
    }

    static int wxIcon(int c, boolean day) {
        if (c == 0) return day ? R.drawable.ic_sun : R.drawable.ic_moon;
        if (c <= 2) return day ? R.drawable.ic_cloud_sun : R.drawable.ic_moon;
        if (c == 3) return R.drawable.ic_cloud;
        if (c == 45 || c == 48) return R.drawable.ic_cloud_fog;
        if (c >= 95) return R.drawable.ic_cloud_lightning;
        if ((c >= 71 && c <= 77) || c == 85 || c == 86) return R.drawable.ic_snowflake;
        return R.drawable.ic_cloud_rain;
    }

    static String wxText(int c) {
        if (c == 0) return "Limpo";
        if (c <= 2) return "Pouco nublado";
        if (c == 3) return "Nublado";
        if (c == 45 || c == 48) return "Nevoeiro";
        if (c >= 95) return "Trovoada";
        if (c >= 80) return "Aguaceiros";
        return "Chuva";
    }

    // ------------------------------------------------------------------ media

    private boolean listenerOn() {
        String s = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(getPackageName());
    }

    private void startMedia() {
        if (npTitle == null) return;
        boolean ok = false;
        if (Build.VERSION.SDK_INT >= 21 && listenerOn()) {
            if (media == null) media = new Media21(this, this::setMedia);
            ok = media.start();
        }
        npHint.setVisibility(Build.VERSION.SDK_INT >= 21 && !ok ? View.VISIBLE : View.GONE);
        if (!ok) setMedia(null, null, null, null, isMusicActive());
    }

    private boolean isMusicActive() {
        try { return ((AudioManager) getSystemService(AUDIO_SERVICE)).isMusicActive(); } catch (Exception e) { return false; }
    }

    private void setMedia(String title, String artist, Bitmap art, String pkg, boolean playing) {
        if (npTitle == null) return;
        npPkg = pkg;
        npPlaying = playing;
        String appName = null;
        if (pkg != null) {
            try {
                PackageManager pm = getPackageManager();
                appName = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            } catch (Exception ignored) { }
        }
        if (title == null || title.length() == 0) {
            boolean hasSpotify = installed(Catalog.SPOTIFY);
            npSrc.setText(appName != null ? appName : "Música");
            npTitle.setText(playing ? "A tocar" : "Nada a tocar");
            npArtist.setText(hasSpotify || pkg != null ? "Toca para abrir " + (appName != null ? appName : "o Spotify")
                    : "Instalar o Spotify");
        } else {
            npSrc.setText(appName != null ? appName : "A tocar");
            npTitle.setText(title);
            npArtist.setText(artist != null ? artist : "");
        }
        npPlay.setImageResource(playing ? R.drawable.ic_pause_f : R.drawable.ic_play_f);
        npArtBox.removeAllViews();
        if (art != null) {
            npArt.setImageBitmap(rounded(art, U.px(92), U.px(16)));
            npArtBox.setBackgroundDrawable(null);
            npArtBox.addView(npArt, new FrameLayout.LayoutParams(-1, -1));
        } else {
            Catalog c = Catalog.find(pkg != null ? pkg : Catalog.SPOTIFY);
            int bg = c != null && (pkg != null || title == null) ? c.color : t.card2;
            if (pkg != null && c == null) bg = t.card2;
            npArtBox.setBackgroundDrawable(U.round(bg, 16));
            int res = c != null ? c.icon : R.drawable.ic_music;
            npArtBox.addView(U.icon(this, res, bg == t.card2 ? t.tx2 : 0xFFFFFFFF, 44),
                    new FrameLayout.LayoutParams(U.px(44), U.px(44), Gravity.CENTER));
        }
    }

    static Bitmap rounded(Bitmap src, int size, float r) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float s = Math.max(size / (float) src.getWidth(), size / (float) src.getHeight());
        Bitmap sc = Bitmap.createScaledBitmap(src, Math.max(1, Math.round(src.getWidth() * s)),
                Math.max(1, Math.round(src.getHeight() * s)), true);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        BitmapShader sh = new BitmapShader(sc, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setTranslate((size - sc.getWidth()) / 2f, (size - sc.getHeight()) / 2f);
        sh.setLocalMatrix(m);
        p.setShader(sh);
        c.drawRoundRect(new RectF(0, 0, size, size), r, r, p);
        return out;
    }

    /** 0 play/pause, 1 next, 2 previous. Uses the media session when allowed, otherwise media keys (works on Android 4.4). */
    private void mediaCmd(int which) {
        if (media != null && Build.VERSION.SDK_INT >= 21 && media.cmd(which)) return;
        int code = which == 0 ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                : which == 1 ? KeyEvent.KEYCODE_MEDIA_NEXT : KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        if (which == 0) {
            npPlaying = !npPlaying;
            npPlay.setImageResource(npPlaying ? R.drawable.ic_pause_f : R.drawable.ic_play_f);
        }
    }

    private void openListenerSettings() {
        Toast.makeText(this, "Activa \"Blackline\" para ver a música no ecrã inicial", Toast.LENGTH_LONG).show();
        start(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
    }

    // ------------------------------------------------------------------ intents

    boolean installed(String pkg) {
        try { return getPackageManager().getLaunchIntentForPackage(pkg) != null; } catch (Exception e) { return false; }
    }

    private boolean start(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void startOrToast(Intent i) {
        if (!start(i)) Toast.makeText(this, "Não foi possível abrir", Toast.LENGTH_SHORT).show();
    }

    /** Opens an app; if it is not installed, opens its Play Store page. */
    void open(String pkg) {
        Intent i = null;
        try { i = getPackageManager().getLaunchIntentForPackage(pkg); } catch (Exception ignored) { }
        if (i != null && start(i)) return;
        store(pkg);
    }

    void store(String pkg) {
        if (start(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)))) return;
        startOrToast(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)));
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    private void openNavApp() {
        if (installed(Catalog.MAPS)) open(Catalog.MAPS);
        else if (installed(Catalog.WAZE)) open(Catalog.WAZE);
        else if (!start(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))) store(Catalog.MAPS);
    }

    void navigate(String q) {
        if (installed(Catalog.MAPS)) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + enc(q)));
            i.setPackage(Catalog.MAPS);
            if (start(i)) return;
        }
        if (installed(Catalog.WAZE) && start(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://waze.com/ul?q=" + enc(q) + "&navigate=yes")))) return;
        if (start(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + enc(q))))) return;
        startOrToast(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + enc(q))));
    }

    void call() { startOrToast(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + PHONE))); }

    void whatsapp(String text) {
        String u = "https://wa.me/" + WA + (text != null ? "?text=" + enc(text) : "");
        startOrToast(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
    }

    static final String BOOKING_URL = "https://blacklineperformance.space/#agendar";

    /** Booking happens on the Blackline website (saved to its database). No browser: WhatsApp instead. */
    void bookOnline() {
        if (start(new Intent(Intent.ACTION_VIEW, Uri.parse(BOOKING_URL)))) return;
        whatsapp("Olá Blackline! Quero marcar um serviço para o meu carro.");
    }

    void web(String u) { startOrToast(new Intent(Intent.ACTION_VIEW, Uri.parse(u))); }

    private int dialogTheme() {
        return t.light ? AlertDialog.THEME_DEVICE_DEFAULT_LIGHT : AlertDialog.THEME_DEVICE_DEFAULT_DARK;
    }

    private void askDestination() {
        final EditText e = new EditText(this);
        e.setHint("Morada ou lugar");
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle("Para onde?")
                .setView(e)
                .setPositiveButton("Ir", (d, w) -> { String q = e.getText().toString().trim(); if (q.length() > 0) navigate(q); })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void askPlace(String key, String label) {
        final EditText e = new EditText(this);
        e.setHint("Morada de " + label.toLowerCase(PT));
        e.setText(sp.getString(key, ""));
        e.setSingleLine(true);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle(label)
                .setMessage("Guarda a morada para ir com um toque. Mantém o dedo para mudar.")
                .setView(e)
                .setPositiveButton("Guardar", (d, w) -> {
                    String a = e.getText().toString().trim();
                    if (a.length() > 0) sp.edit().putString(key, a).apply(); else sp.edit().remove(key).apply();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------ overlays

    private FrameLayout push(View panel, boolean sheet) {
        FrameLayout layer = new FrameLayout(this);
        layer.setClickable(true);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        if (sheet) {
            layer.setBackgroundColor(t.light ? 0x99E6E6E3 : 0xB3000000);
            layer.setOnClickListener(v -> pop());
            int w = Math.min(dm.widthPixels - U.px(32), U.px(640));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, -2, Gravity.CENTER);
            lp.setMargins(0, U.px(16), 0, U.px(16));
            panel.setClickable(true);
            layer.addView(panel, lp);
        } else {
            layer.setBackgroundColor(t.bg);
            layer.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        }
        root.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        layers.add(layer);
        layer.setAlpha(0f);
        layer.animate().alpha(1f).setDuration(180).start();
        panel.setTranslationY(U.px(28));
        panel.animate().translationY(0).setDuration(260).setInterpolator(new DecelerateInterpolator(2.2f)).start();
        return layer;
    }

    private void pop() {
        if (layers.isEmpty()) return;
        final View v = layers.remove(layers.size() - 1);
        if (v.getTag() != null) drawerBody = null;
        v.animate().alpha(0f).setDuration(150).withEndAction(() -> root.removeView(v)).start();
    }

    private void popNow() {
        if (layers.isEmpty()) return;
        View v = layers.remove(layers.size() - 1);
        if (v.getTag() != null) drawerBody = null;
        root.removeView(v);
    }

    private View closeBtn() {
        FrameLayout x = new FrameLayout(this);
        x.setBackgroundDrawable(U.oval(t.card2));
        x.addView(U.icon(this, R.drawable.ic_x, t.tx, 20), new FrameLayout.LayoutParams(U.px(20), U.px(20), Gravity.CENTER));
        U.press(x, v -> pop());
        x.setLayoutParams(U.lp(U.px(42), U.px(42)));
        return x;
    }

    private View wordmark(float hDp) {
        ImageView w = new ImageView(this);
        w.setImageResource(t.light ? R.drawable.bl_word_black : R.drawable.bl_word_white);
        w.setScaleType(ImageView.ScaleType.FIT_START);
        w.setAdjustViewBounds(true);
        w.setLayoutParams(U.lp(-2, U.px(hDp)));
        return w;
    }

    private TextView section(String s) {
        TextView v = U.text(this, s.toUpperCase(PT), 12, t.tx3, U.MED);
        if (Build.VERSION.SDK_INT >= 21) v.setLetterSpacing(0.12f);
        v.setPadding(U.px(4), U.px(22), 0, U.px(12));
        return v;
    }

    // ------------------------------------------------------------------ Blackline Care

    private void showCare() {
        LinearLayout s = U.col(this);
        s.setBackgroundDrawable(U.round(t.light ? 0xFFFFFFFF : 0xFF161618, 28, t.line));
        s.setPadding(U.px(22), U.px(20), U.px(22), U.px(22));

        LinearLayout head = U.row(this);
        ImageView tile = new ImageView(this);
        tile.setImageResource(R.drawable.bl_tile);
        tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
        head.addView(tile, U.lp(U.px(46), U.px(40)));
        head.addView(U.space(this, 12));
        LinearLayout ht = U.col(this);
        ht.addView(wordmark(20));
        ht.addView(U.space(this, 6));
        ht.addView(U.text(this, "Blackline Care · estamos aqui para ajudar", 13, t.tx2, U.REG));
        head.addView(ht, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(closeBtn());
        s.addView(head);
        s.addView(U.space(this, 18));

        LinearLayout acts = U.row(this);
        acts.setGravity(Gravity.NO_GRAVITY);
        acts.addView(careAction(R.drawable.ic_phone, "Ligar agora", PHONE_SHOW, true, v -> call()), U.lpw(1f));
        acts.addView(U.space(this, 10));
        acts.addView(careAction(R.drawable.br_whatsapp, "WhatsApp", "Mensagem directa", false,
                v -> whatsapp("Olá Blackline! Preciso de ajuda com o meu carro.")), U.lpw(1f));
        acts.addView(U.space(this, 10));
        acts.addView(careAction(R.drawable.ic_calendar_check, "Marcar serviço", "No site da Blackline", false,
                v -> bookOnline()), U.lpw(1f));
        s.addView(acts, U.lp(-1, U.px(118)));
        s.addView(U.space(this, 14));

        LinearLayout rows = U.col(this);
        rows.setBackgroundDrawable(U.round(t.light ? 0xFFF4F4F2 : 0xFF1E1E21, 20));
        String[] st = openStatus();
        rows.addView(careRow(R.drawable.ic_map_pin, "Onde estamos", PLACE, "Levar-me lá", v -> goToWorkshop()));
        rows.addView(divider());
        rows.addView(careRow(R.drawable.ic_clock, "Seg–Sex 07:00–17:00", "Sábado e domingo só por marcação", st[0], null));
        rows.addView(divider());
        rows.addView(careRow(R.drawable.br_instagram, "Instagram", "@" + IG, null,
                v -> web("https://instagram.com/_u/" + IG)));
        rows.addView(divider());
        rows.addView(careRow(R.drawable.br_tiktok, "TikTok", "@" + TT, null,
                v -> web("https://www.tiktok.com/@" + TT)));
        s.addView(rows);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(s);
        push(sv, true);
    }

    private View careAction(int res, String title, String sub, boolean pri, View.OnClickListener l) {
        LinearLayout c = U.col(this);
        int bg = pri ? T.RED : (t.light ? 0xFFF4F4F2 : 0xFF1E1E21);
        int fg = pri ? 0xFFFFFFFF : t.tx;
        c.setBackgroundDrawable(U.round(bg, 20));
        c.setPadding(U.px(14), U.px(14), U.px(12), U.px(14));
        c.addView(U.badge(this, res, fg, pri ? 0x33FFFFFF : (t.light ? 0xFFFFFFFF : 0xFF2A2A2E), 38, 20, true));
        c.addView(U.flex(this), new LinearLayout.LayoutParams(1, 0, 1f));
        c.addView(U.text(this, title, 15, fg, U.MED));
        c.addView(U.space(this, 4));
        c.addView(U.text(this, sub, 12, pri ? 0xCCFFFFFF : t.tx2, U.REG));
        U.press(c, l);
        return c;
    }

    private View careRow(int res, String title, String sub, String right, View.OnClickListener l) {
        LinearLayout r = U.row(this);
        r.setPadding(U.px(14), U.px(12), U.px(14), U.px(12));
        r.addView(U.badge(this, res, t.tx, t.light ? 0xFFFFFFFF : 0xFF2A2A2E, 38, 19, false));
        r.addView(U.space(this, 12));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 15, t.tx, U.MED));
        tx.addView(U.space(this, 4));
        tx.addView(U.text(this, sub, 13, t.tx2, U.REG));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null && l != null) {
            r.addView(acButton(0, right, l));
        } else if (right != null) {
            TextView rt = U.text(this, right, 13, "Aberto agora".equals(right) ? (t.light ? 0xFF1B8A3A : 0xFF34C759) : t.tx2, U.MED);
            r.addView(rt);
        } else {
            r.addView(U.icon(this, R.drawable.ic_chevron_right, t.tx3, 18));
        }
        if (l != null) U.press(r, l);
        return r;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(t.line);
        LinearLayout.LayoutParams lp = U.lp(-1, Math.max(1, U.px(1)));
        lp.setMargins(U.px(64), 0, 0, 0);
        v.setLayoutParams(lp);
        return v;
    }

    // ------------------------------------------------------------------ app drawer

    private Set<String> hidden() { return new HashSet<>(sp.getStringSet("hidden", new HashSet<String>())); }

    private void setHidden(Set<String> s) { sp.edit().putStringSet("hidden", s).apply(); }

    static final class App {
        String label, pkg, key; ComponentName cn; ResolveInfo ri;
    }

    private List<App> apps(boolean includeHidden) {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        Set<String> hid = hidden();
        ArrayList<App> out = new ArrayList<>();
        for (ResolveInfo r : list) {
            if (getPackageName().equals(r.activityInfo.packageName)) continue;
            App a = new App();
            a.ri = r;
            a.pkg = r.activityInfo.packageName;
            a.cn = new ComponentName(a.pkg, r.activityInfo.name);
            a.key = a.cn.flattenToShortString();
            a.label = String.valueOf(r.loadLabel(pm));
            if (!includeHidden && hid.contains(a.key)) continue;
            out.add(a);
        }
        Collections.sort(out, (x, y) -> {
            int px = rank(x.pkg), py = rank(y.pkg);
            if (px != py) return px - py;
            return x.label.compareToIgnoreCase(y.label);
        });
        return out;
    }

    private static int rank(String pkg) {
        for (int k = 0; k < Catalog.ALL.length; k++) if (Catalog.ALL[k].pkg.equals(pkg)) return k;
        if ("com.android.vending".equals(pkg)) return 50;
        return 100;
    }

    private void showDrawer() {
        LinearLayout p = U.col(this);
        LinearLayout head = U.row(this);
        head.setPadding(U.px(28), U.px(22), U.px(22), U.px(6));
        head.addView(U.text(this, "Apps", 30, t.tx, U.BOLD), new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout gear = new FrameLayout(this);
        gear.setBackgroundDrawable(U.oval(t.card2));
        gear.addView(U.icon(this, R.drawable.ic_settings, t.tx, 20), new FrameLayout.LayoutParams(U.px(20), U.px(20), Gravity.CENTER));
        U.press(gear, v -> showSettings(true));
        head.addView(gear, U.lp(U.px(42), U.px(42)));
        head.addView(U.space(this, 10));
        head.addView(closeBtn());
        p.addView(head);

        ScrollView sv = new ScrollView(this);
        drawerBody = U.col(this);
        drawerBody.setPadding(U.px(24), 0, U.px(24), U.px(28));
        sv.addView(drawerBody);
        p.addView(sv, U.lph(1f));
        FrameLayout layer = push(p, false);
        layer.setTag("drawer");
        fillDrawer();
    }

    private void fillDrawer() {
        if (drawerBody == null) return;
        drawerBody.removeAllViews();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int cols = Math.max(4, Math.min(9, (dm.widthPixels - U.px(48)) / U.px(116)));

        drawerBody.addView(section("As tuas apps"));
        List<App> list = apps(false);
        ArrayList<View> tiles = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (App a : list) tiles.add(appTile(a, pm));
        grid(tiles, cols);

        ArrayList<View> sug = new ArrayList<>();
        for (Catalog c : Catalog.ALL) if (!installed(c.pkg)) sug.add(suggestTile(c));
        if (!sug.isEmpty()) {
            drawerBody.addView(section("Sugeridas para o carro"));
            grid(sug, cols);
        }
        int nh = hidden().size();
        if (nh > 0) {
            TextView hv = U.text(this, nh + (nh == 1 ? " app oculta" : " apps ocultas") + " · gerir  ›", 14, t.tx2, U.MED);
            hv.setPadding(U.px(4), U.px(24), 0, U.px(8));
            U.press(hv, v -> showSettings(true));
            drawerBody.addView(hv);
        }
    }

    private void grid(List<View> tiles, int cols) {
        LinearLayout row = null;
        for (int k = 0; k < tiles.size(); k++) {
            if (k % cols == 0) {
                row = U.row(this);
                row.setGravity(Gravity.TOP);
                drawerBody.addView(row, U.lp(-1, -2));
            }
            row.addView(tiles.get(k), new LinearLayout.LayoutParams(0, -2, 1f));
        }
        if (row != null) for (int k = tiles.size() % cols; k != 0 && k < cols; k++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
    }

    private LinearLayout tileBase(String label) {
        LinearLayout c = U.col(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(U.px(4), U.px(10), U.px(4), U.px(12));
        return c;
    }

    private View appTile(final App a, PackageManager pm) {
        LinearLayout c = tileBase(a.label);
        ImageView i = new ImageView(this);
        Drawable d;
        try { d = a.ri.loadIcon(pm); } catch (Exception e) { d = null; }
        if (d != null) i.setImageDrawable(d); else i.setImageResource(R.mipmap.ic_launcher);
        i.setScaleType(ImageView.ScaleType.FIT_CENTER);
        c.addView(i, U.lp(U.px(62), U.px(62)));
        c.addView(U.space(this, 8));
        TextView l = U.text(this, a.label, 13, t.tx, U.REG);
        l.setGravity(Gravity.CENTER);
        c.addView(l, U.lp(-1, -2));
        U.press(c, v -> {
            Intent in = new Intent(Intent.ACTION_MAIN);
            in.addCategory(Intent.CATEGORY_LAUNCHER);
            in.setComponent(a.cn);
            in.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startOrToast(in);
        });
        c.setOnLongClickListener(v -> {
            PopupMenu m = new PopupMenu(this, v);
            m.getMenu().add(0, 1, 0, "Ocultar do launcher");
            m.getMenu().add(0, 2, 1, "Informações da app");
            m.setOnMenuItemClickListener(it -> {
                if (it.getItemId() == 1) {
                    Set<String> s = hidden();
                    s.add(a.key);
                    setHidden(s);
                    Toast.makeText(this, a.label + " ficou oculta. Mostra de novo em Definições.", Toast.LENGTH_SHORT).show();
                    fillDrawer();
                } else {
                    startOrToast(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
                }
                return true;
            });
            m.show();
            return true;
        });
        return c;
    }

    private View suggestTile(final Catalog k) {
        LinearLayout c = tileBase(k.label);
        c.addView(U.badge(this, k.icon, 0xFFFFFFFF, k.color, 62, 32, false));
        c.addView(U.space(this, 8));
        TextView l = U.text(this, k.label, 13, t.tx, U.REG);
        l.setGravity(Gravity.CENTER);
        c.addView(l, U.lp(-1, -2));
        c.addView(U.space(this, 8));
        TextView get = U.text(this, "OBTER", 12, t.light || "rosso".equals(t.id) ? T.RED : t.tx, U.BOLD);
        get.setGravity(Gravity.CENTER);
        get.setBackgroundDrawable(U.round(t.card2, 14));
        get.setPadding(U.px(16), U.px(6), U.px(16), U.px(6));
        c.addView(get, U.lp(-2, -2));
        U.press(c, v -> store(k.pkg));
        return c;
    }

    // ------------------------------------------------------------------ settings

    private void showSettings(boolean animate) {
        LinearLayout p = U.col(this);
        LinearLayout head = U.row(this);
        head.setPadding(U.px(28), U.px(22), U.px(22), U.px(6));
        head.addView(U.text(this, "Definições", 30, t.tx, U.BOLD), new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(closeBtn());
        p.addView(head);

        ScrollView sv = new ScrollView(this);
        LinearLayout b = U.col(this);
        b.setPadding(U.px(24), 0, U.px(24), U.px(28));
        sv.addView(b);
        p.addView(sv, U.lph(1f));

        b.addView(section("Aparência"));
        b.addView(themePicker("settings"));
        b.addView(U.space(this, 12));
        LinearLayout box = group();
        box.addView(toggleRow(R.drawable.ic_sun, "Automático", "Dia Blanc · noite Noir", sp.getBoolean("auto", false), on -> {
            sp.edit().putBoolean("auto", on).apply();
            reopen = "settings";
            build();
        }));
        b.addView(box);

        b.addView(section("Ecrã inicial"));
        LinearLayout g2 = group();
        g2.addView(linkRow(R.drawable.ic_house, "Usar a Blackline como ecrã inicial", "Escolhe \"Blackline\" e \"Sempre\"", v -> chooseHome()));
        if (Build.VERSION.SDK_INT >= 21) {
            g2.addView(divider());
            g2.addView(linkRow(R.drawable.ic_music, "Mostrar a música a tocar",
                    listenerOn() ? "Ligado" : "Desligado · toca para permitir", v -> openListenerSettings()));
        }
        b.addView(g2);

        Set<String> hid = hidden();
        b.addView(section("Apps ocultas"));
        LinearLayout g3 = group();
        boolean any = false;
        PackageManager pm = getPackageManager();
        for (App a : apps(true)) {
            if (!hid.contains(a.key)) continue;
            if (any) g3.addView(divider());
            any = true;
            final String key = a.key;
            LinearLayout r = U.row(this);
            r.setPadding(U.px(14), U.px(10), U.px(14), U.px(10));
            ImageView i = new ImageView(this);
            try { i.setImageDrawable(a.ri.loadIcon(pm)); } catch (Exception ignored) { }
            r.addView(i, U.lp(U.px(38), U.px(38)));
            r.addView(U.space(this, 12));
            r.addView(U.text(this, a.label, 15, t.tx, U.MED), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView show = U.text(this, "Mostrar", 14, t.light || "rosso".equals(t.id) ? T.RED : t.tx, U.MED);
            show.setBackgroundDrawable(U.round(t.card2, 16));
            show.setPadding(U.px(14), U.px(8), U.px(14), U.px(8));
            U.press(show, v -> {
                Set<String> s = hidden();
                s.remove(key);
                setHidden(s);
                popNow();
                showSettings(false);
                fillDrawer();
            });
            r.addView(show);
            g3.addView(r);
        }
        if (!any) {
            TextView e = U.text(this, "Nenhuma. Mantém o dedo numa app para a ocultar.", 14, t.tx2, U.REG);
            e.setSingleLine(false);
            e.setPadding(U.px(16), U.px(16), U.px(16), U.px(16));
            g3.addView(e);
        }
        g3.addView(divider());
        g3.addView(linkRow(R.drawable.ic_eye_off, "Ocultar apps que não são para o carro", "Câmara, galeria, calculadora, e-mail…", v -> {
            int n = hideNotForCar();
            Toast.makeText(this, n == 0 ? "Nada para ocultar" : n + " apps ocultas", Toast.LENGTH_SHORT).show();
            popNow();
            showSettings(false);
            fillDrawer();
        }));
        b.addView(g3);

        b.addView(section("Sistema"));
        LinearLayout g4 = group();
        g4.addView(linkRow(R.drawable.ic_wifi, "Wi-Fi", null, v -> startOrToast(new Intent(Settings.ACTION_WIFI_SETTINGS))));
        g4.addView(divider());
        g4.addView(linkRow(R.drawable.ic_bluetooth, "Bluetooth", null, v -> startOrToast(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS))));
        g4.addView(divider());
        g4.addView(linkRow(R.drawable.ic_settings, "Definições do Android", null, v -> startOrToast(new Intent(Settings.ACTION_SETTINGS))));
        b.addView(g4);

        LinearLayout foot = U.col(this);
        foot.setGravity(Gravity.CENTER_HORIZONTAL);
        foot.setPadding(0, U.px(30), 0, U.px(6));
        foot.addView(wordmark(22));
        foot.addView(U.space(this, 10));
        foot.addView(U.text(this, "Launcher 1.2 · Blackline Performance, Maputo", 12, t.tx3, U.REG));
        b.addView(foot, U.lp(-1, -2));

        View layer = push(p, false);
        if (!animate) { layer.animate().cancel(); layer.setAlpha(1f); p.animate().cancel(); p.setTranslationY(0); }
    }

    private int hideNotForCar() {
        Set<String> s = hidden();
        int n = 0;
        for (App a : apps(false)) {
            for (String k : NOT_FOR_CAR) {
                if (a.pkg.contains(k)) { s.add(a.key); n++; break; }
            }
        }
        setHidden(s);
        return n;
    }

    private void chooseHome() {
        if (Build.VERSION.SDK_INT >= 21 && start(new Intent(Settings.ACTION_HOME_SETTINGS))) return;
        // Older Android: show the system chooser by asking for HOME.
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_HOME);
        startOrToast(Intent.createChooser(i, "Escolhe o ecrã inicial"));
    }

    private LinearLayout group() {
        LinearLayout g = U.col(this);
        g.setBackgroundDrawable(t.light ? U.round(t.card, 20, 0x0D000000) : U.round(t.card, 20));
        return g;
    }

    private View linkRow(int res, String title, String sub, View.OnClickListener l) {
        LinearLayout r = U.row(this);
        r.setPadding(U.px(14), U.px(13), U.px(14), U.px(13));
        r.addView(U.badge(this, res, t.tx, t.card2, 36, 18, false));
        r.addView(U.space(this, 12));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 15, t.tx, U.MED));
        if (sub != null) { tx.addView(U.space(this, 4)); tx.addView(U.text(this, sub, 13, t.tx2, U.REG)); }
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(U.icon(this, R.drawable.ic_chevron_right, t.tx3, 18));
        U.press(r, l);
        return r;
    }

    interface OnToggle { void on(boolean v); }

    private View toggleRow(int res, String title, String sub, boolean on, OnToggle cb) {
        LinearLayout r = U.row(this);
        r.setPadding(U.px(14), U.px(13), U.px(14), U.px(13));
        r.addView(U.badge(this, res, t.tx, t.card2, 36, 18, false));
        r.addView(U.space(this, 12));
        LinearLayout tx = U.col(this);
        tx.addView(U.text(this, title, 15, t.tx, U.MED));
        if (sub != null) { tx.addView(U.space(this, 4)); tx.addView(U.text(this, sub, 13, t.tx2, U.REG)); }
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        final boolean[] st = {on};
        final FrameLayout track = new FrameLayout(this);
        final View knob = new View(this);
        track.addView(knob, new FrameLayout.LayoutParams(U.px(26), U.px(26), Gravity.CENTER_VERTICAL));
        Runnable paint = () -> {
            track.setBackgroundDrawable(U.round(st[0] ? t.ac : (t.light ? 0xFFE3E3E0 : 0xFF3A3A3E), 16));
            knob.setBackgroundDrawable(U.oval(st[0] ? t.acTx : 0xFFFFFFFF));
            knob.setTranslationX(st[0] ? U.px(22) : U.px(2));
        };
        paint.run();
        r.addView(track, U.lp(U.px(50), U.px(30)));
        U.press(r, v -> { st[0] = !st[0]; paint.run(); cb.on(st[0]); });
        return r;
    }

    private View themePicker(String reopenAs) {
        LinearLayout row = U.row(this);
        row.setGravity(Gravity.NO_GRAVITY);
        String cur = sp.getString("theme", "noir");
        String[][] th = {{"noir", "Noir", "Preto e branco"}, {"rosso", "Rosso", "Vermelho e preto"}, {"blanc", "Blanc", "Vermelho e branco"}};
        for (int k = 0; k < th.length; k++) {
            final String id = th[k][0];
            T p = T.get(id);
            boolean sel = id.equals(cur) && !sp.getBoolean("auto", false);
            LinearLayout c = U.col(this);
            c.setPadding(U.px(10), U.px(10), U.px(10), U.px(12));
            c.setBackgroundDrawable(sel ? U.round(t.card, 20, t.light || "rosso".equals(t.id) ? T.RED : t.tx)
                    : (t.light ? U.round(t.card, 20, 0x0D000000) : U.round(t.card, 20)));
            // mini preview
            LinearLayout prev = U.row(this);
            prev.setGravity(Gravity.NO_GRAVITY);
            prev.setBackgroundDrawable(p.light ? U.round(p.bg, 12, 0x14000000) : U.round(p.bg, 12));
            prev.setPadding(U.px(6), U.px(6), U.px(6), U.px(6));
            View dk = new View(this);
            dk.setBackgroundDrawable(U.round(p.card, 4));
            prev.addView(dk, U.lpw(0.18f));
            prev.addView(U.space(this, 4));
            View mp = new View(this);
            mp.setBackgroundDrawable(U.round(p.card, 6));
            prev.addView(mp, U.lpw(1f));
            prev.addView(U.space(this, 4));
            LinearLayout rc = U.col(this);
            View r1 = new View(this);
            r1.setBackgroundDrawable(U.round(p.card, 6));
            rc.addView(r1, U.lph(1f));
            rc.addView(U.space(this, 4));
            View r2 = new View(this);
            r2.setBackgroundDrawable(U.round(p.careBg, 6));
            rc.addView(r2, U.lph(1f));
            prev.addView(rc, U.lpw(0.8f));
            c.addView(prev, U.lp(-1, U.px(78)));
            c.addView(U.space(this, 10));
            c.addView(U.text(this, th[k][1], 16, t.tx, U.MED));
            c.addView(U.space(this, 3));
            c.addView(U.text(this, th[k][2], 12, t.tx2, U.REG));
            U.press(c, v -> {
                sp.edit().putString("theme", id).putBoolean("auto", false).apply();
                reopen = reopenAs;
                build();
            });
            row.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
            if (k < th.length - 1) row.addView(U.space(this, 10));
        }
        return row;
    }

    // ------------------------------------------------------------------ onboarding

    private void showOnboarding() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        FrameLayout wrap = new FrameLayout(this);
        LinearLayout c = U.col(this);
        c.setPadding(U.px(28), U.px(28), U.px(28), U.px(28));

        LinearLayout brand = U.row(this);
        ImageView tile = new ImageView(this);
        tile.setImageResource(R.drawable.bl_tile);
        tile.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.addView(tile, U.lp(U.px(52), U.px(46)));
        brand.addView(U.space(this, 14));
        brand.addView(wordmark(24));
        c.addView(brand);
        c.addView(U.space(this, 22));
        TextView h1 = U.text(this, "O teu carro. Só o essencial.", 30, t.tx, U.BOLD);
        h1.setSingleLine(false);
        c.addView(h1);
        c.addView(U.space(this, 8));
        TextView sub = U.text(this, "Escolhe o visual. Navegação, música, chamadas e a Blackline a um toque.", 15, t.tx2, U.REG);
        sub.setSingleLine(false);
        c.addView(sub);
        c.addView(U.space(this, 20));
        c.addView(themePicker(null));
        c.addView(U.space(this, 12));
        LinearLayout g = group();
        g.addView(toggleRow(R.drawable.ic_eye_off, "Ocultar apps que não são para o carro", "Podes mostrá-las de novo nas definições", onbHide, on -> onbHide = on));
        c.addView(g);
        c.addView(U.space(this, 20));

        LinearLayout btns = U.row(this);
        LinearLayout go = U.row(this);
        go.setGravity(Gravity.CENTER);
        go.setBackgroundDrawable(U.round(t.ac, 26));
        go.addView(U.text(this, "Começar", 17, t.acTx, U.MED));
        U.press(go, v -> {
            if (onbHide) hideNotForCar();
            sp.edit().putBoolean("onb", true).apply();
            pop();
            startLocation();
        });
        btns.addView(go, new LinearLayout.LayoutParams(0, U.px(54), 1f));
        btns.addView(U.space(this, 12));
        LinearLayout home = U.row(this);
        home.setGravity(Gravity.CENTER);
        home.setBackgroundDrawable(U.round(t.card2, 26));
        home.addView(U.text(this, "Definir como ecrã inicial", 15, t.tx, U.MED));
        home.setPadding(U.px(20), 0, U.px(20), 0);
        U.press(home, v -> chooseHome());
        btns.addView(home, U.lp(-2, U.px(54)));
        c.addView(btns);

        DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = Math.min(dm.widthPixels, U.px(680));
        wrap.addView(c, new FrameLayout.LayoutParams(w, -2, Gravity.CENTER));
        sv.addView(wrap, new FrameLayout.LayoutParams(-1, -1));
        View layer = push(sv, false);
        if (builtTheme != null && layers.size() == 1 && sp.contains("theme")) {
            layer.animate().cancel(); layer.setAlpha(1f); sv.animate().cancel(); sv.setTranslationY(0);
        }
    }
}
